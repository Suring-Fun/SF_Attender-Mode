package com.suring_fun.attender.entity.cave_villager;

import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

public interface MilitiaNode {

    @Nullable
    LivingEntity attender$getMilitiaLeader();

    void attender$setMilitiaLeader(@Nullable LivingEntity leader);

    @Nullable
    CaveVillager attender$getMilitiaFollower();

    void attender$setMilitiaFollower(@Nullable CaveVillager follower);
}
