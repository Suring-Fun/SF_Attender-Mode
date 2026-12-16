package com.suring_fun.attender.entity.attender;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

/**
 * A Goal that makes an AttenderMob fly towards a target entity.
 * This goal manages the logic for moving the mob towards a specified target.
 */
public class FlyToTargetGoal extends Goal {
    private final AttenderMob mob;
    private final double speedModifier;
    private int recalcTicks = 0;

    /**
     * Constructs a new FlyToTargetGoal.
     *
     * @param mob The AttenderMob instance this goal is associated with.
     * @param speedModifier The speed modifier to use for movement calculations.
     */
    public FlyToTargetGoal(AttenderMob mob, double speedModifier) {
        this.mob = mob;
        this.speedModifier = speedModifier;
        // Set the flags required for this goal: MOVE (for movement) and LOOK (for looking at the target).
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    /**
     * Checks if the goal can be used.
     * The goal can be used only if a target entity exists and is alive.
     *
     * @return true if the goal can be used, false otherwise.
     */
    @Override
    public boolean canUse() {
        LivingEntity target = this.mob.getTarget();
        return target != null && target.isAlive();
    }

    /**
     * Checks if the goal can continue to be used.
     * The goal can continue if a target entity exists and is alive.
     *
     * @return true if the goal can continue to be used, false otherwise.
     */
    @Override
    public boolean canContinueToUse() {
        LivingEntity target = this.mob.getTarget();
        return target != null && target.isAlive();
    }

    /**
     * Resets the tick counter when the goal starts.
     */
    @Override
    public void start() {
        this.recalcTicks = 0;
    }

    /**
     * Stops the navigation control of the mob.
     * This is typically used to halt movement when the goal is no longer active.
     */
    @Override
    public void stop() {
        this.mob.getNavigation().stop();
    }

    /**
     * Executes the logic for this goal every game tick.
     * This method handles the logic for flying the mob towards the target.
     */
    @Override
    public void tick() {
        LivingEntity target = this.mob.getTarget();
        if (target == null) {
            return;
        }

        // Turn the mob to look at the target every tick for smooth animation and explosion effects.
        this.mob.getLookControl().setLookAt(target, 30.0f, 30.0f);

        double distSqr = this.mob.distanceToSqr(target);

        if (distSqr < 25.0) {
            // Close distance (< 5 blocks): fly directly without 3D A* pathfinding.
            if (!this.mob.getNavigation().isDone()) {
                this.mob.getNavigation().stop();
            }
            // Set the desired position directly to the target's location, adjusting Y slightly for better positioning.
            this.mob.getMoveControl().setWantedPosition(
                    target.getX(),
                    target.getY() + target.getBbHeight() * 0.5,
                    target.getZ(),
                    this.speedModifier
            );
            this.recalcTicks = 0;
        } else {
            // Long distance: recalculate the 3D path every 12 ticks (+ a random offset of 0-3 ticks,
            // to prevent a swarm of drones from calculating the same path in the same tick).
            if (--this.recalcTicks <= 0) {
                // Reset the tick counter to a random value between 12 and 15.
                this.recalcTicks = 12 + this.mob.getRandom().nextInt(4);
                // Initiate the 3D pathfinding movement towards the target.
                this.mob.getNavigation().moveTo(target, this.speedModifier);
            }
        }
    }
}
