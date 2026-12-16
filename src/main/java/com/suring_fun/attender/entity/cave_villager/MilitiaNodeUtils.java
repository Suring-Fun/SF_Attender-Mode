package com.suring_fun.attender.entity.cave_villager;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

/**
 * Utility class for managing relationships and structure within the MilitiaNode system,
 * specifically dealing with MilitiaNodes, Leaders, and Followers.
 */
public final class MilitiaNodeUtils {

    /**
     * Private constructor to prevent instantiation of this utility class.
     */
    private MilitiaNodeUtils() {
    }

    /**
     * Retrieves the leader of a given LivingEntity if it is part of a MilitiaNode structure.
     *
     * @param entity The LivingEntity to check.
     * @return The leader if the entity is a MilitiaNode, otherwise null.
     */
    @Nullable
    public static LivingEntity getLeader(LivingEntity entity) {
        // Check if the entity is an instance of MilitiaNode and return its leader.
        return entity instanceof MilitiaNode node ? node.attender$getMilitiaLeader() : null;
    }

    /**
     * Retrieves the follower of a given LivingEntity if it is part of a MilitiaNode structure.
     *
     * @param entity The LivingEntity to check.
     * @return The follower if the entity is a MilitiaNode, otherwise null.
     */
    @Nullable
    public static CaveVillager getFollower(LivingEntity entity) {
        // Check if the entity is an instance of MilitiaNode and return its follower.
        return entity instanceof MilitiaNode node ? node.attender$getMilitiaFollower() : null;
    }

    /**
     * Checks if the follower associated with a given leader is valid and cleans up the link if the follower is dead or removed.
     *
     * @param leader The entity considered as the leader.
     * @return The valid CaveVillager follower, or null if the follower is invalid or the leader is not a MilitiaNode.
     */
    @Nullable
    public static CaveVillager getValidFollower(LivingEntity leader) {
        CaveVillager follower = getFollower(leader);
        if (follower == null) {
            return null;
        }
        // Check if the follower is alive, not removed, is cursed, and if its leader matches the provided leader.
        if (!follower.isAlive() || follower.isRemoved() || !follower.isCursed() || getLeader(follower) != leader) {
            // If the follower is invalid, attempt to clean up the link on the leader node.
            if (leader instanceof MilitiaNode node) {
                node.attender$setMilitiaFollower(null);
            }
            return null;
        }
        return follower;
    }

    /**
     * Carefully removes a villager from the list and closes the resulting gap between its leader and follower.
     * This method handles the necessary pointer adjustments in the chain.
     *
     * @param villager The CaveVillager to unlink from the chain.
     */
    public static void unlink(CaveVillager villager) {
        // Ensure the villager is part of a MilitiaNode structure.
        if (!(villager instanceof MilitiaNode node)) {
            return;
        }

        // Retrieve the entities linked to the villager.
        LivingEntity prev = node.attender$getMilitiaLeader();
        CaveVillager next = node.attender$getMilitiaFollower();

        // Check if the villager is the follower of the previous entity.
        if (prev instanceof MilitiaNode prevNode && prevNode.attender$getMilitiaFollower() == villager) {
            // If so, update the previous node's follower to the next entity in the chain.
            prevNode.attender$setMilitiaFollower(next);
        }
        // Check if the villager is the leader of the next entity.
        if (next instanceof MilitiaNode nextNode && nextNode.attender$getMilitiaLeader() == villager) {
            // If so, update the next node's leader to the previous entity in the chain.
            nextNode.attender$setMilitiaLeader(prev);
        }

        // Clear the links for the villager itself.
        node.attender$setMilitiaLeader(null);
        node.attender$setMilitiaFollower(null);
    }

    /**
     * Inserts a novice villager immediately after a target entity (player or other combatant) within the chain.
     * This method manages the necessary linking between the target and the novice, and adjusts the subsequent link if necessary.
     *
     * @param target The entity immediately preceding the novice in the chain (e.g., a Player or another combatant).
     * @param novice The CaveVillager to be inserted after the target.
     */
    public static void insertAfter(LivingEntity target, CaveVillager novice) {
        // Check if both entities are MilitiaNodes.
        if (target == novice || !(target instanceof MilitiaNode targetNode) || !(novice instanceof MilitiaNode noviceNode)) {
            return;
        }

        // 1. Remove the novice from its current position if it is already in a chain.
        unlink(novice);

        // 2. Get the valid follower that should follow the target.
        CaveVillager nextAfterTarget = getValidFollower(target);

        // 3. Link target -> novice.
        targetNode.attender$setMilitiaFollower(novice);
        noviceNode.attender$setMilitiaLeader(target);

        // 4. If there was a follower after the target, place it behind the novice.
        if (nextAfterTarget != null && nextAfterTarget != novice && nextAfterTarget instanceof MilitiaNode nextNode) {
            noviceNode.attender$setMilitiaFollower(nextAfterTarget);
            nextNode.attender$setMilitiaLeader(novice);
        }
    }

    /**
     * Ascends up the chain from any node towards the root player, with protection against cycles.
     *
     * @param start The starting entity in the chain.
     * @param maxSteps The maximum number of steps allowed to prevent infinite loops.
     * @return The root Player if found, otherwise null.
     */
    @Nullable
    public static Player resolveRootPlayer(LivingEntity start, int maxSteps) {
        LivingEntity curr = start;
        int steps = 0;

        // Loop as long as we have an entity and haven't exceeded the maximum steps.
        while (curr != null && maxSteps > steps) {
            if (curr instanceof Player player) {
                // Check if the player is alive, not a spectator, and has a weapon to be considered the root.
                return (player.isAlive() && !player.isSpectator() && CaveVillager.hasWeaponInAnyHand(player))
                        ? player
                        : null;
            }
            if (curr instanceof CaveVillager cv) {
                // Check if the villager is alive, not removed, and is cursed.
                if (!cv.isAlive() || cv.isRemoved() || !cv.isCursed()) {
                    return null; // Invalid villager found in the chain.
                }
                // Move to the leader of the current villager.
                curr = getLeader(cv);
            } else {
                // If the current entity is neither a Player nor a CaveVillager, the chain is broken.
                return null;
            }
            steps++;
        }
        return null; // Reached max steps without finding a root.
    }

    /**
     * Calculates the current rank of a villager within the chain.
     * Rank 0 means immediately after the player, 1 means the second, and so on. 999 indicates the villager is not in the proper sequence.
     *
     * @param villager The CaveVillager whose rank is to be computed.
     * @param maxSteps The maximum number of steps allowed to prevent infinite loops.
     * @return The calculated rank (0 to N-1), or 999 if the path is invalid or too long.
     */
    public static int computeRank(CaveVillager villager, int maxSteps) {
        LivingEntity curr = getLeader(villager);
        int rank = 0;

        // Loop while we have an entity and haven't exceeded the maximum steps.
        while (curr != null && maxSteps > rank) {
            if (curr instanceof Player player) {
                // If the current entity is a Player, check if it's a valid root.
                return (player.isAlive() && !player.isSpectator() && CaveVillager.hasWeaponInAnyHand(player))
                        ? rank // Return the current rank achieved.
                        : 999; // Player is invalid for this sequence.
            }
            if (curr instanceof CaveVillager cv) {
                // Check validity of the current villager.
                if (!cv.isAlive() || cv.isRemoved() || !cv.isCursed()) {
                    return 999; // Invalid villager encountered.
                }
                // Move to the leader to continue tracing the chain.
                curr = getLeader(cv);
                rank++; // Increment rank as we move to the next level.
            } else {
                // If the current entity is neither a Player nor a CaveVillager, the sequence is broken.
                return 999;
            }
        }
        return 999; // Reached max steps without a valid result.
    }
}
