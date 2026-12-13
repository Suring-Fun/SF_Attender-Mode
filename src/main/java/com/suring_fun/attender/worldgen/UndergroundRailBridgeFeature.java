package com.suring_fun.attender.worldgen;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.vehicle.minecart.Minecart;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;

public class UndergroundRailBridgeFeature implements Feature {

    public static final UndergroundRailBridgeFeature INSTANCE = new UndergroundRailBridgeFeature();
    public static final MapCodec<UndergroundRailBridgeFeature> CODEC = MapCodec.unit(INSTANCE);

    // ==========================================
    // НАСТРОЙКИ ПЛОТНОСТИ И ЯРУСОВ МАГИСТРАЛЕЙ
    // ==========================================
    /** Количество высотных ярусов для переплетения дорог */
    private static final int TIER_COUNT = 3;
    /** Шаг сетки в блоках (чем меньше число, тем чаще параллельные ветки; 16 = до 1 ветки на чанк на ярус) */
    private static final int GRID_STEP = 20;
    /** Вероятность появления магистрали в ячейке сетки (0.0f - 1.0f) */
    private static final float LINE_CHANCE = 0.85f;
    /** Нижняя и верхняя границы высот Y для всех ярусов */
    private static final int MIN_Y = -42;
    private static final int MAX_Y = 14;
    /** Шаг установки блоков с редстоун-факелами (каждый 4-й блок) */
    private static final int TORCH_INTERVAL = 4;
    /** Шанс спавна вагонетки на 16-блоковом сегменте */
    private static final float MINECART_CHANCE = 0.20f;

    @Override
    public MapCodec<? extends Feature> codec() {
        return CODEC;
    }

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator chunkGenerator, RandomSource random, BlockPos origin) {
        int chunkStartX = (origin.getX() >> 4) << 4;
        int chunkStartZ = (origin.getZ() >> 4) << 4;
        long worldSeed = level.getSeed();

        boolean placedAny = false;
        int totalHeightSpan = MAX_Y - MIN_Y;
        int tierHeight = Math.max(4, totalHeightSpan / TIER_COUNT);

        // Проходим по каждому высотному ярусу независимо
        for (int tier = 0; tier < TIER_COUNT; tier++) {
            int tierMinY = MIN_Y + tier * tierHeight;
            int tierMaxY = (tier == TIER_COUNT - 1) ? MAX_Y : (tierMinY + tierHeight - 2);
            long tierSalt = tier * 0x9E3779B97F4A7C15L;

            // 1. Магистраль вдоль оси X на текущем ярусе
            int gridZ = Math.floorDiv(chunkStartZ, GRID_STEP);
            long hashX = worldSeed ^ (gridZ * 341873128712L) ^ tierSalt ^ 0x1A2B3C4DL;
            RandomSource lineRandX = RandomSource.create(hashX);

            if (lineRandX.nextFloat() < LINE_CHANCE) {
                int trackZ = gridZ * GRID_STEP + lineRandX.nextInt(GRID_STEP);
                int trackY = lineRandX.nextIntBetweenInclusive(tierMinY, tierMaxY);
                boolean isPowered = lineRandX.nextBoolean();

                int startChunkX = lineRandX.nextIntBetweenInclusive(-200, 200);
                int lengthChunks = lineRandX.nextIntBetweenInclusive(15, 40);
                int currentChunkX = chunkStartX >> 4;

                if (trackZ >= chunkStartZ && trackZ < chunkStartZ + 16
                        && Math.floorMod(currentChunkX - startChunkX, 45) < lengthChunks) {
                    buildChunkSegment(level, random, chunkStartX, trackY, trackZ, true, isPowered);
                    placedAny = true;
                }
            }

            // 2. Перпендикулярная магистраль вдоль оси Z на текущем ярусе
            int gridX = Math.floorDiv(chunkStartX, GRID_STEP);
            long hashZ = worldSeed ^ (gridX * 132897987541L) ^ tierSalt ^ 0x5E6F7A8BL;
            RandomSource lineRandZ = RandomSource.create(hashZ);

            if (lineRandZ.nextFloat() < LINE_CHANCE) {
                int trackX = gridX * GRID_STEP + lineRandZ.nextInt(GRID_STEP);
                int trackY = lineRandZ.nextIntBetweenInclusive(tierMinY, tierMaxY);
                boolean isPowered = lineRandZ.nextBoolean();

                int startChunkZ = lineRandZ.nextIntBetweenInclusive(-200, 200);
                int lengthChunks = lineRandZ.nextIntBetweenInclusive(15, 40);
                int currentChunkZ = chunkStartZ >> 4;

                if (trackX >= chunkStartX && trackX < chunkStartX + 16
                        && Math.floorMod(currentChunkZ - startChunkZ, 45) < lengthChunks) {
                    buildChunkSegment(level, random, trackX, trackY, chunkStartZ, false, isPowered);
                    placedAny = true;
                }
            }
        }

        return placedAny;
    }

    private void buildChunkSegment(WorldGenLevel level, RandomSource random, int startX, int y, int startZ,
            boolean alongX, boolean isPoweredVariant) {
        Direction axisDir = alongX ? Direction.EAST : Direction.SOUTH;
        Direction sideDir = alongX ? Direction.SOUTH : Direction.EAST;
        RailShape railShape = alongX ? RailShape.EAST_WEST : RailShape.NORTH_SOUTH;

        BlockState baseBlock = isPoweredVariant
                ? Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState()
                : Blocks.GLOWSTONE.defaultBlockState();
        BlockState railState = isPoweredVariant
                ? Blocks.POWERED_RAIL.defaultBlockState()
                        .setValue(PoweredRailBlock.SHAPE, railShape)
                        .setValue(PoweredRailBlock.POWERED, true)
                : Blocks.RAIL.defaultBlockState()
                        .setValue(RailBlock.SHAPE, railShape);

        BlockPos segmentOrigin = new BlockPos(startX, y, startZ);

        for (int i = 0; i < 16; i++) {
            BlockPos basePos = segmentOrigin.relative(axisDir, i);
            BlockPos railPos = basePos.above();

            BlockState currentBase = level.getBlockState(basePos);
            BlockState currentRail = level.getBlockState(railPos);

            boolean canPlaceBase = currentBase.isAir()
                    || currentBase.is(Blocks.GLOWSTONE)
                    || currentBase.is(Blocks.POLISHED_BLACKSTONE_BRICKS);
            boolean canPlaceRail = currentRail.isAir()
                    || currentRail.is(Blocks.RAIL)
                    || currentRail.is(Blocks.POWERED_RAIL);

            if (canPlaceBase && canPlaceRail) {
                level.setBlock(basePos, baseBlock, 2);
                level.setBlock(railPos, railState, 2);

                // Ставим блок сбоку и факел сверху на каждый TORCH_INTERVAL-й (4-й) блок
                if (isPoweredVariant && (i % TORCH_INTERVAL == 0)) {
                    BlockPos sideBlockPos = basePos.relative(sideDir, 1);
                    BlockPos torchPos = sideBlockPos.above();

                    if (level.getBlockState(sideBlockPos).isAir() && level.getBlockState(torchPos).isAir()) {
                        level.setBlock(sideBlockPos, baseBlock, 2);
                        level.setBlock(torchPos, Blocks.REDSTONE_TORCH.defaultBlockState(), 2);
                    }
                }

                // Спавн вагонетки на рельсах
                if (i == 6 && random.nextFloat() < MINECART_CHANCE) {
                    Minecart minecart = EntityTypes.MINECART.create(level.getLevel(), EntitySpawnReason.CHUNK_GENERATION);
                    if (minecart != null) {
                        minecart.snapTo(railPos.getX() + 0.5, railPos.getY() + 0.1, railPos.getZ() + 0.5,
                                alongX ? 90.0F : 0.0F, 0.0F);
                        level.addFreshEntity(minecart);
                    }
                }
            }
        }
    }
}
