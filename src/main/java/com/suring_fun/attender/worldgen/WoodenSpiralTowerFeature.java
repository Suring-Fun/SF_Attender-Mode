package com.suring_fun.attender.worldgen;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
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

        int[][] cornerLandings = {
                { -1, -1 }, // 0: СЗ
                { 1, -1 }, // 1: СВ
                { 1, 1 }, // 2: ЮВ
                { -1, 1 } // 3: ЮЗ
        };

        int[][] attachedStairs = {
                { -1, 0 }, // 0: Запад -> СЗ
                { 0, -1 }, // 1: Север -> СВ
                { 1, 0 }, // 2: Восток -> ЮВ
                { 0, 1 } // 3: Юг -> ЮЗ
        };
        Direction[] stairFacings = {
                Direction.NORTH,
                Direction.EAST,
                Direction.SOUTH,
                Direction.WEST
        };

        // ПРОХОД 1: Стены, окна, центральный столб и спиральная лестница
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
                        // Делаем окна и в наземной и в подземной частях.
                        if (isCenterOfWall) {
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

            int lx = cornerLandings[stepIndex][0];
            int lz = cornerLandings[stepIndex][1];
            level.setBlock(new BlockPos(surfaceOrigin.getX() + lx, y, surfaceOrigin.getZ() + lz), wall, 2);

            int sx = attachedStairs[stepIndex][0];
            int sz = attachedStairs[stepIndex][1];
            BlockPos stairPos = new BlockPos(surfaceOrigin.getX() + sx, y, surfaceOrigin.getZ() + sz);
            level.setBlock(stairPos, stairBase.setValue(StairBlock.FACING, stairFacings[stepIndex]), 2);
        }

        // ПРОХОД 2: Двери каждые 10 блоков со СЛУЧАЙНЫХ сторон башни
        Direction[] horizontalDirs = { Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST };
        for (int y = minY + 1; y <= maxY - 3; y++) {
            int relY = y - surfaceOrigin.getY();
            if (relY % 10 == 0) {
                boolean isFireproof = y <= fireproofY + random.nextIntBetweenInclusive(-3, 3);
                BlockState wall = isFireproof ? lowerWall : upperWall;
                BlockState doorBase = isFireproof ? lowerDoor : upperDoor;

                // Выбираем случайную сторону света для двери на этом этаже
                Direction outDir = horizontalDirs[random.nextInt(horizontalDirs.length)];

                BlockPos doorBottom = surfaceOrigin.atY(y).relative(outDir, 2);
                BlockPos doorTop = doorBottom.above();
                BlockPos outsideBottom = surfaceOrigin.atY(y).relative(outDir, 3);
                BlockPos outsideTop = outsideBottom.above();

                boolean isLiquidOutside = !level.getFluidState(outsideBottom).isEmpty()
                        || !level.getFluidState(outsideTop).isEmpty();

                if (!isLiquidOutside) {
                    // Внутренний порог перед дверью (чтобы не провалиться в шахту)
                    BlockPos insideFloor = surfaceOrigin.atY(y - 1).relative(outDir, 1);
                    if (level.getBlockState(insideFloor).isAir()) {
                        level.setBlock(insideFloor, wall, 2);
                    }

                    // Порог под дверью и мостик снаружи
                    level.setBlock(doorBottom.below(), wall, 2);
                    level.setBlock(outsideBottom.below(), wall, 2);

                    // Дверь смотрит внутрь башни (outDir.getOpposite())
                    BlockState doorState = doorBase.setValue(DoorBlock.FACING, outDir.getOpposite());
                    level.setBlock(doorBottom, doorState.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER), 2);
                    level.setBlock(doorTop, doorState.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 2);
                }
            }
        }

        // ПРОХОД 3: Смотровая площадка и СУНДУК С ЛУТОМ на самой верхушке центрального
        // столба
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx != 0 || dz != 0) {
                    level.setBlock(new BlockPos(surfaceOrigin.getX() + dx, maxY, surfaceOrigin.getZ() + dz), upperWall,
                            2);
                }
            }
        }

        BlockPos chestPos = new BlockPos(surfaceOrigin.getX(), maxY + 1, surfaceOrigin.getZ());
        Direction chestFacing = horizontalDirs[random.nextInt(horizontalDirs.length)];
        level.setBlock(chestPos, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, chestFacing), 2);

        BlockEntity blockEntity = level.getBlockEntity(chestPos);
        if (blockEntity instanceof ChestBlockEntity chest) {
            fillTowerChest(chest, random);
        }

        // ПРОХОД 4: Скругление цоколя и карниза крыши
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

    private void fillTowerChest(ChestBlockEntity chest, RandomSource random) {
        boolean hasLoot = false;

        // 1. Независимый шанс 20%: Лук и стак стрел
        if (random.nextFloat() < 0.20f) {
            chest.setItem(10, new ItemStack(Items.BOW, 1));
            chest.setItem(11, new ItemStack(Items.ARROW, 64));
            hasLoot = true;
        }

        // 2. Независимый шанс 20%: От 4 до 16 эндер-жемчужин
        if (random.nextFloat() < 0.20f) {
            int pearls = random.nextIntBetweenInclusive(4, 16);
            chest.setItem(13, new ItemStack(Items.ENDER_PEARL, pearls));
            hasLoot = true;
        }

        // 3. Топор
        if (random.nextFloat() < 0.10f) {
            chest.setItem(12, new ItemStack(Items.IRON_AXE, 1));
            hasLoot = true;
        }

        // 4. Независимый шанс 20%: Яблоко
        if (random.nextFloat() < 0.20f) {
            int apples = random.nextIntBetweenInclusive(2, 3);
            chest.setItem(15, new ItemStack(Items.APPLE, apples));
            hasLoot = true;
        }

        // 5. Если ничего из вышеперечисленного не выпало (шанс 0.8^3 = 51.2%): 2–3
        // батона
        if (!hasLoot) {
            chest.setItem(13, new ItemStack(Items.BREAD, 1));
        }
    }

    private void addRoundedTrim(WorldGenLevel level, BlockPos origin, int y, BlockState stairBase, Half half) {
        for (int i = -1; i <= 1; i++) {
            BlockPos northPos = new BlockPos(origin.getX() + i, y, origin.getZ() - 3);
            if (level.getBlockState(northPos).isAir()) {
                level.setBlock(northPos,
                        stairBase.setValue(StairBlock.FACING, Direction.SOUTH).setValue(StairBlock.HALF, half), 2);
            }
            BlockPos southPos = new BlockPos(origin.getX() + i, y, origin.getZ() + 3);
            if (level.getBlockState(southPos).isAir()) {
                level.setBlock(southPos,
                        stairBase.setValue(StairBlock.FACING, Direction.NORTH).setValue(StairBlock.HALF, half), 2);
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