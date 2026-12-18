package com.suring_fun.attender.entity.attender;

import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomFlyingGoal;
import net.minecraft.world.entity.ai.util.AirAndWaterRandomPos;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * A variant of WaterAvoidingRandomFlyingGoal that modifies the interval between random flights.
 * This class increases the interval between random flights to make the movement slower.
 */
public class RandomAirAndWaterFlyingGoal extends WaterAvoidingRandomFlyingGoal {

    // ==================== FIELDS ====================

    // ==================== METHODS ====================

    /**
     * Constructs a new RandomAirAndWaterFlyingGoal.
     *
     * @param mob The PathfinderMob this goal is associated with.
     * @param speedModifier A modifier applied to the base speed of the goal.
     */
    public RandomAirAndWaterFlyingGoal(PathfinderMob mob, double speedModifier) {
        super(mob, speedModifier);
        // Increase the interval between random flights from the default 120 ticks (6 seconds) to 200 ticks (10 seconds).
        this.setInterval(200);
    }

    /**
     * Gets the position vector for the goal.
     *
     * @return The calculated Vec3 position.
     * @throws NullPointerException if the mob is null (inherited from super).
     */
    @Nullable
    @Override
    protected Vec3 getPosition() {
        Vec3 viewVector = this.mob.getViewVector(0.0f);
        // Calculate a random position in the air/water, avoiding the default super.getPosition() logic to prevent redundant searches in confined spaces like caves.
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
