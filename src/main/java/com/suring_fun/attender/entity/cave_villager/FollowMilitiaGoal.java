package com.suring_fun.attender.entity.cave_villager;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;

import java.util.EnumSet;

/**
 * A Goal that dictates the behavior of a CaveVillager to follow an armed
 * militia chain.
 * This goal manages the villager's movement and positioning relative to a
 * leader within a structured chain of entities.
 * 
 * This class heavily relies on {@code GlobalFollowMilitiaCalculator}, so no manual
 * leader search is performed here.
 */
public class FollowMilitiaGoal extends Goal {
    private final CaveVillager villager;
    private final double speedModifier;
    // private final double linkRange;
    private final double stopDistance;
    private int repathCooldown;

    /**
     * Constructs a new FollowArmedMilitiaGoal.
     *
     * @param villager The CaveVillager this goal applies to.
     * @param speedModifier The speed multiplier for movement.
     * @param linkRange The maximum distance allowed for linking to the next
     *                  entity in the chain.
     * @param stopDistance The distance at which the villager should stop moving.
     */
    public FollowMilitiaGoal(CaveVillager villager, double speedModifier, double linkRange, double stopDistance) {
        this.villager = villager;
        this.speedModifier = speedModifier;
        // this.linkRange = linkRange;
        this.stopDistance = stopDistance;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    /**
     * Checks if this goal can be used at the current moment.
     * This method handles checks related to the villager's curse status, target
     * presence, and cooldown for scanning the leader.
     *
     * @return true if the goal can be used, false otherwise.
     */
    @Override
    public boolean canUse() {
        // Check if a safe leader exists for this militia node.
        return MilitiaNodeUtils.getLeaderSafe((MilitiaNode)this.villager) != null;
    }

    /**
     * Checks if this goal can continue to be used.
     * This method manages the state transitions, such as checking if the scan
     * cooldown has expired and determining if the villager should continue following the leader.
     *
     * @return true if the goal can continue to be used, false otherwise.
     */
    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    /**
     * Initializes the goal state by resetting the repath cooldown.
     */
    @Override
    public void start() {
        this.repathCooldown = 0;
    }

    /**
     * Stops the goal, handling the removal from the chain and stopping navigation.
     */
    @Override
    public void stop() {
        this.villager.getNavigation().stop();
    }

    /**
     * Updates the goal state every game tick. This handles movement logic,
     * pathfinding, and stopping conditions based on distance to the leader.
     */
    @Override
    public void tick() {
        // Retrieve the leader entity safely.
        LivingEntity leader = (LivingEntity) MilitiaNodeUtils.getLeaderSafe((MilitiaNode) this.villager);
        if (leader == null) {
            return;
        }

        // Make the villager look at the leader.
        this.villager.getLookControl().setLookAt(leader, 15.0f, (float) this.villager.getMaxHeadXRot());

        // Calculate squared distance to avoid expensive square root operations.
        double distSqr = this.villager.distanceToSqr(leader);
        double stopDistSqr = this.stopDistance * this.stopDistance;
        // Determine if movement must finish (e.g., falling or climbing).
        boolean mustFinishMovement = !this.villager.onGround() || this.villager.onClimbable();

        if (distSqr > stopDistSqr || mustFinishMovement) {
            // If distance is too far or movement must finish, initiate repathing.
            // Repathing is triggered if the cooldown is finished or navigation is already complete.
            if (--this.repathCooldown <= 0 || this.villager.getNavigation().isDone()) {
                this.repathCooldown = 4; // Set a brief cooldown before next move attempt.
                this.villager.getNavigation().moveTo(leader, this.speedModifier);
            }
        } else {
            // If within range and movement is allowed, stop movement to maintain position.
            this.repathCooldown = 0;
            this.villager.getNavigation().stop();
        }
    }
}
