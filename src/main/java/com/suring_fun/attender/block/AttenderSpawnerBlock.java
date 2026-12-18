package com.suring_fun.attender.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * A block entity that spawns Attender mobs upon interaction, proximity, or environmental triggers.
 * This block acts as a gravity-affected, explosive spawner.
 */
public class AttenderSpawnerBlock extends BaseEntityBlock {

    // ==================== FIELDS ====================

    // ==================== METHODS ====================

    /**
     * Constructs a new AttenderSpawnerBlock with the specified properties.
     *
     * @param properties The properties to apply to this block.
     */
    public AttenderSpawnerBlock(Properties properties) {
        super(properties);
    }

    /**
     * Creates a new BlockEntity for this block.
     *
     * @param pos The position of the block.
     * @param state The current state of the block.
     * @return The newly created BlockEntity.
     */
    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new AttenderSpawnerBlockEntity(pos, state);
    }

    /**
     * Gets the BlockEntityTicker for this block.
     *
     * @param level The level context.
     * @param state The current block state.
     * @param type The BlockEntityType to check against.
     * @return The BlockEntityTicker or null if not applicable on the client side.
     */
    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide()
            ? null
            : createTickerHelper(type, ModBlocks.ATTENDER_SPAWNER_BE, AttenderSpawnerBlockEntity::serverTick);
    }

    /**
     * Handles the logic when the block is placed.
     * Schedules a tick to initiate spawning logic shortly after placement.
     *
     * @param state The state of the block after placement.
     * @param level The level context.
     * @param pos The position where the block was placed.
     * @param oldState The state of the block before placement.
     * @param movedByPiston Indicates if the block was moved by a piston.
     */
    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        // Schedule a tick for this block to handle spawning logic.
        level.scheduleTick(pos, this, 2);
    }

    /**
     * Updates the shape of the block, which can be used for shape-based interactions.
     * Schedules a tick to handle spawning logic during shape updates.
     *
     * @param state The current state of the block.
     * @param levelReader The level reader.
     * @param scheduledTickAccess Access to scheduled tick operations.
     * @param pos The position of the block.
     * @param direction The direction of the shape check.
     * @param neighborPos The position of the neighbor block.
     * @param neighborState The state of the neighbor block.
     * @param random The random source.
     * @return The updated BlockState.
     */
    @Override
    protected BlockState updateShape(
            BlockState state,
            LevelReader level,
            ScheduledTickAccess scheduledTickAccess,
            BlockPos pos,
            Direction direction,
            BlockPos neighborPos,
            BlockState neighborState,
            RandomSource random) {
        // Schedule a tick for this block to handle spawning logic.
        scheduledTickAccess.scheduleTick(pos, this, 2);
        return super.updateShape(state, level, scheduledTickAccess, pos, direction, neighborPos, neighborState, random);
    }

    /**
     * Handles the event when a projectile hits this block.
     * Triggers an immediate explosion upon impact if executed on the server.
     *
     * @param level The level context.
     * @param state The state of the block.
     * @param hit The result of the block hit.
     * @param projectile The projectile that caused the hit.
     */
    @Override
    protected void onProjectileHit(Level level, BlockState state, BlockHitResult hit, Projectile projectile) {
        // Only execute logic on the server side.
        if (!level.isClientSide() && level instanceof ServerLevel serverLevel) {
            projectile.discard(); // Remove the projectile itself.
            explodeSpawner(serverLevel, hit.getBlockPos());
        }
    }

    /**
     * Executes logic every game tick for this block.
     * Checks for lava contact or falling block conditions to trigger spawning/explosion.
     *
     * @param state The current state of the block.
     * @param level The server level context.
     * @param pos The position of the block.
     * @param random The random source.
     */
    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        // If the spawner is in lava or near it, explode it.
        if (isTouchingLava(level, pos)) {
            explodeSpawner(level, pos);
            return;
        }

        // Check if the block below is a free falling block and if the block is above the minimum Y level.
        if (FallingBlock.isFree(level.getBlockState(pos.below())) && pos.getY() >= level.getMinY()) {
            // Initiate the falling block entity.
            FallingBlockEntity.fall(level, pos, state);
        }
    }

    /**
     * Checks if the given position is touching lava, either directly or adjacent to it.
     *
     * @param level The level context.
     * @param pos The position to check.
     * @return true if the position is touching lava, false otherwise.
     */
    private static boolean isTouchingLava(Level level, BlockPos pos) {
        // Check if the block at the position is in a lava fluid state.
        if (level.getFluidState(pos).is(FluidTags.LAVA)) {
            return true;
        }
        // Check all 6 directions to see if any adjacent block is in a lava fluid state.
        for (Direction dir : Direction.values()) {
            if (level.getFluidState(pos.relative(dir)).is(FluidTags.LAVA)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Explodes the block at the given position using a TNT explosion.
     *
     * @param level The server level context.
     * @param pos The position to explode.
     */
    private static void explodeSpawner(ServerLevel level, BlockPos pos) {
        // Remove the block from the level.
        level.removeBlock(pos, false);
        // Explode the area around the position with TNT interaction.
        level.explode(
            null,
            pos.getX() + 0.5,
            pos.getY() + 0.5,
            pos.getZ() + 0.5,
            4.5F,
            true,
            Level.ExplosionInteraction.TNT
        );
    }
}
