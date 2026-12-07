package com.suring_fun.attender;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;

public final class DoorUtils {
    private DoorUtils() {}

    public static boolean isDoorBlockingEntrance(Level level, BlockPos pos, BlockState state) {
        if (pos == null || !(state.getBlock() instanceof DoorBlock door) || !door.type().canOpenByHand()) {
            return false;
        }

        boolean currentOpen = state.getValue(DoorBlock.OPEN);
        BlockState toggledState = state.setValue(DoorBlock.OPEN, !currentOpen);

        int currentWallNeighbors = countSolidSideNeighbors(level, pos, state);
        int toggledWallNeighbors = countSolidSideNeighbors(level, pos, toggledState);

        if (currentWallNeighbors != toggledWallNeighbors) {
            return currentWallNeighbors > toggledWallNeighbors;
        }
        return !currentOpen;
    }

    public static boolean openIfBlocking(Mob mob, Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (isDoorBlockingEntrance(level, pos, state) && state.getBlock() instanceof DoorBlock door) {
            door.setOpen(mob, level, state, pos, !state.getValue(DoorBlock.OPEN));
            return true;
        }
        return false;
    }

    private static int countSolidSideNeighbors(Level level, BlockPos pos, BlockState doorState) {
        Direction facing = doorState.getValue(DoorBlock.FACING);
        Direction panelEdge = facing;
        if (doorState.getValue(DoorBlock.OPEN)) {
            boolean leftHinge = doorState.getValue(DoorBlock.HINGE) == DoorHingeSide.LEFT;
            panelEdge = leftHinge ? facing.getClockWise() : facing.getCounterClockWise();
        }

        Direction sideA = panelEdge.getClockWise();
        Direction sideB = panelEdge.getCounterClockWise();
        int count = 0;
        if (level.getBlockState(pos.relative(sideA)).isSolid()) count++;
        if (level.getBlockState(pos.relative(sideB)).isSolid()) count++;
        return count;
    }
}
