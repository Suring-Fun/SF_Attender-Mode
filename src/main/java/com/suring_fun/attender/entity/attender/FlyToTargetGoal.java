package com.suring_fun.attender.entity.attender;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;

/**
 * A goal that instructs an AttenderMob to fly towards a specified target entity.
 * This goal manages the logic for moving the mob towards the target, handling both
 * close-range direct movement and long-range pathfinding.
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
     * The goal can be used only if a valid, living target entity is present.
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
     * The goal can continue as long as a valid, living target entity is present.
     *
     * @return true if the goal can continue to be used, false otherwise.
     */
    @Override
    public boolean canContinueToUse() {
        LivingEntity target = this.mob.getTarget();
        return target != null && target.isAlive();
    }

    /**
     * Resets the tick counter when the goal starts, initiating the movement sequence.
     */
    @Override
    public void start() {
        this.recalcTicks = 0;
    }

    /**
     * Stops the navigation control of the mob.
     * This is called when the goal is no longer active, halting any current movement.
     */
    @Override
    public void stop() {
        this.mob.getNavigation().stop();
    }

    /**
     * Executes the logic for this goal every game tick.
     * This method handles the logic for flying the mob towards the target, switching
     * between direct movement and pathfinding based on distance.
     */
    @Override
    public void tick() {
        LivingEntity target = this.mob.getTarget();
        if (target == null) {
            return;
        }

        // Continuously orient the mob to face the target for visual consistency and effect triggers.
        this.mob.getLookControl().setLookAt(target, 30.0f, 30.0f);

        double distSqr = this.mob.distanceToSqr(target);

        if (distSqr < 25.0) {
            // Close distance (< 5 blocks): bypass complex pathfinding and move directly towards the target.
            if (!this.mob.getNavigation().isDone()) {
                this.mob.getNavigation().stop();
            }
            // Set the desired position directly to the target's location, offsetting Y slightly above the target's center.
            this.mob.getMoveControl().setWantedPosition(
                    target.getX(),
                    target.getY() + target.getBbHeight() * 0.5,
                    target.getZ(),
                    this.speedModifier
            );
            this.recalcTicks = 0;
        } else {
            // Long distance: manage pathfinding to prevent excessive CPU load by recalculating the path periodically.
            if (--this.recalcTicks <= 0) {
                // Reset the tick counter to a random value between 12 and 15 ticks.
                // This random offset prevents multiple drones from recalculating the exact same path simultaneously.
                this.recalcTicks = 12 + this.mob.getRandom().nextInt(4);
                // Initiate the 3D pathfinding movement towards the target using the mob's navigation system.
                this.mob.getNavigation().moveTo(target, this.speedModifier);
            }
        }
    }
}
