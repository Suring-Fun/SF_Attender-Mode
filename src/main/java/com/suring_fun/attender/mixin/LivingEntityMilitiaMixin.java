package com.suring_fun.attender.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import com.suring_fun.attender.entity.cave_villager.MilitiaNode;

/**
 * Mixin for LivingEntity to inject militia-related fields and methods.
 * This mixin targets LivingEntity to add functionality related to militia leaders and followers,
 * allowing entities to participate in the underground militia system.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMilitiaMixin implements MilitiaNode {

    /**
     * A unique, nullable field to hold the militia leader entity.
     */
    @Unique
    @Nullable
    private MilitiaNode sf_attender_mode$militiaLeader;

    /**
     * A unique, nullable field to hold the militia follower entity.
     */
    @Unique
    @Nullable
    private MilitiaNode sf_attender_mode$militiaFollower;

    /**
     * Gets the militia leader associated with this entity.
     *
     * @return The militia leader, or null if not set.
     */
    @Override
    @Nullable
    public MilitiaNode sf_attender_mode$getMilitiaLeader() {
        return this.sf_attender_mode$militiaLeader;
    }

    /**
     * Sets the militia leader for this entity.
     *
     * @param leader The LivingEntity to set as the militia leader.
     */
    @Override
    public void sf_attender_mode$setMilitiaLeader(@Nullable MilitiaNode leader) {
        this.sf_attender_mode$militiaLeader = leader;
    }

    /**
     * Gets the militia follower associated with this entity.
     *
     * @return The militia follower, or null if not set.
     */
    @Override
    @Nullable
    public MilitiaNode sf_attender_mode$getMilitiaFollower() {
        return this.sf_attender_mode$militiaFollower;
    }

    /**
     * Sets the militia follower for this entity.
     *
     * @param follower The CaveVillager to set as the militia follower.
     */
    @Override
    public void sf_attender_mode$setMilitiaFollower(@Nullable MilitiaNode follower) {
        this.sf_attender_mode$militiaFollower = follower;
    }
}
