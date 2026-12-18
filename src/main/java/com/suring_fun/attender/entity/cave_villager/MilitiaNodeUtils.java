package com.suring_fun.attender.entity.cave_villager;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.function.Function;

import org.jetbrains.annotations.Nullable;

/**
 * Utility class for managing relationships and structure within the MilitiaNode
 * system, specifically dealing with MilitiaNodes, Leaders, and Followers.
 * This class provides methods to traverse, link, and manipulate the chain
 * structure of the militia.
 */
public final class MilitiaNodeUtils {
    /**
     * Traverses a chain starting from a given node to find the ultimate leader,
     * respecting a maximum depth to prevent infinite loops.
     *
     * @param node The starting MilitiaNode.
     * @param maxDepth The maximum number of steps to traverse.
     * @param nodeSelector A function that determines the next node in the chain (e.g., getting the leader).
     * @return The ultimate leader node found, or null if the node is null or a cycle is detected within maxDepth.
     */
    public static MilitiaNode getLastNodeItem(MilitiaNode node, int maxDepth,
            Function<MilitiaNode, MilitiaNode> nodeSelector) {
        if (node == null) {
            // We're searching in nowhere.
            return null;
        }

        var visited = Collections.newSetFromMap(new IdentityHashMap<>());

        MilitiaNode current = node;

        for (int iter = 0; iter < maxDepth; iter++) {
            if (visited.contains(current)) {
                // No leader. It's looped.
                return null;
            }
            visited.add(current);

            var leader = nodeSelector.apply(current);
            if (leader == null) {
                // we've found leader!
                return current;
            }

            // Go forward.
            current = leader;
        }

        // Leader not found within maxDepth.
        return null;
    }

    /**
     * Checks if a target node is present within the follower chain originating from a head node,
     * respecting a maximum depth.
     *
     * @param head The starting node of the chain to search within.
     * @param target The node to find.
     * @param maxDepth The maximum number of steps to check.
     * @return true if the target is found in the chain, false otherwise.
     */
    public static boolean isNodeInFollowers(MilitiaNode head, MilitiaNode target, int maxDepth) {
        if (head == null || target == null) {
            return false;
        }

        var visited = Collections.newSetFromMap(new IdentityHashMap<>());
        MilitiaNode current = head;

        for (int iter = 0; iter < maxDepth; iter++) {
            if (current == target) {
                return true; // Node found in this chain
            }
            if (current == null || visited.contains(current)) {
                return false; // Reached the end or encountered an existing cycle
            }
            visited.add(current);
            current = getFollowerSafe(current);
        }

        return false;
    }

    /**
     * Retrieves the last node (the ultimate leader) in the chain starting from the given node,
     * using the follower relationship as the traversal mechanism.
     *
     * @param node The starting node.
     * @param depth The maximum depth to search.
     * @return The ultimate leader node, or null if not found.
     */
    public static MilitiaNode getLastFollower(MilitiaNode node, int depth) {
        return getLastNodeItem(node, depth, (x) -> {
            return getFollowerSafe(x);
        });
    }

    /**
     * Retrieves the ultimate leader of the chain starting from the given node,
     * using the leader relationship as the traversal mechanism.
     *
     * @param node The starting node.
     * @param depth The maximum depth to search.
     * @return The ultimate leader node, or null if not found.
     */
    public static MilitiaNode getLastLeader(MilitiaNode node, int depth) {
        return getLastNodeItem(node, depth, (x) -> {
            return getLeaderSafe(x);
        });
    }

    /**
     * Sets the follower relationship from node 'a' to node 'b' safely.
     * This is a low-level method interacting directly with the Attender mode implementation.
     *
     * @param a The node whose follower relationship is being set.
     * @param b The node that 'a' follows.
     */
    private static void setFollowerSafe(MilitiaNode a, MilitiaNode b) {
        if (a == null) {
            return;
        }

        a.sf_attender_mode$setMilitiaFollower(b);
    }

    /**
     * Sets the leader relationship from node 'a' to node 'b' safely.
     * This is a low-level method interacting directly with the Attender mode implementation.
     *
     * @param a The node whose leader relationship is being set.
     * @param b The node that 'a' leads.
     */
    private static void setLeaderSafe(MilitiaNode a, MilitiaNode b) {
        if (a == null) {
            return;
        }

        a.sf_attender_mode$setMilitiaLeader(b);
    }

    /**
     * Retrieves the follower of a given MilitiaNode safely.
     *
     * @param a The MilitiaNode to check.
     * @return The follower node, or null if none is set.
     */
    public static MilitiaNode getFollowerSafe(MilitiaNode a) {
        if (a == null) {
            return null;
        }

        return a.sf_attender_mode$getMilitiaFollower();
    }

    /**
     * Retrieves the leader of a given MilitiaNode safely.
     *
     * @param b The MilitiaNode to check.
     * @return The leader node, or null if none is set.
     */
    public static MilitiaNode getLeaderSafe(MilitiaNode b) {
        if (b == null) {
            return null;
        }

        return b.sf_attender_mode$getMilitiaLeader();
    }

    /**
     * Establishes a direct link where 'follower' follows 'leader'.
     * This involves updating both nodes' leader/follower pointers and ensuring
     * they are correctly positioned in their respective chains.
     *
     * @param follower The node that will become the follower.
     * @param leader The node that will be the leader.
     */
    public static void link(MilitiaNode follower, MilitiaNode leader) {
        if (follower == leader) {
            eject(follower);
            return;
        }

        makeFirstInChain(follower);
        makeLastInChain(leader);

        setLeaderSafe(follower, leader);
        setFollowerSafe(leader, follower);
    }

    /**
     * Inserts a new leader node ('leader_a') into the chain immediately following another leader node ('leader_b').
     * This operation handles existing chain structures to maintain integrity.
     *
     * @param leader_a The node to be inserted as a new leader.
     * @param leader_b The node that will immediately precede leader_a.
     * @param depth The maximum depth context for safety checks.
     */
    public static void insertChain(MilitiaNode leader_a, MilitiaNode leader_b, int depth) {
        if (leader_a == null || leader_b == null) {
            return;
        }

        // 1. Protection against self-insertion or creating a cycle.
        if (leader_a == leader_b || isNodeInFollowers(leader_a, leader_b, depth)) {
            return;
        }

        // 2. If leader_a is already directly behind leader_b, no action is needed.
        if (getLeaderSafe(leader_a) == leader_b) {
            return;
        }

        // 3. Carefully remove leader_a from its current position (if it exists in a chain)
        // by linking its old leader to its old follower.
        MilitiaNode oldLeader = getLeaderSafe(leader_a);
        MilitiaNode oldFollower = getFollowerSafe(leader_a);
        if (oldLeader != null || oldFollower != null) {
            setFollowerSafe(oldLeader, oldFollower);
            setLeaderSafe(oldFollower, oldLeader);
            setLeaderSafe(leader_a, null);
            setFollowerSafe(leader_a, null);
        }

        // 4. Insert leader_a between leader_b and its current follower (afterB).
        MilitiaNode afterB = getFollowerSafe(leader_b);

        // Link leader_a to leader_b
        setLeaderSafe(leader_a, leader_b);
        setFollowerSafe(leader_b, leader_a);

        // Link leader_a to the node that followed leader_b
        if (afterB != null) {
            setLeaderSafe(afterB, leader_a);
            setFollowerSafe(leader_a, afterB);
        }
    }

    /**
     * Sets a node as the first element in a chain (i.e., it has no leader).
     *
     * @param follower The node to make the first in the chain.
     */
    public static void makeFirstInChain(MilitiaNode follower) {
        setFollowerSafe(getLeaderSafe(follower), null);
        setLeaderSafe(follower, null);
    }

    /**
     * Sets a node as the last element in a chain (i.e., it has no follower).
     *
     * @param follower The node to make the last in the chain.
     */
    public static void makeLastInChain(MilitiaNode follower) {
        setLeaderSafe(getFollowerSafe(follower), null);
        setFollowerSafe(follower, null);
    }

    /**
     * Removes a node from its current position in the chain, effectively ejectng it.
     * The surrounding nodes are linked to each other to close the gap.
     *
     * @param node The node to eject.
     */
    public static void eject(MilitiaNode node) {
        MilitiaNode leader = getLeaderSafe(node);
        MilitiaNode follower = getFollowerSafe(node);

        // Link the node that followed the ejected node back to the node that led it.
        setFollowerSafe(follower, leader);
        setLeaderSafe(leader, follower);

        // Clear the node's links.
        setFollowerSafe(node, null);
        setLeaderSafe(node, null);
    }

    /**
     * Removes a node from its current position without modifying the surrounding chain structure,
     * effectively making it an isolated node.
     *
     * @param node The node to eject without linking neighbors.
     */
    public static void ejectNoLink(MilitiaNode node) {
        makeFirstInChain(node);
        makeLastInChain(node);
    }
}
