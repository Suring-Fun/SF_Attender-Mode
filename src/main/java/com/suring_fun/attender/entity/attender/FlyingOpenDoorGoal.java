package com.suring_fun.attender.entity.attender;

import java.util.EnumSet;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.Goal;

/**
 * A goal that attempts to open a door if the mob is close enough and not incapacitated.
 * This goal is designed to run concurrently while the mob is chasing.
 */
public class FlyingOpenDoorGoal extends Goal {
    // ==================== FIELDS ====================
    private final AttenderMob mob;
    private int scanDelay = 0;

    // ==================== METHODS ====================

    /**
     * Constructs a new FlyingOpenDoorGoal.
     *
     * @param mob The AttenderMob this goal is associated with.
     */
    public FlyingOpenDoorGoal(AttenderMob mob) {
        this.mob = mob;
        // Intentionally NO flags set so this runs concurrently while chasing!
        this.setFlags(EnumSet.noneOf(Goal.Flag.class));
    }

    /**
     * Determines if this goal can be used during the current game tick.
     *
     * @return true if the goal can proceed with its logic, false otherwise.
     */
    @Override
    public boolean canUse() {
        // Check if the mob is dying (e.g., "death from cringe"), in which case the goal cannot proceed.
        if (this.mob.isDyingBrick()) {
            return false;
        }
        // Decrement the scan delay counter.
        if (--this.scanDelay > 0) {
            return false;
        }
        // Set the scan delay to 4, meaning the goal will check every 4 ticks (0.2 seconds) while chasing.
        this.scanDelay = 4; // Check every 4 ticks (0.2s) while chasing
        return true;
    }

    /**
     * Executes the main logic of the goal, which involves checking nearby blocks to open doors.
     */
    @Override
    public void start() {
        BlockPos origin = this.mob.blockPosition();
        // Iterate over a cube of blocks surrounding the mob's position (3x3x3 area centered around the mob).
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-1, -1, -1), origin.offset(1, 1, 1))) {
            // Attempt to open the door at the current position if it is blocking the mob.
            DoorUtils.openIfBlocking(this.mob, this.mob.level(), pos);
        }
    }

    /**
     * Determines if this goal can continue to be used after the initial execution.
     *
     * @return false, as this is designed as a one-shot trigger per scan cycle.
     */
    @Override
    public boolean canContinueToUse() {
        return false; // One-shot trigger per scan
    }
}
