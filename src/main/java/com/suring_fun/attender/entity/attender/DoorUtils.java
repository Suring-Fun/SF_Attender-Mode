package com.suring_fun.attender.entity.attender;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.WoodType;
import net.minecraft.world.level.gameevent.GameEvent;

import java.util.List;
import java.util.Optional;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

/**
 * Utility class for handling door block logic, including checking if doors are closed or openable.
 */
public final class DoorUtils {

    /**
     * Interface defining the contract for door block adapters.
     */
    private interface DoorAdapter {
        /**
         * Checks if this adapter supports the given block state.
         *
         * @param state The current block state.
         * @return true if this adapter handles the block state.
         */
        boolean supports(BlockState state);

        /**
         * Checks if the door is blocking and if the passage along the determined axis is valid.
         *
         * @param level The level context.
         * @param pos The position of the door block.
         * @param state The current block state.
         * @return true if the door is blocking and the passage is valid.
         */
        boolean isBlockingAndValid(Level level, BlockPos pos, BlockState state);

        /**
         * Attempts to toggle the door state (open/close).
         *
         * @param level The level context.
         * @param pos The position of the door block.
         * @param state The current block state.
         * @param actor The entity attempting to toggle the door.
         * @return true if the toggle operation was successful.
         */
        boolean toggle(Level level, BlockPos pos, BlockState state, Entity actor);
    }

    /**
     * List of door adapters to check against for determining door behavior.
     */
    private static final List<DoorAdapter> ADAPTERS = List.of(
            // 1. Regular and iron doors (only check the lower half to avoid counting the door twice)
            new DoorAdapter() {
                @Override
                public boolean supports(BlockState state) {
                    return state.getBlock() instanceof DoorBlock;
                }

                @Override
                public boolean isBlockingAndValid(Level level, BlockPos pos, BlockState state) {
                    if (state.getValue(DoorBlock.HALF) != DoubleBlockHalf.LOWER) {
                        return false;
                    }
                    Direction blockingAxis = getDoorBlockingAxis(state);
                    return hasValidPassageAlongAxis(level, pos, blockingAxis)
                            || hasValidPassageAlongAxis(level, pos, blockingAxis.getOpposite());
                }

                @Override
                public boolean toggle(Level level, BlockPos pos, BlockState state, Entity actor) {
                    boolean nextOpen = !state.getValue(DoorBlock.OPEN);
                    ((DoorBlock) state.getBlock()).setOpen(actor, level, state, pos, nextOpen);
                    return true;
                }
            },

            // 2. Gates
            new PropertyToggleAdapter(
                    state -> state.getBlock() instanceof FenceGateBlock,
                    FenceGateBlock.OPEN,
                    WoodType.OAK.fenceGateOpen(),
                    WoodType.OAK.fenceGateClose(),
                    (level, pos, state) -> {
                        if (state.getValue(FenceGateBlock.OPEN)) {
                            return false;
                        }
                        Direction facing = state.getValue(FenceGateBlock.FACING);
                        return hasValidPassageAlongAxis(level, pos, facing)
                                || hasValidPassageAlongAxis(level, pos, facing.getOpposite());
                    }),

            // 3. Trapdoors
            // 3. Trapdoors (horizontal in ceiling/floor, and vertical in the doorway)
            new PropertyToggleAdapter(
                    state -> state.getBlock() instanceof TrapDoorBlock,
                    TrapDoorBlock.OPEN,
                    BlockSetType.OAK.trapdoorOpen(),
                    BlockSetType.OAK.trapdoorClose(),
                    (level, pos, state) -> {
                        if (!state.getValue(TrapDoorBlock.OPEN)) {
                            // Horizontal trapdoor: closes passage from above downwards
                            return isPassableOrOpenable(level, pos.above()) && isPassableOrOpenable(level, pos.below());
                        } else {
                            // Vertical trapdoor: closes passage in the wall along the FACING axis
                            Direction facing = state.getValue(TrapDoorBlock.FACING);
                            return hasValidPassageAlongAxis(level, pos, facing)
                                    || hasValidPassageAlongAxis(level, pos, facing.getOpposite());
                        }
                    })

    );

    /**
     * Functional interface for validating block states.
     */
    @FunctionalInterface
    private interface BlockValidator {
        /**
         * Tests the validity of the block state for a given level, position, and state.
         *
         * @param level The level context.
         * @param pos The position of the block.
         * @param state The current block state.
         * @return true if the state is valid.
         */
        boolean test(Level level, BlockPos pos, BlockState state);
    }

    /**
     * Adapter implementation for blocks whose state can be toggled (e.g., doors).
     */
    private record PropertyToggleAdapter(
            Predicate<BlockState> matcher,
            BooleanProperty openProperty,
            SoundEvent openSound,
            SoundEvent closeSound,
            BlockValidator validator) implements DoorAdapter {

        @Override
        public boolean supports(BlockState state) {
            return matcher.test(state);
        }

        @Override
        public boolean isBlockingAndValid(Level level, BlockPos pos, BlockState state) {
            return validator.test(level, pos, state);
        }

        @Override
        public boolean toggle(Level level, BlockPos pos, BlockState state, Entity actor) {
            boolean nextOpen = !state.getValue(openProperty);
            level.setBlock(pos, state.setValue(openProperty, nextOpen), Block.UPDATE_CLIENTS | Block.UPDATE_IMMEDIATE);
            level.playSound(
                    null,
                    pos,
                    nextOpen ? openSound : closeSound,
                    SoundSource.BLOCKS,
                    1.0f,
                    level.getRandom().nextFloat() * 0.1f + 0.9f);
            level.gameEvent(actor, nextOpen ? GameEvent.BLOCK_OPEN : GameEvent.BLOCK_CLOSE, pos);
            return true;
        }
    }

    /**
     * Predicate used to check if a door is closed.
     */
    public static final BiPredicate<Level, BlockPos> CLOSED_DOOR_PREDICATE = DoorUtils::isClosedDoor;

    private DoorUtils() {
    }

    /**
     * Finds the first DoorAdapter that supports the given block state.
     *
     * @param state The block state to check.
     * @return An Optional containing the matching DoorAdapter, or empty if none is found.
     */
    private static Optional<DoorAdapter> findAdapter(BlockState state) {
        for (DoorAdapter adapter : ADAPTERS) {
            if (adapter.supports(state)) {
                return Optional.of(adapter);
            }
        }
        return Optional.empty();
    }

    /**
     * Checks if a door at a given position is currently closed and valid.
     *
     * @param level The level context.
     * @param pos The position of the door block.
     * @return true if the door is considered closed and valid according to the adapter logic, false otherwise.
     */
    public static boolean isClosedDoor(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return findAdapter(state)
                .map(adapter -> adapter.isBlockingAndValid(level, pos, state))
                .orElse(false);
    }

    /**
     * Attempts to open a door if it is blocking and valid, and notifies a listener upon successful toggle.
     *
     * @param actor The entity attempting to toggle the door.
     * @param level The level context.
     * @param pos The position of the door block.
     * @return true if the door was successfully toggled open.
     */
    public static boolean openIfBlocking(Entity actor, Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        boolean toggled = findAdapter(state)
                .filter(adapter -> adapter.isBlockingAndValid(level, pos, state))
                .map(adapter -> adapter.toggle(level, pos, state, actor))
                .orElse(false);

        if (toggled && actor instanceof DoorListener listener && level instanceof ServerLevel serverLevel) {
            listener.onDoorToggled(serverLevel, pos, level.getBlockState(pos));
        }
        return toggled;
    }

    /**
     * Determines the blocking axis for a door based on its state.
     *
     * @param state The current block state.
     * @return The Direction representing the door's axis.
     */
    private static Direction getDoorBlockingAxis(BlockState state) {
        Direction facing = state.getValue(DoorBlock.FACING);
        if (!state.getValue(DoorBlock.OPEN)) {
            return facing;
        }
        DoorHingeSide hinge = state.getValue(DoorBlock.HINGE);
        // Determine the axis based on the hinge side (Left/Counter-Clockwise or Right/Clockwise)
        return hinge == DoorHingeSide.LEFT ? facing.getCounterClockWise() : facing.getClockWise();
    }

    /**
     * Checks if there is a valid passage along a specific direction axis.
     *
     * @param level The level context.
     * @param pos The position of the door block.
     * @param dir The direction axis to check passage along.
     * @return true if a valid passage exists along this axis.
     */
    private static boolean hasValidPassageAlongAxis(Level level, BlockPos pos, Direction dir) {
        Direction left = dir.getCounterClockWise();
        Direction right = dir.getClockWise();
        BlockPos front = pos.relative(dir);
        BlockPos back = pos.relative(dir.getOpposite());

        // Step 2: Corridor check [empty] - [door] - [empty]
        if (!isPassableOrOpenable(level, front) || !isPassableOrOpenable(level, back)) {
            return false;
        }

        // Step 1, Filter #1: [!empty] [door] [!empty]
        boolean filter1 = !isPassable(level, pos.relative(left)) && !isPassable(level, pos.relative(right));

        // Step 1, Filter #2: [!empty] [any] [!empty] one step forward along the hypothesized axis
        boolean filter2 = !isPassable(level, front.relative(left)) && !isPassable(level, front.relative(right));

        return filter1 || filter2;
    }

    /**
     * Checks if a position is passable or openable.
     *
     * @param level The level context.
     * @param pos The position to check.
     * @return true if the position is not solid or if a door adapter exists for it.
     */
    private static boolean isPassableOrOpenable(Level level, BlockPos pos) {
        if (!level.isLoaded(pos)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        // A position is passable if its collision shape is empty (air/empty block) or if a door adapter exists for it.
        return state.getCollisionShape(level, pos).isEmpty() || findAdapter(state).isPresent();
    }

    /**
     * Checks if a position is completely passable (i.e., it is air or an open door).
     *
     * @param level The level context.
     * @param pos The position to check.
     * @return true if the position is not solid.
     */
    private static boolean isPassable(Level level, BlockPos pos) {
        if (!level.isLoaded(pos)) {
            return false;
        }
        // A position is passable if its collision shape is empty.
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }
}
