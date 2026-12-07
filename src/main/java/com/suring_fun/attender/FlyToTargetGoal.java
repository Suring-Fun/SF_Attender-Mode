package com.suring_fun.attender;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

public class FlyToTargetGoal extends Goal {
    private final AttenderMob mob;
    private final double speedModifier;
    private int recalcTicks = 0;

    public FlyToTargetGoal(AttenderMob mob, double speedModifier) {
        this.mob = mob;
        this.speedModifier = speedModifier;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        LivingEntity target = this.mob.getTarget();
        return target != null && target.isAlive();
    }

    @Override
    public boolean canContinueToUse() {
        LivingEntity target = this.mob.getTarget();
        return target != null && target.isAlive();
    }

    @Override
    public void start() {
        this.recalcTicks = 0;
    }

    @Override
    public void stop() {
        this.mob.getNavigation().stop();
    }

    @Override
    public void tick() {
        LivingEntity target = this.mob.getTarget();
        if (target == null)
            return;

        // Keep looking at the player
        this.mob.getLookControl().setLookAt(target, 30.0f, 30.0f);

        // Update 3D flight path every 5 ticks (0.25 sec)
        if (--this.recalcTicks <= 0) {
            this.recalcTicks = 5;
            this.mob.getNavigation().moveTo(target, this.speedModifier);
        }
    }
}
