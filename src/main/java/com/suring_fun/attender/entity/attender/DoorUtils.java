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

public final class DoorUtils {

    private interface DoorAdapter {
        boolean supports(BlockState state);

        boolean isBlockingAndValid(Level level, BlockPos pos, BlockState state);

        boolean toggle(Level level, BlockPos pos, BlockState state, Entity actor);
    }

    private static final List<DoorAdapter> ADAPTERS = List.of(
            // 1. Обычные и железные двери (проверяем только нижнюю половинку, чтобы не
            // считать дверь дважды)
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

            // 2. Калитки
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

            // 3. Люки
            // 3. Люки (и горизонтальные в полу/потолке, и вертикальные в дверном проёме)
            new PropertyToggleAdapter(
                    state -> state.getBlock() instanceof TrapDoorBlock,
                    TrapDoorBlock.OPEN,
                    BlockSetType.OAK.trapdoorOpen(),
                    BlockSetType.OAK.trapdoorClose(),
                    (level, pos, state) -> {
                        if (!state.getValue(TrapDoorBlock.OPEN)) {
                            // Горизонтальный люк: закрывает проход сверху вниз
                            return isPassableOrOpenable(level, pos.above()) && isPassableOrOpenable(level, pos.below());
                        } else {
                            // Вертикальный люк: закрывает проход в стене по оси FACING
                            Direction facing = state.getValue(TrapDoorBlock.FACING);
                            return hasValidPassageAlongAxis(level, pos, facing)
                                    || hasValidPassageAlongAxis(level, pos, facing.getOpposite());
                        }
                    })

    );

    @FunctionalInterface
    private interface BlockValidator {
        boolean test(Level level, BlockPos pos, BlockState state);
    }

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

    public static final BiPredicate<Level, BlockPos> CLOSED_DOOR_PREDICATE = DoorUtils::isClosedDoor;

    private DoorUtils() {
    }

    private static Optional<DoorAdapter> findAdapter(BlockState state) {
        for (DoorAdapter adapter : ADAPTERS) {
            if (adapter.supports(state)) {
                return Optional.of(adapter);
            }
        }
        return Optional.empty();
    }

    public static boolean isClosedDoor(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return findAdapter(state)
                .map(adapter -> adapter.isBlockingAndValid(level, pos, state))
                .orElse(false);
    }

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

    private static Direction getDoorBlockingAxis(BlockState state) {
        Direction facing = state.getValue(DoorBlock.FACING);
        if (!state.getValue(DoorBlock.OPEN)) {
            return facing;
        }
        DoorHingeSide hinge = state.getValue(DoorBlock.HINGE);
        return hinge == DoorHingeSide.LEFT ? facing.getCounterClockWise() : facing.getClockWise();
    }

    private static boolean hasValidPassageAlongAxis(Level level, BlockPos pos, Direction dir) {
        Direction left = dir.getCounterClockWise();
        Direction right = dir.getClockWise();
        BlockPos front = pos.relative(dir);
        BlockPos back = pos.relative(dir.getOpposite());

        // Этап 2: сквозной коридор [empty] - [door] - [empty]
        if (!isPassableOrOpenable(level, front) || !isPassableOrOpenable(level, back)) {
            return false;
        }

        // Этап 1, Фильтр #1: [!empty] [door] [!empty]
        boolean filter1 = !isPassable(level, pos.relative(left)) && !isPassable(level, pos.relative(right));

        // Этап 1, Фильтр #2: [!empty] [any] [!empty] на шаг вперёд по оси гипотезы
        boolean filter2 = !isPassable(level, front.relative(left)) && !isPassable(level, front.relative(right));

        return filter1 || filter2;
    }

    private static boolean isPassableOrOpenable(Level level, BlockPos pos) {
        if (!level.isLoaded(pos)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        return state.getCollisionShape(level, pos).isEmpty() || findAdapter(state).isPresent();
    }

    private static boolean isPassable(Level level, BlockPos pos) {
        if (!level.isLoaded(pos)) {
            return false;
        }
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }
}
