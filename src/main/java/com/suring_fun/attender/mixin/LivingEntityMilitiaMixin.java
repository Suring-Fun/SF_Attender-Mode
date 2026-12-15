package com.suring_fun.attender.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import com.suring_fun.attender.entity.cave_villager.CaveVillager;
import com.suring_fun.attender.entity.cave_villager.MilitiaNode;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMilitiaMixin implements MilitiaNode {

    @Unique
    @Nullable
    private LivingEntity attender$militiaLeader;

    @Unique
    @Nullable
    private CaveVillager attender$militiaFollower;

    @Override
    @Nullable
    public LivingEntity attender$getMilitiaLeader() {
        return this.attender$militiaLeader;
    }

    @Override
    public void attender$setMilitiaLeader(@Nullable LivingEntity leader) {
        this.attender$militiaLeader = leader;
    }

    @Override
    @Nullable
    public CaveVillager attender$getMilitiaFollower() {
        return this.attender$militiaFollower;
    }

    @Override
    public void attender$setMilitiaFollower(@Nullable CaveVillager follower) {
        this.attender$militiaFollower = follower;
    }
}
