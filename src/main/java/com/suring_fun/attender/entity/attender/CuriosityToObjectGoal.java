package com.suring_fun.attender.entity.attender;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.function.BiPredicate;

/**
 * A Goal that dictates the behavior of an AttenderMob to approach and inspect an object.
 * This goal searches for objects matching a specific predicate within a given range
 * and attempts to move towards the first valid target found.
 */
public class CuriosityToObjectGoal extends Goal {
    /**
     * A predicate used to check if a given BlockPos represents a closed door.
     */
    public static final BiPredicate<Level, BlockPos> DOOR_PREDICATE = (level, pos) -> DoorUtils
            .isClosedDoor(level, pos);

    private final AttenderMob mob;
    private final BiPredicate<Level, BlockPos> objectPredicate;
    private final int horizontalRange;
    private final int verticalRange;
    private final boolean interruptable;

    private BlockPos targetPos;
    private int inspectTicks = 0;
    private int restTicks = 0;
    private int scanCooldown = 0;
    private int repathTicks = 0;
    private double modifier = 1.1;

    /**
     * Constructs a CuriosityToObjectGoal with default ranges and interruptability.
     *
     * @param mob The AttenderMob this goal is applied to.
     * @param objectPredicate A predicate to test if a block position represents a target object.
     */
    public CuriosityToObjectGoal(AttenderMob mob, BiPredicate<Level, BlockPos> objectPredicate) {
        this(mob, objectPredicate, 16, 8, false);
    }

    /**
     * Constructs a CuriosityToObjectGoal with default ranges and interruptability set to true.
     *
     * @param mob The AttenderMob this goal is applied to.
     * @param objectPredicate A predicate to test if a block position represents a target object.
     * @param interruptable Whether the goal can be interrupted.
     */
    public CuriosityToObjectGoal(AttenderMob mob, BiPredicate<Level, BlockPos> objectPredicate, boolean interruptable) {
        this(mob, objectPredicate, 16, 8, interruptable);
    }

    /**
     * Constructs a CuriosityToObjectGoal with custom ranges and interruptability.
     *
     * @param mob The AttenderMob this goal is applied to.
     * @param objectPredicate A predicate to test if a block position represents a target object.
     * @param horizontalRange The maximum horizontal distance to search for objects.
     * @param verticalRange The maximum vertical distance to search for objects.
     * @param interruptable Whether the goal can be interrupted.
     */
    public CuriosityToObjectGoal(
            AttenderMob mob,
            BiPredicate<Level, BlockPos> objectPredicate,
            int horizontalRange,
            int verticalRange,
            boolean interruptable) {
        this.mob = mob;
        this.objectPredicate = objectPredicate;
        this.horizontalRange = horizontalRange;
        this.verticalRange = verticalRange;
        this.interruptable = interruptable;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    /**
     * Sets the modifier for movement calculations.
     *
     * @param modifier The multiplier for movement speed.
     * @return The current CuriosityToObjectGoal instance for chaining.
     */
    public CuriosityToObjectGoal setModifier(double modifier) {
        this.modifier = modifier;
        return this;
    }

    /**
     * Checks if this goal can be interrupted.
     *
     * @return true if the goal is interruptable, false otherwise.
     */
    @Override
    public boolean isInterruptable() {
        return interruptable;
    }

    /** Checks if this goal shall be updated each tick.
     * 
     * @return true if goal requires to be updated every tick.
     */
    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    /**
     * Checks if the goal can currently be used.
     * This checks for mob status, cooldowns, and attempts to find a target object.
     *
     * @return true if the goal can be used, false otherwise.
     */
    @Override
    public boolean canUse() {
        if (this.mob.isSaddled() || this.mob.isDyingBrick()) {
            return false;
        }
        if (this.restTicks > 0) {
            this.restTicks--;
            return false;
        }
        if (this.scanCooldown > 0) {
            this.scanCooldown--;
            return false;
        }

        Level level = this.mob.level();
        RandomSource random = this.mob.getRandom();
        BlockPos origin = this.mob.blockPosition();

        // Perform 32 random checks every ~4 ticks — resulting in almost zero CPU load.
        for (int i = 0; i < 32; i++) {
            BlockPos candidate = origin.offset(
                    random.nextIntBetweenInclusive(-this.horizontalRange, this.horizontalRange),
                    random.nextIntBetweenInclusive(-this.verticalRange, this.verticalRange),
                    random.nextIntBetweenInclusive(-this.horizontalRange, this.horizontalRange));

            if (level.isLoaded(candidate) && this.objectPredicate.test(level, candidate)) {
                if (hasLineOfSightToBlock(level, candidate)) {
                    this.targetPos = candidate.immutable();
                    this.inspectTicks = 120;
                    return true;
                }
            }
        }

        this.scanCooldown = 2;
        return false;
    }

    /**
     * Performs a fast raycast from the drone's eyes to the center of the target block (instead of a heavy 3D A*).
     *
     * @param level The level context to perform the raycast on.
     * @param target The BlockPos to check for line of sight.
     * @return true if the line of sight is clear or hits the target block exactly, false otherwise.
     */
    private boolean hasLineOfSightToBlock(Level level, BlockPos target) {
        Vec3 start = this.mob.getEyePosition();
        Vec3 end = Vec3.atCenterOf(target);

        BlockHitResult hit = level.clip(new ClipContext(
                start,
                end,
                ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,
                this.mob
        ));

        // The ray either hit nothing, or it hit exactly the target block (e.g., a door or redstone).
        return hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(target);
    }

    /**
     * Checks if the goal can continue to be used.
     * This checks if a target has been found and if the target still matches the object predicate.
     *
     * @return true if the goal can continue, false otherwise.
     */
    @Override
    public boolean canContinueToUse() {
        if (this.targetPos == null
                || this.mob.isSaddled()
                || this.mob.isDyingBrick()
                || this.inspectTicks <= 0) {
            return false;
        }
        return this.objectPredicate.test(this.mob.level(), this.targetPos);
    }

    /**
     * Initializes the goal, setting the initial state for movement.
     */
    @Override
    public void start() {
        this.repathTicks = 0;
        this.moveToTarget();
    }

    /**
     * Updates the goal state every game tick.
     */
    @Override
    public void tick() {
        if (this.targetPos == null) {
            return;
        }
        this.inspectTicks--;

        double x = this.targetPos.getX() + 0.5;
        double y = this.targetPos.getY() + 0.5;
        double z = this.targetPos.getZ() + 0.5;

        // Make the mob look at the center of the target block.
        this.mob.getLookControl().setLookAt(x, y, z, 20.0f, 20.0f);

        double distSqr = this.mob.distanceToSqr(x, y, z);
        if (distSqr > 2.25) {
            if (distSqr < 16.0) {
                // If closer than 4 blocks, move directly without navigation.
                this.mob.getMoveControl().setWantedPosition(x, y, z, this.modifier);
            } else if (--this.repathTicks <= 0) {
                // Otherwise, update the path no more than every 10 ticks.
                this.repathTicks = 10;
                this.moveToTarget();
            }
        }
    }

    /**
     * Calculates and sets the navigation path to move towards the target position.
     */
    private void moveToTarget() {
        this.mob.getNavigation().moveTo(
                this.targetPos.getX() + 0.5,
                this.targetPos.getY() + 0.5,
                this.targetPos.getZ() + 0.5,
                this.modifier);
    }

    /**
     * Stops the goal, resetting the target and setting rest ticks.
     */
    @Override
    public void stop() {
        this.targetPos = null;
        this.restTicks = 2;
    }
}
