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

public class CuriosityToObjectGoal extends Goal {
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
        this.interruptable = interruptable;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    public CuriosityToObjectGoal setModifier(double modifier) {
        this.modifier = modifier;
        return this;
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
        if (this.scanCooldown > 0) {
            this.scanCooldown--;
            return false;
        }

        Level level = this.mob.level();
        RandomSource random = this.mob.getRandom();
        BlockPos origin = this.mob.blockPosition();

        // 16 случайных проверок раз в 10 тиков — почти нулевая нагрузка на CPU
        for (int i = 0; i < 16; i++) {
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

        this.scanCooldown = 10;
        return false;
    }

    /**
     * Быстрый рейкаст от глаз дрона до центра целевого блока (вместо тяжёлого 3D A*).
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

        // Луч либо ни во что не врезался, либо попал ровно в сам целевой блок (например, в дверь или редстоун)
        return hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(target);
    }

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

    @Override
    public void start() {
        this.repathTicks = 0;
        this.moveToTarget();
    }

    @Override
    public void tick() {
        if (this.targetPos == null) {
            return;
        }
        this.inspectTicks--;

        double x = this.targetPos.getX() + 0.5;
        double y = this.targetPos.getY() + 0.5;
        double z = this.targetPos.getZ() + 0.5;

        this.mob.getLookControl().setLookAt(x, y, z, 20.0f, 20.0f);

        double distSqr = this.mob.distanceToSqr(x, y, z);
        if (distSqr > 2.25) {
            if (distSqr < 16.0) {
                // На дистанции ближе 4 блоков летим напрямую без навигации
                this.mob.getMoveControl().setWantedPosition(x, y, z, this.modifier);
            } else if (--this.repathTicks <= 0) {
                // Иначе обновляем путь не чаще раза в 10 тиков
                this.repathTicks = 10;
                this.moveToTarget();
            }
        }
    }

    private void moveToTarget() {
        this.mob.getNavigation().moveTo(
                this.targetPos.getX() + 0.5,
                this.targetPos.getY() + 0.5,
                this.targetPos.getZ() + 0.5,
                this.modifier);
    }

    @Override
    public void stop() {
        this.targetPos = null;
        this.restTicks = 40;
    }
}
