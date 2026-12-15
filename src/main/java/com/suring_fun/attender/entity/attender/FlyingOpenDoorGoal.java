package com.suring_fun.attender.entity.attender;

import java.util.EnumSet;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.Goal;

public class FlyingOpenDoorGoal extends Goal {
    private final AttenderMob mob;
    private int scanDelay = 0;

    public FlyingOpenDoorGoal(AttenderMob mob) {
        this.mob = mob;
        // Intentionally NO flags set so this runs concurrently while chasing!
        this.setFlags(EnumSet.noneOf(Goal.Flag.class));
    }

    @Override
    public boolean canUse() {
        if (this.mob.isSaddled() || this.mob.isDyingBrick()) {
            return false;
        }
        if (--this.scanDelay > 0) {
            return false;
        }
        this.scanDelay = 4; // Check every 4 ticks (0.2s) while chasing
        return true;
    }

    @Override
    public void start() {
        BlockPos origin = this.mob.blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-1, -1, -1), origin.offset(1, 1, 1))) {
            DoorUtils.openIfBlocking(this.mob, this.mob.level(), pos);
        }
    }

    @Override
    public boolean canContinueToUse() {
        return false; // One-shot trigger per scan
    }
}
