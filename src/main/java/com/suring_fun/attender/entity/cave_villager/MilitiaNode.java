package com.suring_fun.attender.entity.cave_villager;

import org.jetbrains.annotations.Nullable;

/**
 * Interface defining the contract for a node within a militia structure,
 * specifically for Cave Villagers.
 * <p>
 * This interface manages the hierarchical relationships between militia members,
 * allowing nodes to identify their leader and designated followers within the
 * underground militia system.
 */
public interface MilitiaNode {

    /**
     * Retrieves the leader of the militia to which this node belongs.
     *
     * @return The leader of the militia, or null if no leader has been assigned to this node.
     */
    @Nullable
    MilitiaNode sf_attender_mode$getMilitiaLeader();

    /**
     * Assign the leader of the militia for this node.
     *
     * @param leader The MilitiaNode to be set as the leader. Can be null if the node is leaderless.
     */
    void sf_attender_mode$setMilitiaLeader(@Nullable MilitiaNode leader);

    /**
     * Retrieves the designated follower of the militia for this node.
     *
     * @return The follower node, or null if no follower has been assigned to this node.
     */
    @Nullable
    MilitiaNode sf_attender_mode$getMilitiaFollower();

    /**
     * Assign the follower node for this node.
     *
     * @param follower The MilitiaNode to be set as the follower. Can be null if the node has no designated follower.
     */
    void sf_attender_mode$setMilitiaFollower(@Nullable MilitiaNode follower);
}
