package com.suring_fun.attender.entity.attender;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;

import java.util.EnumSet;

/**
 * A goal that manages the swelling and subsequent explosion effect initiated by an AttenderMob.
 * This goal controls the timing and conditions for a mob to swell up and explode upon reaching a certain state.
 */
public class SwellAndExplodeGoal extends Goal {
    private final AttenderMob mob;
    private LivingEntity target;
    private int swellTicks = 0;
    private final int maxSwellTicks = 30; // Fuse time for the swell, approximately 1.5 seconds.
    private final float explosionRadius = 3.0f;

    /**
     * Constructs a new SwellAndExplodeGoal.
     *
     * @param mob The AttenderMob that will execute this goal.
     */
    public SwellAndExplodeGoal(AttenderMob mob) {
        this.mob = mob;
        // Initialize flags to none, as this goal doesn't require specific goal flags.
        this.setFlags(EnumSet.noneOf(Goal.Flag.class));
    }

    /**
     * Checks if the goal can be used (i.e., if the conditions for starting or continuing the effect are met).
     *
     * @return true if the goal can be used, false otherwise.
     */
    @Override
    public boolean canUse() {
        LivingEntity currentTarget = this.mob.getTarget();
        // Ignite the swelling if the swell timer is running, OR if a target is within a close proximity (12.25 squared distance), AND the mob is not saddled.
        return (this.swellTicks > 0 || (currentTarget != null && this.mob.distanceToSqr(currentTarget) < 12.25)) && !this.mob.isSaddled();
    }

    /**
     * Checks if the goal can continue to be used (i.e., if the swelling process should continue).
     *
     * @return true if the goal can continue, false otherwise.
     */
    @Override
    public boolean canContinueToUse() {
        // The goal can continue if the swell timer is active, OR if a target is set and that target is still alive, AND the mob is not saddled.
        return this.swellTicks > 0 || (this.target != null && this.target.isAlive()) && !this.mob.isSaddled();
    }

    /**
     * Initializes the goal by setting the initial target based on the mob's current target.
     */
    @Override
    public void start() {
        this.target = this.mob.getTarget();
    }

    /**
     * Stops the goal, resetting the target and the swell timer.
     */
    @Override
    public void stop() {
        this.target = null;
        this.swellTicks = 0;
        this.mob.setSwellTicks(this.swellTicks);
    }

    /**
     * Updates the state of the goal every game tick. This method handles the core logic of the swelling and explosion sequence.
     */
    @Override
    public void tick() {
        this.target = this.mob.getTarget();

        // Check if the target has died, escaped too far, or if no target is set. If so, cool down the fuse.
        if (this.target == null || !this.target.isAlive() || this.mob.distanceToSqr(this.target) > 64.0) {
            // Decrease the swell timer by 1, ensuring it does not go below zero.
            this.swellTicks = Math.max(0, this.swellTicks - 1);
            return;
        }

        // Play a sound if the swell timer has just started (i.e., it was 0 before this tick).
        if (this.swellTicks == 0) {
            this.mob.playSound(SoundEvents.CREEPER_PRIMED, 1.0f, 0.5f);
        }

        // Increment the swell timer.
        this.swellTicks++;

        // Check if the maximum swell time has been reached, triggering the explosion.
        if (this.swellTicks >= this.maxSwellTicks) {
            this.explode();
        }

        // Update the mob's internal swell tick count.
        this.mob.setSwellTicks(this.swellTicks);
    }

    /**
     * Executes the explosion logic if the mob is not running on the client side.
     */
    private void explode() {
        // Only execute the explosion on the server side to ensure world state changes are handled correctly.
        if (!this.mob.level().isClientSide()) {
            this.mob.discard(); // Remove the mob entity.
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
