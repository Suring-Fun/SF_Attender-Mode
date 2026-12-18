package com.suring_fun.attender.entity.attender;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Interface for entities or systems that wish to be notified when a door's state changes.
 * This is used to hook into door toggling events, such as when an Attender opens or closes a door.
 */
public interface DoorListener {
    /**
     * Called when a door's state is toggled.
     *
     * @param level The server level where the event occurred.
     * @param pos The block position where the door is located.
     * @param newState The new block state of the door (e.g., open or closed).
     */
    void onDoorToggled(ServerLevel level, BlockPos pos, BlockState newState);
}
