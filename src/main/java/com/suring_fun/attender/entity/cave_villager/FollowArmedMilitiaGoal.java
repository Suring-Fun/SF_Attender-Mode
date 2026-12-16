package com.suring_fun.attender.entity.cave_villager;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;

import java.util.EnumSet;

/**
 * A Goal that dictates the behavior of a CaveVillager to follow an armed militia chain.
 * This goal manages the villager's movement and positioning relative to a leader
 * within a structured chain of entities.
 */
public class FollowArmedMilitiaGoal extends Goal {
    private final CaveVillager villager;
    private final double speedModifier;
    private final double linkRange;
    private final double stopDistance;
    private final int maxChainLength;

    private int scanCooldown = 0;
    private int repathCooldown = 0;

    /**
     * Constructs a new FollowArmedMilitiaGoal.
     *
     * @param villager The CaveVillager this goal applies to.
     * @param speedModifier The speed multiplier for movement.
     * @param linkRange The maximum distance allowed for linking to the next entity in the chain.
     * @param stopDistance The distance at which the villager should stop moving.
     * @param maxChainLength The maximum allowed length for the militia chain.
     */
    public FollowArmedMilitiaGoal(CaveVillager villager, double speedModifier, double linkRange, double stopDistance, int maxChainLength) {
        this.villager = villager;
        this.speedModifier = speedModifier;
        this.linkRange = linkRange;
        this.stopDistance = stopDistance;
        this.maxChainLength = maxChainLength;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    /**
     * Checks if this goal can be used at the current moment.
     * This method handles checks related to the villager's curse status, target presence,
     * and cooldowns for scanning the leader.
     *
     * @return true if the goal can be used, false otherwise.
     */
    @Override
    public boolean canUse() {
        if (!this.villager.isCursed()) {
            MilitiaNodeUtils.unlink(this.villager);
            return false;
        }

        LivingEntity currentLeader = MilitiaNodeUtils.getLeader(this.villager);

        // If in combat, pause the column movement, but keep the position in the list if the leader is nearby.
        if (this.villager.getTarget() != null) {
            if (!isLeaderValidForCombat(currentLeader)) {
                MilitiaNodeUtils.unlink(this.villager);
            }
            return false;
        }

        if (--this.scanCooldown > 0 && isLeaderValid(currentLeader)) {
            return true;
        }
        this.scanCooldown = 5;

        if (isLeaderValid(currentLeader)) {
            return true;
        }

        return findAndInsertIntoChain();
    }

    /**
     * Checks if this goal can continue to be used.
     * This method manages the state transitions, such as checking if the scan cooldown has expired
     * and determining if the villager should continue following the leader.
     *
     * @return true if the goal can continue to be used, false otherwise.
     */
    @Override
    public boolean canContinueToUse() {
        if (!this.villager.isCursed() || this.villager.getTarget() != null) {
            if (this.villager.getTarget() == null) {
                MilitiaNodeUtils.unlink(this.villager);
            }
            return false;
        }

        LivingEntity currentLeader = MilitiaNodeUtils.getLeader(this.villager);
        if (--this.scanCooldown <= 0) {
            this.scanCooldown = 5;
            if (!isLeaderValid(currentLeader)) {
                return findAndInsertIntoChain();
            }
        }
        return isLeaderValid(currentLeader);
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
        // If the stop occurred NOT because of combat start — unlink from the list and break the formation.
        if (this.villager.getTarget() == null) {
            MilitiaNodeUtils.unlink(this.villager);
        }
        this.villager.getNavigation().stop();
    }

    /**
     * Updates the goal state every game tick. This handles movement logic, pathfinding,
     * and stopping conditions based on distance to the leader.
     */
    @Override
    public void tick() {
        LivingEntity leader = MilitiaNodeUtils.getLeader(this.villager);
        if (leader == null) {
            return;
        }

        // Make the villager look at the leader.
        this.villager.getLookControl().setLookAt(leader, 15.0f, (float) this.villager.getMaxHeadXRot());

        double distSqr = this.villager.distanceToSqr(leader);
        double stopDistSqr = this.stopDistance * this.stopDistance;
        boolean mustFinishMovement = !this.villager.onGround() || this.villager.onClimbable();

        if (distSqr > stopDistSqr || mustFinishMovement) {
            // If distance is too far or movement must finish, initiate repathing.
            if (--this.repathCooldown <= 0 || this.villager.getNavigation().isDone()) {
                this.repathCooldown = 4;
                this.villager.getNavigation().moveTo(leader, this.speedModifier);
            }
        } else {
            // If within range and movement is allowed, stop movement.
            this.repathCooldown = 0;
            this.villager.getNavigation().stop();
        }
    }

    /**
     * Attempts to find the root player and insert the villager into the correct position
     * within the militia chain structure.
     *
     * @return true if the villager was successfully inserted into the chain, false otherwise.
     */
    private boolean findAndInsertIntoChain() {
        var searchBox = this.villager.getBoundingBox().inflate(this.linkRange);

        // 1. Find the nearest player leader (either directly or through any member of their column).
        Player rootPlayer = null;
        double bestSeedDistSqr = Double.MAX_VALUE;

        var players = this.villager.level().getEntitiesOfClass(
                Player.class,
                searchBox,
                p -> p.isAlive() && !p.isSpectator() && CaveVillager.hasWeaponInAnyHand(p)
        );
        for (Player p : players) {
            double d = this.villager.distanceToSqr(p);
            if (bestSeedDistSqr > d) {
                bestSeedDistSqr = d;
                rootPlayer = p;
            }
        }

        var neighbors = this.villager.level().getEntitiesOfClass(
                CaveVillager.class,
                searchBox,
                other -> other != this.villager
                        && other.isAlive()
                        && other.isCursed()
                        && MilitiaNodeUtils.getLeader(other) != null
        );
        for (CaveVillager neighbor : neighbors) {
            double d = this.villager.distanceToSqr(neighbor);
            if (bestSeedDistSqr > d) {
                Player candidateRoot = MilitiaNodeUtils.resolveRootPlayer(neighbor, this.maxChainLength + 5);
                if (candidateRoot != null) {
                    bestSeedDistSqr = d;
                    rootPlayer = candidateRoot;
                }
            }
        }

        if (rootPlayer == null) {
            MilitiaNodeUtils.unlink(this.villager);
            return false;
        }

        // 2. Traverse the doubly linked list from the player and select the physically closest node for insertion.
        LivingEntity bestNode = rootPlayer;
        double minNodeDistSqr = this.villager.distanceToSqr(rootPlayer);

        LivingEntity cursor = MilitiaNodeUtils.getValidFollower(rootPlayer);
        int chainCount = 0;

        while (cursor instanceof CaveVillager member && (this.maxChainLength + 5) > chainCount) {
            if (member != this.villager) {
                double d = this.villager.distanceToSqr(member);
                if (minNodeDistSqr > d) {
                    minNodeDistSqr = d;
                    bestNode = member;
                }
            }
            cursor = MilitiaNodeUtils.getValidFollower(member);
            chainCount++;
        }

        if (chainCount >= this.maxChainLength) {
            MilitiaNodeUtils.unlink(this.villager);
            return false;
        }

        MilitiaNodeUtils.insertAfter(bestNode, this.villager);
        return true;
    }

    /**
     * Checks if a given entity is a valid leader for the villager to follow, considering
     * distance, status, and chain linkage rules.
     *
     * @param leader The entity being checked as a potential leader.
     * @return true if the leader is valid, false otherwise.
     */
    private boolean isLeaderValid(LivingEntity leader) {
        if (leader == null || !leader.isAlive() || leader.isRemoved()) {
            return false;
        }
        double maxDist = this.linkRange + 4.0;
        if (this.villager.distanceToSqr(leader) > maxDist * maxDist) {
            return false;
        }
        // Check mutual linkage in the doubly linked list
        if (MilitiaNodeUtils.getValidFollower(leader) != this.villager) {
            return false;
        }
        if (leader instanceof Player player) {
            return CaveVillager.hasWeaponInAnyHand(player);
        }
        if (leader instanceof CaveVillager other) {
            return other.isCursed() && MilitiaNodeUtils.resolveRootPlayer(other, this.maxChainLength) != null;
        }
        return false;
    }

    /**
     * Checks if a given entity is a valid leader for combat purposes.
     * This check is stricter than the general linkage check, focusing on combat readiness.
     *
     * @param leader The entity being checked as a potential combat leader.
     * @return true if the leader is valid for combat, false otherwise.
     */
    private boolean isLeaderValidForCombat(LivingEntity leader) {
        if (leader == null || !leader.isAlive() || leader.isRemoved()) {
            return false;
        }
        if (this.villager.distanceToSqr(leader) > 196.0) {
            return false;
        }
        if (leader instanceof Player player) {
            return CaveVillager.hasWeaponInAnyHand(player);
        }
        if (leader instanceof CaveVillager other) {
            return other.isCursed() && MilitiaNodeUtils.getLeader(other) != null;
        }
        return false;
    }
}
