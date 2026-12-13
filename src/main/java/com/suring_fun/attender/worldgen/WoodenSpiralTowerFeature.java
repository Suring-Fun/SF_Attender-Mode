package com.suring_fun.attender.worldgen;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;

public class WoodenSpiralTowerFeature implements Feature {

    public static final WoodenSpiralTowerFeature INSTANCE = new WoodenSpiralTowerFeature();
    public static final MapCodec<WoodenSpiralTowerFeature> CODEC = MapCodec.unit(INSTANCE);

    @Override
    public MapCodec<? extends Feature> codec() {
        return CODEC;
    }

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator chunkGenerator, RandomSource random,
            BlockPos surfaceOrigin) {
        BlockState ground = level.getBlockState(surfaceOrigin.below());
        if (!ground.isSolid() || ground.is(Blocks.MANGROVE_PLANKS) || ground.is(Blocks.CRIMSON_PLANKS)) {
            return false;
        }

        int minY = level.getMinY() + 1;
        int maxY = surfaceOrigin.getY() + 18;

        int fireproofY = -20;

        BlockState upperWall = Blocks.MANGROVE_PLANKS.defaultBlockState();
        BlockState upperPillar = Blocks.MANGROVE_LOG.defaultBlockState();
        BlockState upperStair = Blocks.MANGROVE_STAIRS.defaultBlockState();
        BlockState upperDoor = Blocks.MANGROVE_DOOR.defaultBlockState();

        BlockState lowerWall = Blocks.CRIMSON_PLANKS.defaultBlockState();
        BlockState lowerPillar = Blocks.CRIMSON_STEM.defaultBlockState();
        BlockState lowerStair = Blocks.CRIMSON_STAIRS.defaultBlockState();
        BlockState lowerDoor = Blocks.CRIMSON_DOOR.defaultBlockState();

        BlockState lightBlock = Blocks.SHROOMLIGHT.defaultBlockState();
        BlockState window = Blocks.GLASS.defaultBlockState();
        BlockState air = Blocks.AIR.defaultBlockState();

        // 4 угловые площадки (где abs(dx) + abs(dz) == 2) по часовой стрелке
        // 4 угловые площадки по часовой стрелке
        int[][] cornerLandings = {
                { -1, -1 }, // 0: СЗ
                { 1, -1 }, // 1: СВ
                { 1, 1 }, // 2: ЮВ
                { -1, 1 } // 3: ЮЗ
        };

        // Ступенька на уровне y ведёт ОТ угла (stepIndex - 1) К углу (stepIndex) на том
        // же уровне y!
        int[][] attachedStairs = {
                { -1, 0 }, // 0: Запад (поднимает из ЮЗ в СЗ на уровень y)
                { 0, -1 }, // 1: Север (поднимает из СЗ в СВ на уровень y)
                { 1, 0 }, // 2: Восток (поднимает из СВ в ЮВ на уровень y)
                { 0, 1 } // 3: Юг (поднимает из ЮВ в ЮЗ на уровень y)
        };
        Direction[] stairFacings = {
                Direction.NORTH, // Запад -> на север в СЗ
                Direction.EAST, // Север -> на восток в СВ
                Direction.SOUTH, // Восток -> на юг в ЮВ
                Direction.WEST // Юг -> на запад в ЮЗ
        };

        // ПРОХОД 1: Стены, окна, центральный столб и плавная спиральная лестница с
        // угловыми площадками
        for (int y = minY; y <= maxY; y++) {
            boolean isFireproof = y <= fireproofY + random.nextIntBetweenInclusive(-3, 3);
            BlockState wall = isFireproof ? lowerWall : upperWall;
            BlockState pillar = isFireproof ? lowerPillar : upperPillar;
            BlockState stairBase = isFireproof ? lowerStair : upperStair;

            int stepIndex = Math.floorMod(y, 4);

            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    BlockPos pos = new BlockPos(surfaceOrigin.getX() + dx, y, surfaceOrigin.getZ() + dz);

                    if (level.getBlockState(pos).is(Blocks.BEDROCK)) {
                        continue;
                    }

                    boolean isCorner = Math.abs(dx) == 2 && Math.abs(dz) == 2;
                    boolean isWall = Math.abs(dx) == 2 || Math.abs(dz) == 2;

                    if (isCorner) {
                        if (y == maxY) {
                            level.setBlock(pos, getCornerStair(stairBase, dx, Half.BOTTOM), 2);
                        } else {
                            level.setBlock(pos, pillar, 2);
                        }
                    } else if (isWall) {
                        boolean isCenterOfWall = (dx == 0 && Math.abs(dz) == 2) || (dz == 0 && Math.abs(dx) == 2);
                        boolean isSouthDoorSide = (dx == 0 && dz == 2);

                        if (isCenterOfWall && !isSouthDoorSide) {
                            level.setBlock(pos, window, 2);
                        } else {
                            level.setBlock(pos, wall, 2);
                        }
                    } else if (dx == 0 && dz == 0) {
                        if (Math.floorMod(y, 4) == 0) {
                            level.setBlock(pos, lightBlock, 2);
                        } else {
                            level.setBlock(pos, pillar, 2);
                        }
                    } else {
                        level.setBlock(pos, air, 2);
                    }
                }
            }

            if (y == minY) {
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx != 0 || dz != 0) {
                            level.setBlock(new BlockPos(surfaceOrigin.getX() + dx, y, surfaceOrigin.getZ() + dz), wall,
                                    2);
                        }
                    }
                }
                continue;
            }

            // 1) Ставим полноценный блок площадки в углу (abs(dx) + abs(dz) == 2)
            int lx = cornerLandings[stepIndex][0];
            int lz = cornerLandings[stepIndex][1];
            BlockPos landingPos = new BlockPos(surfaceOrigin.getX() + lx, y, surfaceOrigin.getZ() + lz);
            level.setBlock(landingPos, wall, 2);

            // 2) Пристраиваем ступеньку на этом же уровне y к площадке для плавного подъёма
            // на y + 1
            int sx = attachedStairs[stepIndex][0];
            int sz = attachedStairs[stepIndex][1];
            BlockPos stairPos = new BlockPos(surfaceOrigin.getX() + sx, y, surfaceOrigin.getZ() + sz);
            level.setBlock(stairPos, stairBase.setValue(StairBlock.FACING, stairFacings[stepIndex]), 2);
        }

        // ПРОХОД 2: Двери каждые 10 блоков (с гарантированным выходом на
        // площадку/ступеньку)
        for (int y = minY + 1; y <= maxY - 3; y++) {
            int relY = y - surfaceOrigin.getY();
            if (relY % 10 == 0) {
                boolean isFireproof = y <= fireproofY + random.nextIntBetweenInclusive(-3, 3);
                BlockState wall = isFireproof ? lowerWall : upperWall;
                BlockState doorBase = isFireproof ? lowerDoor : upperDoor;

                BlockPos outsideBottom = new BlockPos(surfaceOrigin.getX(), y, surfaceOrigin.getZ() + 3);
                BlockPos outsideTop = outsideBottom.above();
                boolean isLiquidOutside = !level.getFluidState(outsideBottom).isEmpty()
                        || !level.getFluidState(outsideTop).isEmpty();

                if (!isLiquidOutside) {
                    BlockPos doorBottom = new BlockPos(surfaceOrigin.getX(), y, surfaceOrigin.getZ() + 2);
                    BlockPos doorTop = doorBottom.above();

                    // Внутри прямо перед дверью (0, y - 1, +1) ставим опорный блок, чтобы не
                    // провалиться в виток лестницы
                    BlockPos insideLanding = new BlockPos(surfaceOrigin.getX(), y - 1, surfaceOrigin.getZ() + 1);
                    if (level.getBlockState(insideLanding).isAir()) {
                        level.setBlock(insideLanding, wall, 2);
                    }

                    level.setBlock(doorBottom.below(), wall, 2);
                    level.setBlock(outsideBottom.below(), wall, 2);

                    BlockState doorState = doorBase.setValue(DoorBlock.FACING, Direction.NORTH);
                    level.setBlock(doorBottom, doorState.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER), 2);
                    level.setBlock(doorTop, doorState.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 2);
                }
            }
        }

        // ПРОХОД 3: Скругление цоколя и карниза крыши
        addRoundedTrim(level, surfaceOrigin, surfaceOrigin.getY(), upperStair, Half.BOTTOM);
        addRoundedTrim(level, surfaceOrigin, maxY, upperStair, Half.TOP);

        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (Math.abs(dx) == 2 || Math.abs(dz) == 2) {
                    BlockPos topPos = new BlockPos(surfaceOrigin.getX() + dx, maxY + 1, surfaceOrigin.getZ() + dz);
                    if (Math.abs(dx) == 2 && Math.abs(dz) == 2) {
                        level.setBlock(topPos, getCornerStair(upperStair, dx, Half.BOTTOM), 2);
                    } else if ((dx + dz) % 2 == 0) {
                        level.setBlock(topPos, upperWall, 2);
                    }
                }
            }
        }

        return true;
    }

    private void addRoundedTrim(WorldGenLevel level, BlockPos origin, int y, BlockState stairBase, Half half) {
        for (int i = -1; i <= 1; i++) {
            BlockPos northPos = new BlockPos(origin.getX() + i, y, origin.getZ() - 3);
            if (level.getBlockState(northPos).isAir()) {
                level.setBlock(northPos,
                        stairBase.setValue(StairBlock.FACING, Direction.SOUTH).setValue(StairBlock.HALF, half), 2);
            }

            if (!(y == origin.getY() && i == 0)) {
                BlockPos southPos = new BlockPos(origin.getX() + i, y, origin.getZ() + 3);
                if (level.getBlockState(southPos).isAir()) {
                    level.setBlock(southPos,
                            stairBase.setValue(StairBlock.FACING, Direction.NORTH).setValue(StairBlock.HALF, half), 2);
                }
            }
            BlockPos westPos = new BlockPos(origin.getX() - 3, y, origin.getZ() + i);
            if (level.getBlockState(westPos).isAir()) {
                level.setBlock(westPos,
                        stairBase.setValue(StairBlock.FACING, Direction.EAST).setValue(StairBlock.HALF, half), 2);
            }
            BlockPos eastPos = new BlockPos(origin.getX() + 3, y, origin.getZ() + i);
            if (level.getBlockState(eastPos).isAir()) {
                level.setBlock(eastPos,
                        stairBase.setValue(StairBlock.FACING, Direction.WEST).setValue(StairBlock.HALF, half), 2);
            }
        }
    }

    private BlockState getCornerStair(BlockState stairBase, int dx, Half half) {
        Direction facing = (dx < 0) ? Direction.EAST : Direction.WEST;
        return stairBase.setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, half);
    }
}