package com.suring_fun.attender;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomFlyingGoal;
import net.minecraft.world.entity.ai.util.AirAndWaterRandomPos;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public class RandomAirAndWaterFlyingGoal extends WaterAvoidingRandomFlyingGoal {

    public RandomAirAndWaterFlyingGoal(PathfinderMob mob, double speedModifier) {
        super(mob, speedModifier);
    }

    @Nullable
    @Override
    protected Vec3 getPosition() {
        Vec3 viewVector = this.mob.getViewVector(0.0f);
        // Samples 3D points across BOTH open air and water within 10 blocks horizontally and 7 vertically
        Vec3 pos = AirAndWaterRandomPos.getPos(
                this.mob,
                10,
                7,
                -2,
                viewVector.x,
                viewVector.z,
                (float) Math.PI / 2.0f
        );
        return pos != null ? pos : super.getPosition();
    }
}