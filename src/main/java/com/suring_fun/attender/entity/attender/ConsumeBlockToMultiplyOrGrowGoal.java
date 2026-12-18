package com.suring_fun.attender.entity.attender;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;

import java.util.function.BiPredicate;

/**
 * A goal that attempts to consume a block if it is a designated food item
 * within a certain radius of the AttenderMob.
 * This goal is used to trigger growth or reproduction when the Attender consumes its diet.
 */
public class ConsumeBlockToMultiplyOrGrowGoal extends Goal {
    private final AttenderMob mob;
    private final BiPredicate<Level, BlockPos> foodPredicate;
    private int scanCooldown = 0;

    /**
     * Constructs a new ConsumeBlockToMultiplyOrGrowGoal.
     *
     * @param mob The AttenderMob this goal is associated with.
     * @param foodPredicate A predicate to test if a given Level and BlockPos
     *                      constitutes food.
     */
    public ConsumeBlockToMultiplyOrGrowGoal(AttenderMob mob, BiPredicate<Level, BlockPos> foodPredicate) {
        this.mob = mob;
        this.foodPredicate = foodPredicate;
        // No MOVE/LOOK flags needed: CuriosityToObjectGoal flies the Drone to the
        // block,
        // and this Goal passively eats it the moment the Drone gets within 1 block!
    }

    /**
     * Checks if this goal can be used.
     *
     * @return true if the goal can be used, false otherwise.
     */
    @Override
    public boolean canUse() {
        // Check if the mob is in a state where it cannot consume blocks (e.g., dying,
        // spawning babies).
        if (this.mob.isDyingBrick() || this.mob.isSpawningBabiesRightNow()) {
            return false;
        }
        // Check if the scan cooldown is active.
        if (--this.scanCooldown > 0) {
            return false;
        }
        this.scanCooldown = 10; // Set the cooldown to 10 ticks, which is 0.5 seconds at 20 ticks per second.
        return true;
    }

    /**
     * Executes the logic for the goal, attempting to find and consume a food block.
     */
    @Override
    public void start() {
        Level level = this.mob.level();
        if (!(level instanceof ServerLevel serverLevel))
            return;

        BlockPos origin = this.mob.blockPosition();
        // Iterate through a 3x3 area centered around the mob's position (including the
        // center block).
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-1, -1, -1), origin.offset(1, 1, 1))) {
            // Test if the current position is considered food by the provided predicate.
            if (this.foodPredicate.test(level, pos)) {
                // If food is found, destroy the block at that position.
                level.destroyBlock(pos, false);
                // Play a sound effect indicating consumption.
                level.playSound(null, pos, SoundEvents.GENERIC_EAT.value(), SoundSource.HOSTILE, 1.2f, 0.9f);
                if (this.mob.isBaby()) {
                    this.mob.growUp();
                } else {
                    // Trigger a visual effect related to the mob's state change.
                    this.mob.startBabySpawningFlash(serverLevel);
                }
                break; // Stop searching once the first food item is found and consumed.
            }
        }
    }

    /**
     * Checks if the goal can continue to be used after starting.
     *
     * @return false, as this goal is designed to execute once upon starting.
     */
    @Override
    public boolean canContinueToUse() {
        return false;
    }
}
