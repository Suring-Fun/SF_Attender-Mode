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

public final class BlastedWastesRegenHandler {
    private static final int CHUNK_RADIUS = 2;
    private static final int SAMPLES_PER_CHUNK = 128;

    private static final int CACHE_SIZE = 1 << 19; // 524,288 slots * 8 bytes = 4 MB per active ServerLevel
    private static final int CACHE_MASK = CACHE_SIZE - 1;

    private static final Map<ServerLevel, BlastedWastesRegenHandler> INSTANCES = new WeakHashMap<>();

    // Per-ServerLevel instance state (isolated across dimensions & world reloads!)
    private final long[] directHeightCache = new long[CACHE_SIZE];
    private final LongOpenHashSet uniqueChunks = new LongOpenHashSet();
    private final BlockPos.MutableBlockPos mutablePos = new BlockPos.MutableBlockPos();
    private final BlockPos.MutableBlockPos neighborPos = new BlockPos.MutableBlockPos();
    private final BlockState[] neighborCandidates = new BlockState[6];

    private BlastedWastesRegenHandler() {}

    public static void register() {
        ServerTickEvents.END_LEVEL_TICK.register(level -> {
            if (!level.players().isEmpty()) {
                INSTANCES.computeIfAbsent(level, k -> new BlastedWastesRegenHandler()).tick(level);
            }
        });

        ServerLevelEvents.UNLOAD.register((server, level) -> INSTANCES.remove(level));
    }

    private int getCachedOriginalSurfaceY(
            ServerLevel level,
            ChunkGenerator generator,
            RandomState randomState,
            int x,
            int z) {
        long tag = ((long) (x & 0xFFFFFF)) | (((long) (z & 0xFFFFFF)) << 24);
        long mixed = tag ^ (tag >>> 33);
        mixed *= 0xff51afd7ed558ccdL;
        int slot = (int) ((mixed ^ (mixed >>> 33)) & CACHE_MASK);

        long entry = this.directHeightCache[slot];
        if (entry != 0L && (entry & 0x0000FFFFFFFFFFFFL) == tag) {
            return ((int) (entry >>> 48)) - 2048;
        }

        int computed = generator.getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, randomState);
        this.directHeightCache[slot] = tag | (((long) ((computed + 2048) & 0xFFFF)) << 48);
        return computed;
    }

    private void tick(ServerLevel level) {
        this.uniqueChunks.clear();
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

            for (int i = 0; i < SAMPLES_PER_CHUNK; i++) {
                int x = baseX + random.nextInt(16);
                int z = baseZ + random.nextInt(16);

                int currentSurfaceY = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15);
                int y = currentSurfaceY + random.nextIntBetweenInclusive(-24, 6);
                this.mutablePos.set(x, y, z);

                BlockState currentState = chunk.getBlockState(this.mutablePos);
                boolean isAir = currentState.isAir();
                boolean isSpawner = !isAir && currentState.is(ModBlocks.ATTENDER_SPAWNER);
                if (!isAir && !isSpawner) {
                    continue;
                }

                if (!level.getBiome(this.mutablePos).is(ModEntities.BLASTED_WASTES_KEY)) {
                    continue;
                }

                // Bubble buried Drone Spawners upward toward the surface
                if (isSpawner) {
                    this.neighborPos.setWithOffset(this.mutablePos, Direction.UP);
                    BlockState aboveState = level.getBlockState(this.neighborPos);
                    if (isRegenerableGroundOrRock(aboveState) && level.getEntities(null, new AABB(this.neighborPos)).isEmpty()) {
                        var oldBe = level.getBlockEntity(this.mutablePos);
                        var savedTag = oldBe != null ? oldBe.saveWithoutMetadata(level.registryAccess()) : null;

                        level.setBlock(this.mutablePos, aboveState, 3);
                        level.setBlock(this.neighborPos, currentState, 3);

                        var newBe = level.getBlockEntity(this.neighborPos);
                        if (savedTag != null && newBe != null) {
                            newBe.loadWithComponents(
                                    TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), savedTag));
                        }
                        level.sendParticles(ParticleTypes.FLAME, x + 0.5, y + 1.5, z + 0.5, 6, 0.25, 0.25, 0.25, 0.02);
                    }
                    continue;
                }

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

                int originalSurfaceY = this.getCachedOriginalSurfaceY(level, generator, randomState, x, z);
                if (y >= originalSurfaceY) {
                    continue;
                }

                if (!level.getEntities(null, new AABB(this.mutablePos)).isEmpty()) {
                    continue;
                }

                BlockState chosen = this.neighborCandidates[random.nextInt(candidateCount)];
                if (chosen.is(Blocks.GRASS_BLOCK) && level.getBlockState(this.mutablePos.above()).isSolid()) {
                    chosen = Blocks.DIRT.defaultBlockState();
                }

                level.setBlock(this.mutablePos, chosen, 3);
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
