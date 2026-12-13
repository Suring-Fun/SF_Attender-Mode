package com.suring_fun.attender.worldgen;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.RedstoneWallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;

public class UndergroundRailBridgeFeature implements Feature {

    public static final UndergroundRailBridgeFeature INSTANCE = new UndergroundRailBridgeFeature();
    public static final MapCodec<UndergroundRailBridgeFeature> CODEC = MapCodec.unit(INSTANCE);

    @Override
    public MapCodec<? extends Feature> codec() {
        return CODEC;
    }

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator chunkGenerator, RandomSource random, BlockPos origin) {
        // Спавним только в открытом воздухе подземных пещер (ниже Y = 25)
        if (origin.getY() > 25 || !level.getBlockState(origin).isAir() || !level.getBlockState(origin.above()).isAir()) {
            return false;
        }

        boolean alongX = random.nextBoolean();
        Direction axisDir = alongX ? Direction.EAST : Direction.SOUTH;
        Direction sideDir = alongX ? Direction.SOUTH : Direction.EAST;
        RailShape railShape = alongX ? RailShape.EAST_WEST : RailShape.NORTH_SOUTH;

        // 50% — светокамень + обычные рельсы; 50% — чернит + энергорельсы с факелами сбоку
        boolean isPoweredVariant = random.nextBoolean();
        BlockState baseBlock = isPoweredVariant
                ? Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState()
                : Blocks.GLOWSTONE.defaultBlockState();
        BlockState railState = isPoweredVariant
                ? Blocks.POWERED_RAIL.defaultBlockState().setValue(PoweredRailBlock.SHAPE, railShape)
                : Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE, railShape);

        // Безопасный радиус генерации в WorldGenLevel: от -14 до +14 (длина 29 блоков)
        int halfLength = random.nextIntBetweenInclusive(8, 14);

        for (int i = -halfLength; i <= halfLength; i++) {
            BlockPos basePos = origin.relative(axisDir, i);
            BlockPos railPos = basePos.above();

            // Не прорезаем сплошную породу, строим мост в пустоте (разрешаем пересекать другие мосты)
            BlockState currentBase = level.getBlockState(basePos);
            BlockState currentRail = level.getBlockState(railPos);
            boolean canPlaceBase = currentBase.isAir() || currentBase.is(Blocks.GLOWSTONE) || currentBase.is(Blocks.POLISHED_BLACKSTONE_BRICKS);
            boolean canPlaceRail = currentRail.isAir() || currentRail.is(Blocks.RAIL) || currentRail.is(Blocks.POWERED_RAIL);

            if (canPlaceBase && canPlaceRail) {
                level.setBlock(basePos, baseBlock, 2);
                level.setBlock(railPos, railState, 2);

                // Каждые 8 блоков вешаем редстоун-факел СБОКУ на блок основания (питает энергорельсы)
                if (isPoweredVariant && Math.floorMod(i, 8) == 0) {
                    BlockPos torchPos = basePos.relative(sideDir, 1);
                    if (level.getBlockState(torchPos).isAir()) {
                        BlockState wallTorch = Blocks.REDSTONE_WALL_TORCH.defaultBlockState()
                                .setValue(RedstoneWallTorchBlock.FACING, sideDir);
                        level.setBlock(torchPos, wallTorch, 2);
                    }
                }
            }
        }

        return true;
    }
}
