package com.suring_fun.attender.entity.cave_villager;

import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

public class InteractWithRandomBlockGoal extends Goal {

    private final CaveVillager villager;
    private BlockPos targetPos = null;
    private Block lastBlockType = null;
    private int lastTypeCooldown = 0;
    private int moveTicks = 0;
    private int holdTicks = 0;
    private boolean hasInteracted = false;

    public InteractWithRandomBlockGoal(CaveVillager villager) {
        this.villager = villager;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean isInterruptable() {
        return true;
    }

    @Override
    public boolean canUse() {
        if (this.lastTypeCooldown > 0) {
            this.lastTypeCooldown--;
        }

        if (this.villager.isTrading() || this.villager.getTarget() != null || this.villager.isSleeping()) {
            return false;
        }

        // Проверяем раз в 8 тиков, но сразу 16 случайных точек
        if ((this.villager.tickCount & 7) != 0) {
            return false;
        }

        var nearestPlayer = this.villager.level().getNearestPlayer(this.villager, 24.0);
        if (nearestPlayer == null) {
            return false;
        }

        Level level = this.villager.level();
        RandomSource random = this.villager.getRandom();
        BlockPos origin = this.villager.blockPosition();

        for (int i = 0; i < 16; i++) {
            BlockPos candidate = origin.offset(
                    random.nextIntBetweenInclusive(-3, 3),
                    random.nextIntBetweenInclusive(-1, 2),
                    random.nextIntBetweenInclusive(-3, 3));

            if (!level.isLoaded(candidate)) {
                continue;
            }

            BlockState state = level.getBlockState(candidate);

            // Если попали в кровать — сразу переводим цель на изголовье и проверяем
            // занятость
            if (state.getBlock() instanceof BedBlock) {
                BlockPos headPos = (state.getValue(BedBlock.PART) == BedPart.HEAD)
                        ? candidate
                        : candidate.relative(state.getValue(BedBlock.FACING));
                BlockState headState = level.getBlockState(headPos);
                if (!(headState.getBlock() instanceof BedBlock) || headState.getValue(BedBlock.OCCUPIED)) {
                    continue;
                }
                candidate = headPos;
                state = headState;
            }

            // Запрещаем выбирать блок того же типа, пока не истёк кулдаун 3 секунды
            if (this.lastTypeCooldown > 0 && state.getBlock() == this.lastBlockType) {
                continue;
            }

            if (isInterestingBlock(level, candidate, state) && hasLineOfSight(level, candidate)) {
                this.targetPos = candidate.immutable();
                this.hasInteracted = false;
                this.moveTicks = 50;
                this.holdTicks = 0;
                return true;
            }
        }

        return false;
    }

    @Override
    public boolean canContinueToUse() {
        if (this.targetPos == null || this.villager.isTrading() || this.villager.getTarget() != null) {
            return false;
        }
        return !this.hasInteracted ? this.moveTicks > 0 : this.holdTicks > 0;
    }

    @Override
    public void start() {
        if (this.targetPos != null) {
            this.villager.getNavigation().moveTo(
                    this.targetPos.getX() + 0.5,
                    this.targetPos.getY(),
                    this.targetPos.getZ() + 0.5,
                    0.65);
        }
    }

    @Override
    public void tick() {
        if (this.targetPos == null) {
            return;
        }

        Level level = this.villager.level();
        BlockState state = level.getBlockState(this.targetPos);

        if (!isInterestingBlock(level, this.targetPos, state)) {
            this.targetPos = null;
            return;
        }

        if (!this.hasInteracted) {
            this.moveTicks--;
            this.villager.getLookControl().setLookAt(
                    this.targetPos.getX() + 0.5,
                    this.targetPos.getY() + 0.5,
                    this.targetPos.getZ() + 0.5);

            double dx = (this.targetPos.getX() + 0.5) - this.villager.getX();
            double dy = (this.targetPos.getY() + 0.5) - this.villager.getEyeY();
            double dz = (this.targetPos.getZ() + 0.5) - this.villager.getZ();
            double distSqr = dx * dx + dy * dy + dz * dz;

            Block b = state.getBlock();
            double maxDistSqr = (b instanceof BedBlock) ? 2.6 : 6.75;

            if (distSqr <= maxDistSqr) {
                this.villager.getNavigation().stop();
                performInteraction(level, this.targetPos, state);
                this.hasInteracted = true;

                boolean needsCleanup = (b instanceof ChestBlock || b instanceof BarrelBlock || b instanceof BedBlock);
                this.holdTicks = needsCleanup ? 25 : 1;
            }
        } else {
            this.holdTicks--;
            if (state.getBlock() instanceof ChestBlock && (this.holdTicks % 4 == 0)) {
                level.blockEvent(this.targetPos, state.getBlock(), 1, 1);
            }

            if (this.holdTicks <= 0) {
                finishInteraction(level, this.targetPos, state);
                this.lastBlockType = state.getBlock();
                this.lastTypeCooldown = 60; // 3 секунды запрета на этот тип блока
                this.targetPos = null;
            }
        }
    }

    @Override
    public void stop() {
        if (this.targetPos != null) {
            BlockState state = this.villager.level().getBlockState(this.targetPos);
            if (this.hasInteracted) {
                finishInteraction(this.villager.level(), this.targetPos, state);
            }
            this.lastBlockType = state.getBlock();
            this.lastTypeCooldown = 60;
        }
        this.targetPos = null;
        this.hasInteracted = false;
        this.moveTicks = 0;
        this.holdTicks = 0;
    }

    private boolean hasLineOfSight(Level level, BlockPos target) {
        Vec3 start = this.villager.getEyePosition();
        Vec3 end = Vec3.atCenterOf(target);
        BlockHitResult hit = level.clip(new ClipContext(
                start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this.villager));
        return hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(target);
    }

    private boolean isInterestingBlock(Level level, BlockPos pos, BlockState state) {
        if (state.isAir() || !state.getFluidState().isEmpty()) {
            return false;
        }

        Block block = state.getBlock();
        if (block == Blocks.TNT || block == Blocks.END_PORTAL_FRAME || block == Blocks.RESPAWN_ANCHOR) {
            return false;
        }

        // Проверяем только, что крышка сундука не заблокирована сверху
        if (block instanceof ChestBlock) {
            return state.getMenuProvider(level, pos) != null;
        }

        if (state.getMenuProvider(level, pos) != null) {
            return true;
        }

        return block instanceof DoorBlock
                || block instanceof TrapDoorBlock
                || block instanceof FenceGateBlock
                || block instanceof ButtonBlock
                || block instanceof LeverBlock
                || block instanceof NoteBlock
                || block instanceof JukeboxBlock
                || block instanceof BellBlock
                || block instanceof BedBlock
                || block instanceof ComposterBlock
                || block instanceof CauldronBlock
                || block instanceof ChiseledBookShelfBlock
                || block instanceof DecoratedPotBlock
                || block instanceof CandleBlock
                || block instanceof CandleCakeBlock
                || block instanceof RedStoneOreBlock
                || block == Blocks.AMETHYST_BLOCK
                || block == Blocks.LECTERN;
    }

    private void performInteraction(Level level, BlockPos pos, BlockState state) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }

        Block block = state.getBlock();

        // 1. Нотный блок
        if (block instanceof NoteBlock) {
            BlockState nextNote = state.cycle(NoteBlock.NOTE);
            level.setBlock(pos, nextNote, 3);
            level.blockEvent(pos, block, 0, 0);
            return;
        }

        // 2. Сундук: анимация крышки и звук (без генерации лута)
        if (block instanceof ChestBlock) {
            level.blockEvent(pos, block, 1, 1);
            level.playSound(null, pos, SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, 0.5f,
                    0.9f + level.getRandom().nextFloat() * 0.1f);
            return;
        }

        // 3. Бочка
        if (block instanceof BarrelBlock) {
            level.setBlock(pos, state.setValue(BarrelBlock.OPEN, true), 3);
            level.playSound(null, pos, SoundEvents.BARREL_OPEN, SoundSource.BLOCKS, 0.5f, 1.0f);
            return;
        }

        // 4. Кровать
        if (block instanceof BedBlock) {
            if (!state.getValue(BedBlock.OCCUPIED)) {
                this.villager.startSleeping(pos);
            }
            return;
        }

        // 5. Колокол
        if (block instanceof BellBlock bell) {
            bell.attemptToRing(this.villager, level, pos, Direction.NORTH);
            return;
        }
        // 6. Украшенный горшок
        if (block instanceof DecoratedPotBlock) {
            level.blockEvent(pos, block, 1, 0);
            level.playSound(null, pos, SoundEvents.DECORATED_POT_HIT, SoundSource.BLOCKS, 0.7f, 1.0f);
            return;
        }
        // 7. Аметистовый блок
        if (block == Blocks.AMETHYST_BLOCK) {
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.9f,
                    0.8f + level.getRandom().nextFloat() * 0.4f);
            return;
        }
        // 8. Кафедра
        if (block == Blocks.LECTERN) {
            level.playSound(null, pos, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 0.8f, 1.0f);
            return;
        }
        // 9. Остальные интерактивные блоки
        try {
            FakePlayer fakePlayer = FakePlayer.get(serverLevel);
            fakePlayer.setPos(this.villager.getX(), this.villager.getY(), this.villager.getZ());
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
            state.useWithoutItem(level, fakePlayer, hit);
        } catch (Exception ignored) {
        }
    }

    private void finishInteraction(Level level, BlockPos pos, BlockState state) {
        Block block = state.getBlock();
        if (block instanceof ChestBlock) {
            level.blockEvent(pos, block, 1, 0);
            level.playSound(null, pos, SoundEvents.CHEST_CLOSE, SoundSource.BLOCKS, 0.5f,
                    0.9f + level.getRandom().nextFloat() * 0.1f);
        } else if (block instanceof BarrelBlock) {
            level.setBlock(pos, state.setValue(BarrelBlock.OPEN, false), 3);
            level.playSound(null, pos, SoundEvents.BARREL_CLOSE, SoundSource.BLOCKS, 0.5f, 1.0f);
        } else if (this.villager.isSleeping()) {
            this.villager.stopSleeping();
        }
    }
}