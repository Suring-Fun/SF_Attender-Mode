package com.suring_fun.attender.biome.blasted_wastes;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.AABB;

import java.util.Map;
import java.util.WeakHashMap;

import com.suring_fun.attender.block.ModBlocks;
import com.suring_fun.attender.entity.ModEntities;

/**
 * Manages the terrain regeneration logic specifically for the Blasted Wastes biome.
 * It utilizes a heightmap cache to optimize the retrieval of original surface elevations
 * during chunk processing.
 */
public final class BlastedWastesRegenHandler {
    private static final int CHUNK_RADIUS = 2;
    private static final int SAMPLES_PER_CHUNK = 128;

    // Cache size is set to 2^19 (524,288 slots), providing a 4MB cache per active ServerLevel.
    private static final int CACHE_SIZE = 1 << 19;
    private static final int CACHE_MASK = CACHE_SIZE - 1;

    // Stores handler instances keyed by the ServerLevel they are managing.
    private static final Map<ServerLevel, BlastedWastesRegenHandler> INSTANCES = new WeakHashMap<>();

    /**
     * Per-ServerLevel instance state, isolated across dimensions & world reloads.
     */
    private final long[] directHeightCache = new long[CACHE_SIZE];
    private final LongOpenHashSet uniqueChunks = new LongOpenHashSet();
    private final BlockPos.MutableBlockPos mutablePos = new BlockPos.MutableBlockPos();
    private final BlockPos.MutableBlockPos neighborPos = new BlockPos.MutableBlockPos();
    private final BlockState[] neighborCandidates = new BlockState[6];

    /**
     * Private constructor to prevent instantiation of this utility class.
     */
    private BlastedWastesRegenHandler() {}

    /**
     * Registers the necessary event listeners to manage the handler's lifecycle.
     * It hooks into server ticks to run regeneration logic and handles level unloading
     * to clean up associated resources.
     */
    public static void register() {
        // Register the tick event to run logic every level tick.
        ServerTickEvents.END_LEVEL_TICK.register(level -> {
            if (!level.players().isEmpty()) {
                // Compute or retrieve the instance for the current level and execute tick logic.
                INSTANCES.computeIfAbsent(level, k -> new BlastedWastesRegenHandler()).tick(level);
            }
        });

        // Register an event to remove the instance when a level is unloaded to prevent memory leaks.
        ServerLevelEvents.UNLOAD.register((server, level) -> INSTANCES.remove(level));
    }

    /**
     * Retrieves the original surface Y coordinate from the heightmap cache, or computes it if not found.
     * This method uses a hash-based lookup to quickly check if a height has been computed before.
     *
     * @param level The current server level.
     * @param generator The chunk generator for the level.
     * @param randomState The random state for the level's chunk source.
     * @param x The chunk X coordinate.
     * @param z The chunk Z coordinate.
     * @return The original surface Y coordinate.
     */
    private int getCachedOriginalSurfaceY(
            ServerLevel level,
            ChunkGenerator generator,
            RandomState randomState,
            int x,
            int z) {
        // Create a unique long tag representing the chunk coordinates (X in lower 24 bits, Z in upper 24 bits).
        long tag = ((long) (x & 0xFFFFFF)) | (((long) (z & 0xFFFFFF)) << 24);
        // Mix the tag using standard hashing techniques to generate a cache index.
        long mixed = tag ^ (tag >>> 33);
        mixed *= 0xff51afd7ed558ccdL;
        int slot = (int) ((mixed ^ (mixed >>> 33)) & CACHE_MASK);

        long entry = this.directHeightCache[slot];
        // Check if the cache entry is non-zero and if the stored tag matches the requested coordinates.
        if (entry != 0L && (entry & 0x0000FFFFFFFFFFFFL) == tag) {
            // If found, return the stored height, subtracting 2048 to convert from stored offset back to world Y.
            return ((int) (entry >>> 48)) - 2048;
        }

        // If not found, compute the height using the level's heightmap generator.
        int computed = generator.getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, randomState);
        // Store the computed height in the cache, combining the tag and the height offset (+2048).
        this.directHeightCache[slot] = tag | (((long) ((computed + 2048) & 0xFFFF)) << 48);
        return computed;
    }

    /**
     * Executes the regeneration logic for the current server level.
     * This method iterates over sampled chunks to determine where to place or modify blocks,
     * simulating natural terrain growth and spawning Attender blocks.
     *
     * @param level The server level being processed.
     */
    private void tick(ServerLevel level) {
        this.uniqueChunks.clear();
        // Collect all chunks within CHUNK_RADIUS of any non-spectator player to define the area of interest.
        for (ServerPlayer player : level.players()) {
            if (player.isSpectator()) {
                continue;
            }
            int centerChunkX = player.blockPosition().getX() >> 4;
            int centerChunkZ = player.blockPosition().getZ() >> 4;
            for (int dx = -CHUNK_RADIUS; dx <= CHUNK_RADIUS; dx++) {
                for (int dz = -CHUNK_RADIUS; dz <= CHUNK_RADIUS; dz++) {
                    // Pack chunk coordinates into a long key for the set.
                    long packed = ((long) (centerChunkX + dx) & 0xFFFFFFFFL)
                            | (((long) (centerChunkZ + dz) & 0xFFFFFFFFL) << 32);
                    this.uniqueChunks.add(packed);
                }
            }
        }

        if (this.uniqueChunks.isEmpty()) {
            return;
        }

        RandomSource random = level.getRandom();
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        RandomState randomState = level.getChunkSource().randomState();
        var iterator = this.uniqueChunks.iterator();

        while (iterator.hasNext()) {
            long chunkKey = iterator.nextLong();
            int chunkX = (int) chunkKey;
            int chunkZ = (int) (chunkKey >>> 32);

            if (!level.hasChunk(chunkX, chunkZ)) {
                continue;
            }

            LevelChunk chunk = level.getChunk(chunkX, chunkZ);
            int baseX = chunkX << 4;
            int baseZ = chunkZ << 4;

            // Sample within the chunk to find potential block locations for regeneration.
            for (int i = 0; i < SAMPLES_PER_CHUNK; i++) {
                int x = baseX + random.nextInt(16);
                int z = baseZ + random.nextInt(16);

                // Get the base surface height for the sampled coordinates from the chunk's heightmap.
                int currentSurfaceY = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15);
                // Introduce a random vertical offset to simulate natural terrain variation around the base height.
                int y = currentSurfaceY + random.nextIntBetweenInclusive(-24, 6);
                this.mutablePos.set(x, y, z);

                BlockState currentState = chunk.getBlockState(this.mutablePos);
                boolean isAir = currentState.isAir();
                boolean isSpawner = !isAir && currentState.is(ModBlocks.ATTENDER_SPAWNER);
                if (!isAir && !isSpawner) {
                    continue;
                }

                // Check if the biome at this location is the Blasted Wastes biome.
                if (!level.getBiome(this.mutablePos).is(ModEntities.BLASTED_WASTES_KEY)) {
                    continue;
                }

                // Logic for bubbling buried Drone Spawners upward toward the surface.
                if (isSpawner) {
                    this.neighborPos.setWithOffset(this.mutablePos, Direction.UP);
                    BlockState aboveState = level.getBlockState(this.neighborPos);
                    // Check if the location above is valid ground/rock and if the area is clear of entities.
                    if (isRegenerableGroundOrRock(aboveState) && level.getEntities(null, new AABB(this.neighborPos)).isEmpty()) {
                        var oldBe = level.getBlockEntity(this.mutablePos);
                        // Save the BlockEntity data before replacing the block.
                        var savedTag = oldBe != null ? oldBe.saveWithoutMetadata(level.registryAccess()) : null;

                        // Replace the current block with the state of the block above it.
                        level.setBlock(this.mutablePos, aboveState, 3);
                        // Place the original spawner block in the position above.
                        level.setBlock(this.neighborPos, currentState, 3);

                        var newBe = level.getBlockEntity(this.neighborPos);
                        if (savedTag != null && newBe != null) {
                            // Load the saved BlockEntity components onto the newly placed spawner.
                            newBe.loadWithComponents(
                                    TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), savedTag));
                        }
                        // Send particle effects to visually indicate the spawner moving upwards.
                        level.sendParticles(ParticleTypes.FLAME, x + 0.5, y + 1.5, z + 0.5, 6, 0.25, 0.25, 0.25, 0.02);
                    }
                    continue;
                }

                // Find valid neighboring blocks that can be used as replacement terrain.
                int candidateCount = 0;
                for (Direction dir : Direction.values()) {
                    this.neighborPos.setWithOffset(this.mutablePos, dir);
                    BlockState neighbor = level.getBlockState(this.neighborPos);
                    if (isRegenerableGroundOrRock(neighbor)) {
                        this.neighborCandidates[candidateCount++] = neighbor;
                    }
                }
                if (candidateCount == 0) {
                    continue;
                }

                // Retrieve the original surface height from the cache for this coordinate.
                int originalSurfaceY = this.getCachedOriginalSurfaceY(level, generator, randomState, x, z);
                // Only proceed with placement if the current sampled Y is below the original surface level.
                if (y >= originalSurfaceY) {
                    continue;
                }

                // Ensure no entities are present at the target location before placing a block.
                if (!level.getEntities(null, new AABB(this.mutablePos)).isEmpty()) {
                    continue;
                }

                // Select a random candidate block from the valid neighbors.
                BlockState chosen = this.neighborCandidates[random.nextInt(candidateCount)];
                // Special logic: If the chosen block is Grass, replace it with Dirt if the block immediately above is solid.
                if (chosen.is(Blocks.GRASS_BLOCK) && level.getBlockState(this.mutablePos.above()).isSolid()) {
                    chosen = Blocks.DIRT.defaultBlockState();
                }

                // Apply the chosen block to the world at the sampled location.
                level.setBlock(this.mutablePos, chosen, 3);
                // Random chance (1 in 4) to spawn ash particles upon successful block placement to simulate dust/debris.
                if (random.nextInt(4) == 0) {
                    level.sendParticles(
                            ParticleTypes.ASH,
                            x + 0.5, y + 1.05, z + 0.5,
                            2, 0.25, 0.1, 0.25, 0.01
                    );
                }
            }
        }
    }

    /**
     * Determines if a given BlockState represents a block that can be used as regeneration ground or rock.
     * This includes various stone, dirt, and natural surface blocks.
     *
     * @param state The BlockState to check.
     * @return true if the block is considered regenerable ground or rock, false otherwise.
     */
    private static boolean isRegenerableGroundOrRock(BlockState state) {
        return state.is(BlockTags.BASE_STONE_OVERWORLD)
                || state.is(BlockTags.DIRT)
                || state.is(BlockTags.SAND)
                || state.is(BlockTags.TERRACOTTA)
                || state.is(Blocks.BLACKSTONE)
                || state.is(Blocks.BASALT)
                || state.is(Blocks.SMOOTH_BASALT)
                || state.is(Blocks.NETHERRACK)
                || state.is(Blocks.GRAVEL)
                || state.is(Blocks.COBBLESTONE)
                || state.is(Blocks.COBBLED_DEEPSLATE);
    }
}
