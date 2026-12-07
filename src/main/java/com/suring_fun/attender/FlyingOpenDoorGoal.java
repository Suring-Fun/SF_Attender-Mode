package com.suring_fun.attender;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;

public class FlyingOpenDoorGoal extends Goal {
    private final AttenderMob mob;
    private final boolean closeDoor;
    private BlockPos doorPos;
    private int forgetTime;

    public FlyingOpenDoorGoal(AttenderMob mob, boolean closeDoor) {
        this.mob = mob;
        this.closeDoor = closeDoor;
    }

    @Override
    public boolean canUse() {
        if (!this.mob.horizontalCollision && this.mob.getNavigation().isDone()) {
            return false;
        }
        Path path = this.mob.getNavigation().getPath();
        if (path != null && !path.isDone()) {
            for (int i = 0; i < Math.min(path.getNextNodeIndex() + 2, path.getNodeCount()); i++) {
                Node node = path.getNode(i);
                BlockPos pos = new BlockPos(node.x, node.y, node.z);
                if (this.mob.distanceToSqr(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5) <= 2.25) {
                    if (DoorBlock.isWoodenDoor(this.mob.level(), pos)) {
                        this.doorPos = pos;
                        return true;
                    }
                    if (DoorBlock.isWoodenDoor(this.mob.level(), pos.above())) {
                        this.doorPos = pos.above();
                        return true;
                    }
                }
            }
        }
        return false;
    }

    @Override
    public boolean canContinueToUse() {
        return this.closeDoor && this.forgetTime > 0 && this.doorPos != null;
    }

    @Override
    public void start() {
        this.forgetTime = 20;
        this.setDoorOpen(true);
    }

    @Override
    public void stop() {
        if (this.closeDoor) {
            this.setDoorOpen(false);
        }
        this.doorPos = null;
    }

    @Override
    public void tick() {
        this.forgetTime--;
    }

    private void setDoorOpen(boolean open) {
        if (this.doorPos == null) return;
        BlockState state = this.mob.level().getBlockState(this.doorPos);
        if (state.getBlock() instanceof DoorBlock door && DoorBlock.isWoodenDoor(state)) {
            door.setOpen(this.mob, this.mob.level(), state, this.doorPos, open);
        }
    }
}
