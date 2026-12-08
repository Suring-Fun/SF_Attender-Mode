package com.suring_fun.attender;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.EnumSet;
import java.util.function.BiPredicate;

public class CuriosityToObjectGoal extends Goal {
    /**
     * Default predicate: matches any wooden/hand-openable door currently blocking
     * an entrance.
     */
    public static final BiPredicate<Level, BlockPos> DOOR_PREDICATE = (level, pos) -> DoorUtils
            .isDoorBlockingEntrance(level, pos, level.getBlockState(pos));

    private final AttenderMob mob;
    private final BiPredicate<Level, BlockPos> objectPredicate;
    private final int horizontalRange;
    private final int verticalRange;

    private BlockPos targetPos;
    private int inspectTicks = 0;
    private int restTicks = 0;
    private boolean interruptable = false;

    public CuriosityToObjectGoal(AttenderMob mob, BiPredicate<Level, BlockPos> objectPredicate) {
        this(mob, objectPredicate, 24, 8, false);
    }

    public CuriosityToObjectGoal(AttenderMob mob, BiPredicate<Level, BlockPos> objectPredicate, boolean interruptable) {
        this(mob, objectPredicate, 24, 8, interruptable);
    }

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
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        this.interruptable = interruptable;
    }

    @Override
    public boolean isInterruptable() {
        return interruptable;
    }

    @Override
    public boolean canUse() {
        if (this.mob.isSaddled() || this.mob.isDyingBrick()) {
            return false;
        }
        if (this.restTicks > 0) {
            this.restTicks--;
            return false;
        }

        // Sample 2 random blocks per tick inside the visibility box (O(1) cost, no
        // cooldown needed!)
        Level level = this.mob.level();
        RandomSource random = this.mob.getRandom();
        BlockPos origin = this.mob.blockPosition();

        for (int i = 0; i < 256; i++) {
            BlockPos candidate = origin.offset(
                    random.nextIntBetweenInclusive(-this.horizontalRange, this.horizontalRange),
                    random.nextIntBetweenInclusive(-this.verticalRange, this.verticalRange),
                    random.nextIntBetweenInclusive(-this.horizontalRange, this.horizontalRange));
            if (level.isLoaded(candidate) && this.objectPredicate.test(level, candidate)) {
                var path = this.mob.getNavigation().createPath(candidate, 1);
                if (path != null && path.canReach()) {
                    this.targetPos = candidate.immutable();
                    this.inspectTicks = 120;
                    return true;
                }

            }
        }
        return false;
    }

    @Override
    public boolean canContinueToUse() {
        if (this.targetPos == null
                || this.mob.isSaddled()
                || this.mob.isDyingBrick()
                || this.inspectTicks <= 0) {
            return false;
        }
        // Stop automatically if the object no longer matches (e.g., FlyingOpenDoorGoal
        // opened the door)
        return this.objectPredicate.test(this.mob.level(), this.targetPos);
    }

    @Override
    public void start() {
        this.moveToTarget();
    }

    @Override
    public void tick() {
        if (this.targetPos == null)
            return;
        this.inspectTicks--;

        double x = this.targetPos.getX() + 0.5;
        double y = this.targetPos.getY() + 0.5;
        double z = this.targetPos.getZ() + 0.5;

        this.mob.getLookControl().setLookAt(x, y, z, 20.0f, 20.0f);
        if (this.mob.distanceToSqr(x, y, z) > 2.25) {
            this.moveToTarget();
        }
    }

    private double modifier = 1.1;

    public CuriosityToObjectGoal setModifier(double modifier) {
        this.modifier = modifier;
        return this;
    }

    private void moveToTarget() {
        this.mob.getNavigation().moveTo(
                this.targetPos.getX() + 0.5,
                this.targetPos.getY() + 0.5,
                this.targetPos.getZ() + 0.5,
                modifier);
    }

    @Override
    public void stop() {
        this.targetPos = null;
        this.restTicks = 40; // Brief 2-second pause after inspecting so it doesn't get stuck on one block
    }
}
