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

/**
 * A goal that allows a CaveVillager to interact with a randomly selected block
 * within a certain range, based on line of sight and block type.
 */
public class InteractWithRandomBlockGoal extends Goal {

    // ==================== FIELDS ====================
    private final CaveVillager villager;
    private BlockPos targetPos = null;
    private Block lastBlockType = null;
    private int lastTypeCooldown = 0;
    private int moveTicks = 0;
    private int holdTicks = 0;
    private boolean hasInteracted = false;

    // ==================== METHODS ====================

    /**
     * Constructs a new InteractWithRandomBlockGoal.
     *
     * @param villager The CaveVillager this goal is associated with.
     */
    public InteractWithRandomBlockGoal(CaveVillager villager) {
        this.villager = villager;
        // Set flags to allow movement and looking actions.
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    /**
     * Checks if this goal can be interrupted.
     *
     * @return true if the goal can be interrupted, false otherwise.
     */
    @Override
    public boolean isInterruptable() {
        return true;
    }

    /**
     * Checks if the goal is currently usable.
     *
     * @return true if the goal can be used, false otherwise.
     */
    @Override
    public boolean canUse() {
        // Decrement the cooldown timer if it is active.
        if (this.lastTypeCooldown > 0) {
            this.lastTypeCooldown--;
        }

        // Check if the villager is currently trading, has a target, or is sleeping, which prevents interaction.
        if (this.villager.isTrading() || this.villager.getTarget() != null || this.villager.isSleeping()) {
            return false;
        }

        // Check if the villager is in a state where interaction is disallowed (e.g., based on tick count).
        // This check seems to be a specific constraint related to the villager's internal state timing.
        if ((this.villager.tickCount & 7) != 0) {
            return false;
        }

        // Find the nearest player within a 24.0 block radius.
        var nearestPlayer = this.villager.level().getNearestPlayer(this.villager, 24.0);
        if (nearestPlayer == null) {
            return false;
        }

        Level level = this.villager.level();
        RandomSource random = this.villager.getRandom();
        BlockPos origin = this.villager.blockPosition();

        // Iterate 16 times to check for a target block.
        for (int i = 0; i < 16; i++) {
            // Generate a candidate position offset around the villager's position.
            BlockPos candidate = origin.offset(
                    random.nextIntBetweenInclusive(-3, 3),
                    random.nextIntBetweenInclusive(-1, 2),
                    random.nextIntBetweenInclusive(-3, 3));

            // Skip if the candidate position is not loaded in the level.
            if (!level.isLoaded(candidate)) {
                continue;
            }

            BlockState state = level.getBlockState(candidate);

            // If the candidate is a bed block, check if it is the head or if the head is occupied.
            // If it is a bed, we try to target the head position if it exists and is unoccupied.
            if (state.getBlock() instanceof BedBlock) {
                BlockPos headPos = (state.getValue(BedBlock.PART) == BedPart.HEAD)
                        ? candidate
                        : candidate.relative(state.getValue(BedBlock.FACING));
                BlockState headState = level.getBlockState(headPos);
                // Check if the head position is a valid, unoccupied bed.
                if (!(headState.getBlock() instanceof BedBlock) || headState.getValue(BedBlock.OCCUPIED)) {
                    continue;
                }
                candidate = headPos;
                state = headState;
            }

            // Prevent selecting the same block type if the cooldown is active.
            if (this.lastTypeCooldown > 0 && state.getBlock() == this.lastBlockType) {
                continue;
            }

            // Check if the block is interesting and has line of sight to it.
            if (isInterestingBlock(level, candidate, state) && hasLineOfSight(level, candidate)) {
                this.targetPos = candidate.immutable();
                this.hasInteracted = false;
                this.moveTicks = 50; // Set a long duration for movement
                this.holdTicks = 0;
                return true; // Found a valid target
            }
        }

        return false; // No valid target found after checking all possibilities
    }

    /**
     * Checks if the goal can continue to be used.
     *
     * @return true if the goal can continue, false otherwise.
     */
    @Override
    public boolean canContinueToUse() {
        // If no target is set, or if the villager is trading or has a target, cannot continue.
        if (this.targetPos == null || this.villager.isTrading() || this.villager.getTarget() != null) {
            return false;
        }
        // If interaction has not occurred, continue only if movement ticks are positive.
        // If interaction has occurred, continue only if hold ticks are positive.
        return !this.hasInteracted ? this.moveTicks > 0 : this.holdTicks > 0;
    }

    /**
     * Initializes the movement towards the target position.
     */
    @Override
    public void start() {
        if (this.targetPos != null) {
            // Move the villager towards the target position with a specific speed.
            this.villager.getNavigation().moveTo(
                    this.targetPos.getX() + 0.5,
                    this.targetPos.getY(),
                    this.targetPos.getZ() + 0.5,
                    0.65);
        }
    }

    /**
     * Updates the goal state every game tick.
     */
    @Override
    public void tick() {
        if (this.targetPos == null) {
            return;
        }

        Level level = this.villager.level();
        BlockState state = level.getBlockState(this.targetPos);

        // Check if the target block is still interesting.
        if (!isInterestingBlock(level, this.targetPos, state)) {
            this.targetPos = null; // Reset target if the block is no longer valid.
            return;
        }

        if (!this.hasInteracted) {
            // Phase 1: Movement
            this.moveTicks--;
            // Set the villager's gaze towards the target.
            this.villager.getLookControl().setLookAt(
                    this.targetPos.getX() + 0.5,
                    this.targetPos.getY() + 0.5,
                    this.targetPos.getZ() + 0.5);

            // Calculate distance components.
            double dx = (this.targetPos.getX() + 0.5) - this.villager.getX();
            double dy = (this.targetPos.getY() + 0.5) - this.villager.getEyeY();
            double dz = (this.targetPos.getZ() + 0.5) - this.villager.getZ();
            double distSqr = dx * dx + dy * dy + dz * dz;

            Block b = state.getBlock();
            // Determine the maximum allowed distance squared based on the block type (e.g., beds are closer).
            double maxDistSqr = (b instanceof BedBlock) ? 2.6 : 6.75;

            // Check if the villager is close enough to interact.
            if (distSqr <= maxDistSqr) {
                this.villager.getNavigation().stop(); // Stop movement.
                performInteraction(level, this.targetPos, state); // Attempt interaction.
                this.hasInteracted = true; // Mark interaction as complete.

                // Determine hold time based on the block type.
                boolean needsCleanup = (b instanceof ChestBlock || b instanceof BarrelBlock || b instanceof BedBlock);
                this.holdTicks = needsCleanup ? 25 : 1;
            }
        } else {
            // Phase 2: Holding interaction
            this.holdTicks--;
            // If it's a chest block and the hold timer aligns, trigger a block event (e.g., for animation).
            if (state.getBlock() instanceof ChestBlock && (this.holdTicks % 4 == 0)) {
                level.blockEvent(this.targetPos, state.getBlock(), 1, 1);
            }

            // Check if the hold time has expired.
            if (this.holdTicks <= 0) {
                finishInteraction(level, this.targetPos, state); // Finalize the interaction.
                this.lastBlockType = state.getBlock();
                this.lastTypeCooldown = 60; // Set cooldown for 3 seconds on this block type.
                this.targetPos = null; // Clear the target.
            }
        }
    }

    /**
     * Stops the goal, typically when the villager is removed or the goal is cancelled.
     */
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

    /**
     * Checks if there is a line of sight between the villager's eye and the target block.
     *
     * @param level The level to check against.
     * @param target The BlockPos to check line of sight to.
     * @return true if line of sight exists (including hitting the target block itself), false otherwise.
     */
    private boolean hasLineOfSight(Level level, BlockPos target) {
        Vec3 start = this.villager.getEyePosition();
        Vec3 end = Vec3.atCenterOf(target);
        // Perform a clip check to see if anything obstructS the view.
        BlockHitResult hit = level.clip(new ClipContext(
                start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this.villager));
        // Return true if the hit is a miss (no obstruction) or if the hit position is exactly the target position.
        return hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(target);
    }

    /**
     * Determines if a given block state is considered an "interesting" block for interaction.
     *
     * @param level The level context.
     * @param pos The block position to check.
     * @param state The block state at that position.
     * @return true if the block is eligible for interaction.
     */
    private boolean isInterestingBlock(Level level, BlockPos pos, BlockState state) {
        // Block must not be air and must have a fluid state (i.e., not empty air).
        if (state.isAir() || !state.getFluidState().isEmpty()) {
            return false;
        }

        Block block = state.getBlock();
        // Exclude blocks that cannot be interacted with (e.g., TNT, portals, spawn anchors).
        if (block == Blocks.TNT || block == Blocks.END_PORTAL_FRAME || block == Blocks.RESPAWN_ANCHOR) {
            return false;
        }

        // Check for chest block: only allow interaction if the inventory menu is available.
        if (block instanceof ChestBlock) {
            return state.getMenuProvider(level, pos) != null;
        }

        // Check if the block has a menu provider (indicating it's an interactive item).
        if (state.getMenuProvider(level, pos) != null) {
            return true;
        }

        // List of specific blocks that are considered interactive.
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

    /**
     * Executes the specific interaction logic based on the type of block found.
     *
     * @param level The level context.
     * @param pos The position of the block being interacted with.
     * @param state The block state at the position.
     */
    private void performInteraction(Level level, BlockPos pos, BlockState state) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }

        Block block = state.getBlock();

        // 1. Note Block interaction: Cycle to the next note.
        if (block instanceof NoteBlock) {
            BlockState nextNote = state.cycle(NoteBlock.NOTE);
            level.setBlock(pos, nextNote, 3);
            level.blockEvent(pos, block, 0, 0);
            return;
        }

        // 2. Chest Block interaction: Trigger animation and sound without generating loot.
        if (block instanceof ChestBlock) {
            level.blockEvent(pos, block, 1, 1);
            level.playSound(null, pos, SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, 0.5f,
                    0.9f + level.getRandom().nextFloat() * 0.1f);
            return;
        }

        // 3. Barrel Block interaction: Open the barrel.
        if (block instanceof BarrelBlock) {
            level.setBlock(pos, state.setValue(BarrelBlock.OPEN, true), 3);
            level.playSound(null, pos, SoundEvents.BARREL_OPEN, SoundSource.BLOCKS, 0.5f, 1.0f);
            return;
        }

        // 4. Bed Block interaction: Attempt to put the villager to sleep.
        if (block instanceof BedBlock) {
            if (!state.getValue(BedBlock.OCCUPIED)) {
                this.villager.startSleeping(pos);
            }
            return;
        }

        // 5. Bell Block interaction: Attempt to ring the bell.
        if (block instanceof BellBlock bell) {
            bell.attemptToRing(this.villager, level, pos, Direction.NORTH);
            return;
        }
        // 6. Decorated Pot Block interaction: Trigger hit sound.
        if (block instanceof DecoratedPotBlock) {
            level.blockEvent(pos, block, 1, 0);
            level.playSound(null, pos, SoundEvents.DECORATED_POT_HIT, SoundSource.BLOCKS, 0.7f, 1.0f);
            return;
        }
        // 7. Amethyst Block interaction: Play chime sound.
        if (block == Blocks.AMETHYST_BLOCK) {
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.9f,
                    0.8f + level.getRandom().nextFloat() * 0.4f);
            return;
        }
        // 8. Lectern interaction: Play page turn sound.
        if (block == Blocks.LECTERN) {
            level.playSound(null, pos, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 0.8f, 1.0f);
            return;
        }
        // 9. Other interactive blocks: Attempt to use the block without an item.
        try {
            FakePlayer fakePlayer = FakePlayer.get(serverLevel);
            fakePlayer.setPos(this.villager.getX(), this.villager.getY(), this.villager.getZ());
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
            state.useWithoutItem(level, fakePlayer, hit);
        } catch (Exception ignored) {
            // Ignore exceptions during interaction attempt.
        }
    }

    /**
     * Finalizes the interaction sequence, cleaning up the block state or villager state.
     *
     * @param level The level context.
     * @param pos The position of the block.
     * @param state The block state.
     */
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
