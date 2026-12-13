package com.suring_fun.attender.worldgen;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;

public class UndergroundHouseFeature implements Feature {

    public static final UndergroundHouseFeature INSTANCE = new UndergroundHouseFeature();
    public static final MapCodec<UndergroundHouseFeature> CODEC = MapCodec.unit(INSTANCE);

    @Override
    public MapCodec<? extends Feature> codec() {
        return CODEC;
    }

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator chunkGenerator, RandomSource random, BlockPos origin) {
        BlockState ground = level.getBlockState(origin.below());
        // Проверяем твёрдый пол, не в жидкости и не поверх другого уже построенного
        // дома
        if (origin.getY() > 22 || !ground.isSolid() || !level.getFluidState(origin).isEmpty()
                || ground.is(Blocks.POLISHED_BLACKSTONE_BRICKS) || ground.is(Blocks.CRIMSON_PLANKS)) {
            return false;
        }

        // Проверяем, что хотя бы первые 5 блоков над полом свободны (чтобы дом не
        // зарылся целиком в скалу)
        for (int dy = 1; dy <= 5; dy++) {
            if (!level.getBlockState(origin.above(dy)).isAir()) {
                return false;
            }
        }

        int floors = random.nextIntBetweenInclusive(2, 5);
        int floorHeight = 4;

        // Случайно выбираем, на какую из 4 стен будут выходить двери этого дома
        Direction[] horizontalDirs = { Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST };
        Direction doorOutDir = horizontalDirs[random.nextInt(horizontalDirs.length)];
        Direction doorRightDir = doorOutDir.getClockWise();

        BlockState wall = Blocks.CRIMSON_PLANKS.defaultBlockState();
        BlockState pillar = Blocks.CRIMSON_STEM.defaultBlockState();
        BlockState floorBlock = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
        BlockState window = Blocks.GLASS.defaultBlockState();
        BlockState light = Blocks.SHROOMLIGHT.defaultBlockState();
        BlockState air = Blocks.AIR.defaultBlockState();

        // Фундамент под домом (7x7: от -3 до +3)
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                BlockPos base = origin.offset(dx, -1, dz);
                if (!level.getBlockState(base).isSolid()) {
                    level.setBlock(base, floorBlock, 2);
                }
            }
        }

        // Строим этажи
        for (int f = 0; f < floors; f++) {
            int baseY = origin.getY() + f * floorHeight;

            // Координаты двух дверных проёмов на текущем этаже
            BlockPos leftDoorPos = origin.atY(baseY + 1).relative(doorOutDir, 3);
            BlockPos rightDoorPos = leftDoorPos.relative(doorRightDir, 1);

            for (int dy = 0; dy <= floorHeight; dy++) {
                int y = baseY + dy;
                boolean isFloor = (dy == 0);
                boolean isCeiling = (dy == floorHeight);

                for (int dx = -3; dx <= 3; dx++) {
                    for (int dz = -3; dz <= 3; dz++) {
                        BlockPos pos = new BlockPos(origin.getX() + dx, y, origin.getZ() + dz);
                        boolean isCorner = Math.abs(dx) == 3 && Math.abs(dz) == 3;
                        boolean isWall = Math.abs(dx) == 3 || Math.abs(dz) == 3;

                        if (isFloor || isCeiling) {
                            if (isCeiling && ((dx == 0 && dz == 0) || (isCorner && f == floors - 1))) {
                                // Грибосвет по центру потолка + светящиеся маяки на углах крыши для эффекта
                                // мегаполиса
                                level.setBlock(pos, light, 2);
                            } else {
                                level.setBlock(pos, floorBlock, 2);
                            }
                        } else if (isCorner) {
                            // На высоте dy == 2 в угловые колонны тоже вставляем грибосвет (светится
                            // снаружи!)
                            if (dy == 2) {
                                level.setBlock(pos, light, 2);
                            } else {
                                level.setBlock(pos, pillar, 2);
                            }
                        } else if (isWall) {
                            boolean isDoorZone = (pos.getX() == leftDoorPos.getX() && pos.getZ() == leftDoorPos.getZ())
                                    || (pos.getX() == rightDoorPos.getX() && pos.getZ() == rightDoorPos.getZ());
                            boolean isWindow = (dy == 2) && (Math.abs(dx) == 1 || Math.abs(dz) == 1) && !isDoorZone;
                            level.setBlock(pos, isWindow ? window : wall, 2);
                        } else {
                            level.setBlock(pos, air, 2);
                        }
                    }
                }
            }

            // Внешний балкончик перед дверями на верхних этажах (чтобы не упасть при
            // выходе)
            if (f > 0) {
                level.setBlock(leftDoorPos.relative(doorOutDir, 1).below(), floorBlock, 2);
                level.setBlock(rightDoorPos.relative(doorOutDir, 1).below(), floorBlock, 2);
            }

            // ДВОЙНЫЕ ДВЕРИ на каждом этаже (смотрят внутрь дома: doorOutDir.getOpposite())
            Direction doorFacing = doorOutDir.getOpposite();
            BlockState leftDoor = Blocks.CRIMSON_DOOR.defaultBlockState()
                    .setValue(DoorBlock.FACING, doorFacing)
                    .setValue(DoorBlock.HINGE, DoorHingeSide.LEFT);
            level.setBlock(leftDoorPos, leftDoor.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER), 2);
            level.setBlock(leftDoorPos.above(), leftDoor.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 2);

            BlockState rightDoor = Blocks.CRIMSON_DOOR.defaultBlockState()
                    .setValue(DoorBlock.FACING, doorFacing)
                    .setValue(DoorBlock.HINGE, DoorHingeSide.RIGHT);
            level.setBlock(rightDoorPos, rightDoor.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER), 2);
            level.setBlock(rightDoorPos.above(), rightDoor.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 2);

            // Лестница в углу (-2, -2)
            for (int dy = 0; dy <= floorHeight; dy++) {
                BlockPos ladderPos = new BlockPos(origin.getX() - 2, baseY + dy, origin.getZ() - 2);
                level.setBlock(ladderPos,
                        Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.SOUTH), 2);
            }

            // 2 КРОВАТИ строго внутри комнаты (вдоль восточной стены, не задевая стены ±3)
            placeBed(level, new BlockPos(origin.getX() + 2, baseY + 1, origin.getZ() - 1), Direction.NORTH);
            placeBed(level, new BlockPos(origin.getX() + 2, baseY + 1, origin.getZ() + 1), Direction.SOUTH);

            // СУНДУК С ВАНИЛЬНЫМ ЛУТОМ ЖИТЕЛЕЙ в юго-западном углу (-2, +2)
            BlockPos chestPos = new BlockPos(origin.getX() - 2, baseY + 1, origin.getZ() + 2);
            level.setBlock(chestPos, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.EAST), 2);
            BlockEntity be = level.getBlockEntity(chestPos);
            if (be instanceof ChestBlockEntity chest) {
                var rnd = level.getRandom();
                if (rnd.nextFloat() < 0.6) {
                    chest.setLootTable(BuiltInLootTables.VILLAGE_PLAINS_HOUSE, random.nextLong());
                } else {
                    if(rnd.nextFloat() < 0.5) {
                        chest.setItem(0, new ItemStack(Items.ELYTRA, 1));
                    } else {
                        chest.setItem(0, new ItemStack(Items.END_PORTAL_FRAME, rnd.nextIntBetweenInclusive(1, 3)));
                        chest.setItem(1, new ItemStack(Items.BLAZE_POWDER, rnd.nextIntBetweenInclusive(1, 3)));
                    }
                }
            }

            // Спавн 1–2 жителей на каждом этаже
            int villagerCount = random.nextIntBetweenInclusive(1, 2);
            for (int v = 0; v < villagerCount; v++) {
                Villager villager = EntityTypes.VILLAGER.create(level.getLevel(), EntitySpawnReason.CHUNK_GENERATION);
                if (villager != null) {
                    double vx = origin.getX() + 0.5 + (random.nextDouble() - 0.5) * 2.5;
                    double vz = origin.getZ() + 0.5 + (random.nextDouble() - 0.5) * 2.5;
                    villager.snapTo(vx, baseY + 1.0, vz, random.nextFloat() * 360.0F, 0.0F);
                    villager.setPersistenceRequired();
                    level.addFreshEntity(villager);
                }
            }
        }

        return true;
    }

    private void placeBed(WorldGenLevel level, BlockPos footPos, Direction facing) {
        BlockPos headPos = footPos.relative(facing);
        BlockState base = Blocks.BED.lime().defaultBlockState().setValue(BedBlock.FACING, facing);
        level.setBlock(footPos, base.setValue(BedBlock.PART, BedPart.FOOT), 2);
        level.setBlock(headPos, base.setValue(BedBlock.PART, BedPart.HEAD), 2);
    }
}
