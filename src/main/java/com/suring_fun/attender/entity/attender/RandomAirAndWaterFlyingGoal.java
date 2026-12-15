package com.suring_fun.attender.entity.attender;

import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomFlyingGoal;
import net.minecraft.world.entity.ai.util.AirAndWaterRandomPos;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public class RandomAirAndWaterFlyingGoal extends WaterAvoidingRandomFlyingGoal {

    public RandomAirAndWaterFlyingGoal(PathfinderMob mob, double speedModifier) {
        super(mob, speedModifier);
        // Увеличиваем интервал между случайными перелётами со стандартных 120 тиков (6 сек) до 200 (10 сек)
        this.setInterval(200);
    }

    @Nullable
    @Override
    protected Vec3 getPosition() {
        Vec3 viewVector = this.mob.getViewVector(0.0f);
        // Убираем fallback на super.getPosition(), чтобы в тесных пещерах не делать двойной поиск точек
        return AirAndWaterRandomPos.getPos(
                this.mob,
                10,
                7,
                -2,
                viewVector.x,
                viewVector.z,
                (float) Math.PI / 2.0f
        );
    }
}
