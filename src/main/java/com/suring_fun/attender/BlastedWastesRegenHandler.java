package com.suring_fun.attender;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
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

public final class BlastedWastesRegenHandler {
    private static final int CHUNK_RADIUS = 2;
    private static final int SAMPLES_PER_CHUNK = 128;

    private static final LongOpenHashSet UNIQUE_CHUNKS = new LongOpenHashSet();
    private static final Long2IntOpenHashMap SURFACE_HEIGHT_CACHE = new Long2IntOpenHashMap();
    private static final BlockPos.MutableBlockPos MUTABLE_POS = new BlockPos.MutableBlockPos();
    private static final BlockPos.MutableBlockPos NEIGHBOR_POS = new BlockPos.MutableBlockPos();
    private static final BlockState[] NEIGHBOR_CANDIDATES = new BlockState[6];

    private BlastedWastesRegenHandler() {
    }

    public static void register() {
        ServerTickEvents.END_LEVEL_TICK.register(BlastedWastesRegenHandler::tickWorld);
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPING.register(
                server -> java.util.Arrays.fill(DIRECT_HEIGHT_CACHE, 0L));
    }

    private static final int CACHE_SIZE = 1 << 19; // 4 MB RAM
    private static final int CACHE_MASK = CACHE_SIZE - 1;
    private static final long[] DIRECT_HEIGHT_CACHE = new long[CACHE_SIZE];

    private static int getCachedOriginalSurfaceY(
            ServerLevel level,
            ChunkGenerator generator,
            RandomState randomState,
            int x,
            int z) {
        // Pack x (24-bit) and z (24-bit) into lower 48 bits; store (y + 2048) in upper
        // 16 bits
        long tag = ((long) (x & 0xFFFFFF)) | (((long) (z & 0xFFFFFF)) << 24);
        long mixed = tag ^ (tag >>> 33);
        mixed *= 0xff51afd7ed558ccdL;
        int slot = (int) ((mixed ^ (mixed >>> 33)) & CACHE_MASK);

        long entry = DIRECT_HEIGHT_CACHE[slot];
        if (entry != 0L && (entry & 0x0000FFFFFFFFFFFFL) == tag) {
            return ((int) (entry >>> 48)) - 2048;
        }

        int computed = generator.getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, randomState);
        DIRECT_HEIGHT_CACHE[slot] = tag | (((long) ((computed + 2048) & 0xFFFF)) << 48);
        return computed;
    }

    private static void tickWorld(ServerLevel level) {
        if (level.players().isEmpty()) {
            return;
        }

        UNIQUE_CHUNKS.clear();
        for (ServerPlayer player : level.players()) {
            if (player.isSpectator()) {
                continue;
            }
            int centerChunkX = player.blockPosition().getX() >> 4;
            int centerChunkZ = player.blockPosition().getZ() >> 4;
            for (int dx = -CHUNK_RADIUS; dx <= CHUNK_RADIUS; dx++) {
                for (int dz = -CHUNK_RADIUS; dz <= CHUNK_RADIUS; dz++) {
                    long packed = ((long) (centerChunkX + dx) & 0xFFFFFFFFL)
                            | (((long) (centerChunkZ + dz) & 0xFFFFFFFFL) << 32);
                    UNIQUE_CHUNKS.add(packed);
                }
            }
        }

        if (UNIQUE_CHUNKS.isEmpty()) {
            return;
        }

        RandomSource random = level.getRandom();
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        RandomState randomState = level.getChunkSource().randomState();
        var iterator = UNIQUE_CHUNKS.iterator();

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

            for (int i = 0; i < SAMPLES_PER_CHUNK; i++) {
                int x = baseX + random.nextInt(16);
                int z = baseZ + random.nextInt(16);

                // Fast local heightmap lookup (O(1) array read, zero noise evaluation!)
                int currentSurfaceY = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15);
                int y = currentSurfaceY + random.nextIntBetweenInclusive(-10, 6);
                MUTABLE_POS.set(x, y, z);

                BlockState currentState = chunk.getBlockState(MUTABLE_POS);

                // Fast exit for 98% of samples before touching biome or ChunkGenerator noise!
                boolean isAir = currentState.isAir();
                boolean isSpawner = !isAir && currentState.is(ModBlocks.ATTENDER_SPAWNER);
                if (!isAir && !isSpawner) {
                    continue;
                }

                if (!level.getBiome(MUTABLE_POS).is(ModEntities.BLASTED_WASTES_KEY)) {
                    continue;
                }

                // Bubble buried Drone Spawners upward toward the surface
                if (isSpawner) {
                    NEIGHBOR_POS.setWithOffset(MUTABLE_POS, Direction.UP);
                    BlockState aboveState = level.getBlockState(NEIGHBOR_POS);
                    if (isRegenerableGroundOrRock(aboveState)
                            && level.getEntities(null, new AABB(NEIGHBOR_POS)).isEmpty()) {
                        var oldBe = level.getBlockEntity(MUTABLE_POS);
                        var savedTag = oldBe != null ? oldBe.saveWithoutMetadata(level.registryAccess()) : null;

                        level.setBlock(MUTABLE_POS, aboveState, 3);
                        level.setBlock(NEIGHBOR_POS, currentState, 3);

                        var newBe = level.getBlockEntity(NEIGHBOR_POS);
                        if (savedTag != null && newBe != null) {
                            newBe.loadWithComponents(
                                    TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), savedTag));
                        }
                        level.sendParticles(ParticleTypes.FLAME, x + 0.5, y + 1.5, z + 0.5, 6, 0.25, 0.25, 0.25, 0.02);
                    }
                    continue;
                }

                // Check ground/rock neighbors first (fast O(1) block reads) before querying
                // cached worldgen height
                int candidateCount = 0;
                for (Direction dir : Direction.values()) {
                    NEIGHBOR_POS.setWithOffset(MUTABLE_POS, dir);
                    BlockState neighbor = level.getBlockState(NEIGHBOR_POS);
                    if (isRegenerableGroundOrRock(neighbor)) {
                        NEIGHBOR_CANDIDATES[candidateCount++] = neighbor;
                    }
                }
                if (candidateCount == 0) {
                    continue;
                }

                // Now check cached original worldgen hill/valley height (computed at most ONCE
                // per (x, z) column!)
                int originalSurfaceY = getCachedOriginalSurfaceY(level, generator, randomState, x, z);
                if (y >= originalSurfaceY) {
                    continue;
                }

                if (!level.getEntities(null, new AABB(MUTABLE_POS)).isEmpty()) {
                    continue;
                }

                BlockState chosen = NEIGHBOR_CANDIDATES[random.nextInt(candidateCount)];
                if (chosen.is(Blocks.GRASS_BLOCK) && level.getBlockState(MUTABLE_POS.above()).isSolid()) {
                    chosen = Blocks.DIRT.defaultBlockState();
                }

                level.setBlock(MUTABLE_POS, chosen, 3);
                if (random.nextInt(4) == 0) {
                    level.sendParticles(
                            ParticleTypes.ASH,
                            x + 0.5, y + 1.05, z + 0.5,
                            2, 0.25, 0.1, 0.25, 0.01);
                }
            }
        }
    }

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
