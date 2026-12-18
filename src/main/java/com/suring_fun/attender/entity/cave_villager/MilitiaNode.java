package com.suring_fun.attender.entity.cave_villager;

import org.jetbrains.annotations.Nullable;

/**
 * Interface defining the contract for a node within a militia structure,
 * specifically for Cave Villagers.
 */
public interface MilitiaNode {

    /**
     * Gets the leader of the militia this node belongs to.
     *
     * @return The leader of the militia, or null if no leader is set.
     */
    @Nullable
    MilitiaNode sf_attender_mode$getMilitiaLeader();

    /**
     * Sets the leader of the militia for this node.
     *
     * @param leader The LivingEntity to be set as the militia leader. Can be null.
     */
    void sf_attender_mode$setMilitiaLeader(@Nullable MilitiaNode leader);

    /**
     * Gets the follower of the militia this node belongs to.
     *
     * @return The follower, or null if no follower is set.
     */
    @Nullable
    MilitiaNode sf_attender_mode$getMilitiaFollower();

    /**
     * Sets the follower of the militia for this node.
     *
     * @param follower The node to be set as the militia follower. Can be null.
     */
    void sf_attender_mode$setMilitiaFollower(@Nullable MilitiaNode follower);
}
