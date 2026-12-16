package com.suring_fun.attender.mixin;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * This interface provides mixin accessors for the Mob class to inject custom logic
 * related to goal selection mechanisms.
 */
@Mixin(Mob.class)
public interface MobAccessor {
    /**
     * Provides access to the goal selector field of the Mob class.
     *
     * @return The GoalSelector instance for the mob's goal selection.
     */
    @Accessor("goalSelector")
    GoalSelector sf_getGoalSelector();

    /**
     * Provides access to the target selector field of the Mob class.
     *
     * @return The GoalSelector instance for the mob's target selection.
     */
    @Accessor("targetSelector")
    GoalSelector sf_getTargetSelector();
}
