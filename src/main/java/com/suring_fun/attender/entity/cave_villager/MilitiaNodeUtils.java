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
 * system,
 * specifically dealing with MilitiaNodes, Leaders, and Followers.
 */
public final class MilitiaNodeUtils {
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

        // Leader not found.
        return null;
    }

    public static boolean isNodeInFollowers(MilitiaNode head, MilitiaNode target, int maxDepth) {
        if (head == null || target == null) {
            return false;
        }

        var visited = Collections.newSetFromMap(new IdentityHashMap<>());
        MilitiaNode current = head;

        for (int iter = 0; iter < maxDepth; iter++) {
            if (current == target) {
                return true; // Узел найден в этой цепочке
            }
            if (current == null || visited.contains(current)) {
                return false; // Дошли до конца или наткнулись на существующий цикл
            }
            visited.add(current);
            current = getFollowerSafe(current);
        }

        return false;
    }

    public static MilitiaNode getLastFollower(MilitiaNode node, int depth) {
        return getLastNodeItem(node, depth, (x) -> {
            return getFollowerSafe(x);
        });
    }

    public static MilitiaNode getLastLeader(MilitiaNode node, int depth) {
        return getLastNodeItem(node, depth, (x) -> {
            return getLeaderSafe(x);
        });
    }

    /**
     * TODO: mark as raw low-level method inside comments.
     * 
     * @param a
     * @param b
     */
    private static void setFollowerSafe(MilitiaNode a, MilitiaNode b) {
        if (a == null) {
            return;
        }

        a.sf_attender_mode$setMilitiaFollower(b);
    }

    /**
     * TODO: mark as raw low-level method inside comments.
     * 
     * @param a
     */
    private static void setLeaderSafe(MilitiaNode a, MilitiaNode b) {
        if (a == null) {
            return;
        }

        a.sf_attender_mode$setMilitiaLeader(b);
    }

    public static MilitiaNode getFollowerSafe(MilitiaNode a) {
        if (a == null) {
            return null;
        }

        return a.sf_attender_mode$getMilitiaFollower();
    }

    public static MilitiaNode getLeaderSafe(MilitiaNode b) {
        if (b == null) {
            return null;
        }

        return b.sf_attender_mode$getMilitiaLeader();
    }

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

    public static void insertChain(MilitiaNode leader_a, MilitiaNode leader_b, int depth) {
        if (leader_a == null || leader_b == null) {
            return;
        }

        // 1. Защита от вставки в самого себя и создания цикла
        if (leader_a == leader_b || isNodeInFollowers(leader_a, leader_b, depth)) {
            return;
        }

        // 2. Если leader_a уже стоит сразу за leader_b, ничего делать не нужно
        if (getLeaderSafe(leader_a) == leader_b) {
            return;
        }

        // 3. Аккуратно извлекаем leader_a из его текущей позиции (если он уже в цепи),
        // склеивая его бывшего лидера и бывшего последователя
        MilitiaNode oldLeader = getLeaderSafe(leader_a);
        MilitiaNode oldFollower = getFollowerSafe(leader_a);
        if (oldLeader != null || oldFollower != null) {
            setFollowerSafe(oldLeader, oldFollower);
            setLeaderSafe(oldFollower, oldLeader);
            setLeaderSafe(leader_a, null);
            setFollowerSafe(leader_a, null);
        }

        // 4. Вставляем leader_a между leader_b и его текущим последователем (afterB)
        MilitiaNode afterB = getFollowerSafe(leader_b);

        setLeaderSafe(leader_a, leader_b);
        setFollowerSafe(leader_b, leader_a);

        if (afterB != null) {
            setLeaderSafe(afterB, leader_a);
            setFollowerSafe(leader_a, afterB);
        }
    }

    public static void makeFirstInChain(MilitiaNode follower) {
        setFollowerSafe(getLeaderSafe(follower), null);
        setLeaderSafe(follower, null);
    }

    public static void makeLastInChain(MilitiaNode follower) {
        setLeaderSafe(getFollowerSafe(follower), null);
        setFollowerSafe(follower, null);
    }

    public static void eject(MilitiaNode node) {
        MilitiaNode leader = getLeaderSafe(node);
        MilitiaNode follower = getFollowerSafe(node);

        setLeaderSafe(follower, leader);
        setFollowerSafe(leader, follower);

        setFollowerSafe(node, null);
        setLeaderSafe(node, null);
    }

    public static void ejectNoLink(MilitiaNode node) {
        makeFirstInChain(node);
        makeLastInChain(node);
    }
}
