package com.suring_fun.attender.entity.attender;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Interface for listeners interested in door toggling events.
 */
public interface DoorListener {
    /**
     * Called when a door's state is toggled.
     *
     * @param level The server level where the event occurred.
     * @param pos The block position where the door is located.
     * @param newState The new block state of the door.
     */
    void onDoorToggled(ServerLevel level, BlockPos pos, BlockState newState);
}
