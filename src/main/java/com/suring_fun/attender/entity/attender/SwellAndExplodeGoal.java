package com.suring_fun.attender.entity.attender;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;

import java.util.EnumSet;

public class SwellAndExplodeGoal extends Goal {
    private final AttenderMob mob;
    private LivingEntity target;
    private int swellTicks = 0;
    private final int maxSwellTicks = 30; // 1.5 seconds fuse
    private final float explosionRadius = 3.0f;

    public SwellAndExplodeGoal(AttenderMob mob) {
        this.mob = mob;
        this.setFlags(EnumSet.noneOf(Goal.Flag.class));
    }

    @Override
    public boolean canUse() {
        LivingEntity currentTarget = this.mob.getTarget();
        // Ignite when within 3.5 blocks (3.5^2 = 12.25)
        return (this.swellTicks > 0 || (currentTarget != null && this.mob.distanceToSqr(currentTarget) < 12.25)) && !this.mob.isSaddled();
    }

    @Override
    public boolean canContinueToUse() {
        return this.swellTicks > 0 || (this.target != null && this.target.isAlive())  && !this.mob.isSaddled();
    }

    @Override
    public void start() {
        this.target = this.mob.getTarget();
    }

    @Override
    public void stop() {
        this.target = null;
        this.swellTicks = 0;
    }

    @Override
    public void tick() {
        this.target = this.mob.getTarget();

        // Cool down fuse if target dies or escapes beyond 8 blocks (64.0)
        if (this.target == null || !this.target.isAlive() || this.mob.distanceToSqr(this.target) > 64.0) {
            this.swellTicks = Math.max(0, this.swellTicks - 1);
            return;
        }

        if (this.swellTicks == 0) {
            this.mob.playSound(SoundEvents.CREEPER_PRIMED, 1.0f, 0.5f);
        }

        this.swellTicks++;

        if (this.swellTicks >= this.maxSwellTicks) {
            this.explode();
        }

        this.mob.setSwellTicks(this.swellTicks);
    }

    private void explode() {
        if (!this.mob.level().isClientSide()) {
            this.mob.discard();
            this.mob.level().explode(
                    this.mob,
                    this.mob.getX(),
                    this.mob.getY(),
                    this.mob.getZ(),
                    this.explosionRadius,
                    Level.ExplosionInteraction.MOB);
        }
    }
}
