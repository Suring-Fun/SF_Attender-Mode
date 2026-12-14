package com.suring_fun.attender.worldgen;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.entity.vehicle.minecart.Minecart;
import net.minecraft.world.entity.vehicle.minecart.MinecartChest;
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
    private static final int TIER_COUNT = 6;
    /**
     * Шаг сетки в блоках (чем меньше число, тем чаще параллельные ветки; 16 = до 1
     * ветки на чанк на ярус)
     */
    private static final int GRID_STEP = 18;
    /** Вероятность появления магистрали в ячейке сетки (0.0f - 1.0f) */
    private static final float LINE_CHANCE = 0.85f;
    /** Нижняя и верхняя границы высот Y для всех ярусов */
    private static final int MIN_Y = -58;
    private static final int MAX_Y = 14;
    /** Шаг установки блоков с редстоун-факелами (каждый 4-й блок) */
    private static final int TORCH_INTERVAL = 4;
    /** Шанс спавна вагонетки на 16-блоковом сегменте */
    private static final float MINECART_CHANCE = 0.20f;
    private static final int ROOF_TRACE_HEIGHT = 100;
    private static final int ARCH_EXTEND_RADIUS = 12;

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

        /**
     * Проверяет, не находится ли точка свода/стенки внутри просвета
     * другого перпендикулярного туннеля (на 1..4 блока выше его рельсов).
     */
    private boolean isInsideOtherTunnel(WorldGenLevel level, BlockPos pos) {
        BlockPos.MutableBlockPos cursor = pos.mutable();
        // Просвет туннеля имеет высоту 4 блока над рельсами (dy от 1 до 5, рельсы на dy = 1)
        for (int down = 1; down <= 4; down++) {
            cursor.move(Direction.DOWN);
            BlockState below = level.getBlockState(cursor);
            if (below.is(Blocks.RAIL) || below.is(Blocks.POWERED_RAIL)) {
                return true;
            }
        }
        return false;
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
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockState shellBlock = Blocks.POLISHED_BLACKSTONE.defaultBlockState();

        BlockPos segmentOrigin = new BlockPos(startX, y, startZ);

        // Расширенный буфер чтения: [-12 .. +27] -> 40 элементов (индекс i +
        // ARCH_EXTEND_RADIUS)
        int totalScanLen = 16 + ARCH_EXTEND_RADIUS * 2;
        boolean[] rawUpperArch = new boolean[totalScanLen];
        boolean[] lowerOreHit = new boolean[16];

        // ============================================================
        // ПРОХОД 1: Сканирование [-12..27] и прорезка воздуха только в [0..15]
        // ============================================================
        for (int i = -ARCH_EXTEND_RADIUS; i < 16 + ARCH_EXTEND_RADIUS; i++) {
            BlockPos basePos = segmentOrigin.relative(axisDir, i);
            boolean insideCurrentChunk = (i >= 0 && i < 16);

            // Если вышли за пределы текущего чанка — страхуемся проверкой, что соседний
            // чанк загружен
            if (!insideCurrentChunk && !level.hasChunk(basePos.getX() >> 4, basePos.getZ() >> 4)) {
                continue;
            }

            int scanIdx = i + ARCH_EXTEND_RADIUS;

            for (int dSide = -4; dSide <= 4; dSide++) {
                for (int dy = -2; dy <= 5; dy++) {
                    int distSq = dSide * dSide + (dy - 1) * (dy - 1);
                    if (distSq > 16) {
                        continue;
                    }

                    BlockPos targetPos = basePos.relative(sideDir, dSide).above(dy);
                    BlockState existing = level.getBlockState(targetPos);

                    if (isProtectedRailBlock(existing)) {
                        continue;
                    }

                    if (distSq <= 9) {
                        if (isOreBlock(existing)) {
                            if (dy >= 1) {
                                rawUpperArch[scanIdx] = true;
                            } else if (insideCurrentChunk) {
                                lowerOreHit[i] = true;
                            }
                        }

                        // Меняем блоки ТОЛЬКО внутри текущего чанка [0..15]
                        if (insideCurrentChunk && !existing.isAir()) {
                            level.setBlock(targetPos, air, 2);
                        }
                    } else if (dy >= 1 && !rawUpperArch[scanIdx]) {
                        if (hasHazardAbove(level, targetPos, ROOF_TRACE_HEIGHT)) {
                            rawUpperArch[scanIdx] = true;
                        }
                    }
                }
            }
        }

        // ============================================================
        // 1D-СВЁРТКА: Сворачиваем окно [i - 12 .. i + 12] для каждого блока [0..15]
        // ============================================================
        boolean[] finalUpperArch = new boolean[16];
        for (int i = 0; i < 16; i++) {
            int centerIdx = i + ARCH_EXTEND_RADIUS;
            for (int offset = -ARCH_EXTEND_RADIUS; offset <= ARCH_EXTEND_RADIUS; offset++) {
                if (rawUpperArch[centerIdx + offset]) {
                    finalUpperArch[i] = true;
                    break;
                }
            }
        }

        // ============================================================
        // ПРОХОД 2: Установка панциря, основания, рельсов и вагонеток в [0..15]
        // ============================================================
        for (int i = 0; i < 16; i++) {
            BlockPos basePos = segmentOrigin.relative(axisDir, i);
            BlockPos railPos = basePos.above();

            for (int dSide = -4; dSide <= 4; dSide++) {
                for (int dy = -2; dy <= 5; dy++) {
                    int distSq = dSide * dSide + (dy - 1) * (dy - 1);
                    if (distSq <= 9 || distSq > 16) {
                        continue;
                    }

                    BlockPos targetPos = basePos.relative(sideDir, dSide).above(dy);
                    BlockState existing = level.getBlockState(targetPos);

                    if (isProtectedRailBlock(existing)) {
                        continue;
                    }

                    if (dy >= 1) {
                        if (finalUpperArch[i] && !isInsideOtherTunnel(level, targetPos)) {
                            level.setBlock(targetPos, shellBlock, 2);
                        }
                    } else {
                        if (!existing.getFluidState().isEmpty() || lowerOreHit[i]) {
                            level.setBlock(targetPos, shellBlock, 2);
                        }
                    }
                }
            }

            if (!level.getBlockState(basePos).is(Blocks.BEDROCK)
                    && !level.getBlockState(railPos).is(Blocks.BEDROCK)) {
                level.setBlock(basePos, baseBlock, 2);
                level.setBlock(railPos, railState, 2);

                if (isPoweredVariant && (i % TORCH_INTERVAL == 0)) {
                    BlockPos sideBlockPos = basePos.relative(sideDir, 1);
                    BlockPos torchPos = sideBlockPos.above();

                    if (!level.getBlockState(sideBlockPos).is(Blocks.BEDROCK)
                            && !level.getBlockState(torchPos).is(Blocks.BEDROCK)) {
                        level.setBlock(sideBlockPos, baseBlock, 2);
                        level.setBlock(torchPos, Blocks.REDSTONE_TORCH.defaultBlockState(), 2);
                    }
                }

                if (i == 6 && random.nextFloat() < MINECART_CHANCE) {
                    spawnRandomMinecart(level, random, railPos, alongX);
                }
            }
        }
    }

    private boolean isOreBlock(BlockState state) {
        // Охватывает все ванильные руды (включая глубинные и незерские) по тегу или
        // названию блока
        return state.is(Blocks.COAL_ORE)
                || state.is(Blocks.IRON_ORE)
                || state.is(Blocks.COPPER_ORE)
                || state.is(Blocks.GOLD_ORE)
                || state.is(Blocks.REDSTONE_ORE)
                || state.is(Blocks.EMERALD_ORE)
                || state.is(Blocks.LAPIS_ORE)
                || state.is(Blocks.DIAMOND_ORE)
                || state.is(Blocks.ANCIENT_DEBRIS);
    }
    private boolean hasHazardAbove(WorldGenLevel level, BlockPos shellPos, int traceHeight) {
        int maxY = level.getMaxY();
        BlockPos.MutableBlockPos cursor = shellPos.mutable();

        for (int step = 0; step <= traceHeight && cursor.getY() <= maxY; step += 3) {
            BlockState state = level.getBlockState(cursor);

            if (!state.getFluidState().isEmpty()
                    || state.getBlock() instanceof net.minecraft.world.level.block.FallingBlock) {
                return true;
            }

            if (state.isSolidRender()) {
                return false;
            }

            cursor.move(Direction.UP, 3);
        }
        return false;
    }


    private boolean isProtectedRailBlock(BlockState state) {
        return state.is(Blocks.BEDROCK)
                || state.is(Blocks.RAIL)
                || state.is(Blocks.POWERED_RAIL)
                || state.is(Blocks.REDSTONE_TORCH)
                || state.is(Blocks.POLISHED_BLACKSTONE_BRICKS)
                || state.is(Blocks.GLOWSTONE);
    }

    private void spawnRandomMinecart(WorldGenLevel level, RandomSource random, BlockPos railPos, boolean alongX) {
        AbstractMinecart cart;
        float roll = random.nextFloat();

        if (roll < 0.45f) {
            // 45% — обычная пустая вагонетка
            cart = EntityTypes.MINECART.create(level.getLevel(), EntitySpawnReason.CHUNK_GENERATION);
        } else if (roll < 0.75f) {
            // 30% — вагонетка с ТНТ
            cart = EntityTypes.TNT_MINECART.create(level.getLevel(), EntitySpawnReason.CHUNK_GENERATION);
        } else {
            // 25% — вагонетка с сундуком и лутом от деревянной башни
            MinecartChest chestCart = EntityTypes.CHEST_MINECART.create(
                    level.getLevel(), EntitySpawnReason.CHUNK_GENERATION);
            if (chestCart != null) {
                chestCart.setLootTable(WoodenSpiralTowerFeature.TOWER_CHEST_LOOT, random.nextLong());
            }
            cart = chestCart;
        }

        if (cart != null) {
            cart.snapTo(
                    railPos.getX() + 0.5,
                    railPos.getY() + 0.1,
                    railPos.getZ() + 0.5,
                    alongX ? 90.0F : 0.0F,
                    0.0F);
            level.addFreshEntity(cart);
        }
    }
}
