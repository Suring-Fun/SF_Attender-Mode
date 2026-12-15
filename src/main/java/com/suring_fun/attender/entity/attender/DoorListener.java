package com.suring_fun.attender.entity.attender;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

public interface DoorListener {
    void onDoorToggled(ServerLevel level, BlockPos pos, BlockState newState);
}
