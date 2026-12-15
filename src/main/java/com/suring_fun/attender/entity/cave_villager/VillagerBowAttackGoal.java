package com.suring_fun.attender.entity.cave_villager;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

public class VillagerBowAttackGoal<T extends Mob & RangedAttackMob> extends Goal {
    private final T mob;
    private final double speedModifier;
    private final int attackIntervalMin;
    private final float attackRadiusSqr;
    private int attackTime = -1;
    private int seeTime;
    private boolean strafingClockwise;
    private boolean strafingBackwards;
    private int strafingTime = -1;

    public VillagerBowAttackGoal(T mob, double speedModifier, int attackIntervalMin, float attackRadius) {
        this.mob = mob;
        this.speedModifier = speedModifier;
        this.attackIntervalMin = attackIntervalMin;
        this.attackRadiusSqr = attackRadius * attackRadius;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return this.mob.getTarget() != null && this.isHoldingBow();
    }

    private boolean isHoldingBow() {
        return this.mob.isHolding(Items.BOW);
    }

    @Override
    public boolean canContinueToUse() {
        return (this.canUse() || !this.mob.getNavigation().isDone()) && this.isHoldingBow();
    }

    @Override
    public void start() {
        super.start();
        this.mob.setAggressive(true);
    }

    @Override
    public void stop() {
        super.stop();
        this.mob.setAggressive(false);
        this.seeTime = 0;
        this.attackTime = -1;
        this.mob.stopUsingItem();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        LivingEntity target = this.mob.getTarget();
        if (target == null) {
            return;
        }

        double distSqr = this.mob.distanceToSqr(target.getX(), target.getY(), target.getZ());
        boolean canSee = this.mob.getSensing().hasLineOfSight(target);
        boolean wasSeeing = this.seeTime > 0;

        if (canSee != wasSeeing) {
            this.seeTime = 0;
        }

        if (canSee) {
            this.seeTime++;
        } else {
            this.seeTime--;
        }

        if (distSqr <= this.attackRadiusSqr && this.seeTime >= 20) {
            this.mob.getNavigation().stop();
            this.strafingTime++;
        } else {
            this.mob.getNavigation().moveTo(target, this.speedModifier);
            this.strafingTime = -1;
        }

        if (this.strafingTime >= 20) {
            if (this.mob.getRandom().nextFloat() < 0.3f) {
                this.strafingClockwise = !this.strafingClockwise;
            }
            if (this.mob.getRandom().nextFloat() < 0.3f) {
                this.strafingBackwards = !this.strafingBackwards;
            }
            this.strafingTime = 0;
        }

        if (this.strafingTime > -1) {
            if (distSqr > (double) (this.attackRadiusSqr * 0.75f)) {
                this.strafingBackwards = false;
            } else if (distSqr < 42.25) {
                this.strafingBackwards = true;
            }

            this.mob.lookAt(target, 30.0f, 30.0f);

            float forwardSpeed = this.strafingBackwards ? -0.5f : 0.5f;
            float strafeSpeed = this.strafingClockwise ? 0.5f : -0.5f;

            // Проверяем препятствия и обрывы по курсу стрейфа
            Vec3 nextStep = getStrafeWorldOffset(forwardSpeed, strafeSpeed, 0.85);
            if (!isStepSafe(nextStep)) {
                // Пробуем только боковой стрейф без отхода назад/вперёд
                forwardSpeed = 0.0f;
                nextStep = getStrafeWorldOffset(0.0f, strafeSpeed, 0.85);
                if (!isStepSafe(nextStep)) {
                    // Упёрлись в угол или обрыв со всех сторон — стоим на месте и меняем направление
                    strafeSpeed = 0.0f;
                    this.strafingClockwise = !this.strafingClockwise;
                }
            }

            if ((forwardSpeed != 0.0f || strafeSpeed != 0.0f) && shouldJumpOverObstacle(nextStep)) {
                this.mob.getJumpControl().jump();
            }

            this.mob.getMoveControl().strafe(forwardSpeed, strafeSpeed);
        } else {
            this.mob.getLookControl().setLookAt(target, 30.0f, 30.0f);
        }

        if (this.mob.isUsingItem()) {
            if (!canSee && this.seeTime < -60) {
                this.mob.stopUsingItem();
            } else if (canSee) {
                int useTicks = this.mob.getTicksUsingItem();
                if (useTicks >= 20) {
                    this.mob.stopUsingItem();
                    this.mob.performRangedAttack(target, BowItem.getPowerForTime(useTicks));
                    this.attackTime = this.attackIntervalMin;
                }
            }
        } else if (--this.attackTime <= 0 && this.seeTime >= -60) {
            this.mob.startUsingItem(ProjectileUtil.getWeaponHoldingHand(this.mob, Items.BOW));
        }
    }

    /**
     * Переводит локальные forward/strafe в мировые координаты на дистанции checkDist.
     */
    private Vec3 getStrafeWorldOffset(float forward, float strafe, double checkDist) {
        float yawRad = this.mob.getYRot() * Mth.DEG_TO_RAD;
        float sin = Mth.sin(yawRad);
        float cos = Mth.cos(yawRad);

        // В Minecraft: forward идёт по (-sin, cos), strafe (влево +) по (cos, sin)
        double dx = strafe * cos - forward * sin;
        double dz = forward * cos + strafe * sin;
        double len = Math.sqrt(dx * dx + dz * dz);

        if (len < 1.0E-4) {
            return this.mob.position();
        }
        return this.mob.position().add((dx / len) * checkDist, 0.0, (dz / len) * checkDist);
    }

    /**
     * Проверяет, нет ли впереди обрыва глубже 2 блоков или лавы.
     */
    private boolean isStepSafe(Vec3 targetPos) {
        Level level = this.mob.level();
        BlockPos basePos = BlockPos.containing(targetPos.x, this.mob.getY() + 0.1, targetPos.z);

        // Ищем твёрдую опору на уровне пола или максимум на 2 блока ниже (безопасный спуск)
        for (int drop = 1; drop <= 3; drop++) {
            BlockPos checkPos = basePos.below(drop);
            BlockState state = level.getBlockState(checkPos);

            if (state.getFluidState().is(FluidTags.LAVA)) {
                return false;
            }
            if (!state.getCollisionShape(level, checkPos).isEmpty()) {
                return true;
            }
        }
        return false; // Слишком глубокий обрыв
    }

    /**
     * Проверяет, нужно ли подпрыгнуть на препятствие высотой в 1 блок.
     */
    private boolean shouldJumpOverObstacle(Vec3 targetPos) {
        if (!this.mob.onGround()) {
            return false;
        }
        Level level = this.mob.level();
        BlockPos footPos = BlockPos.containing(targetPos.x, this.mob.getY() + 0.2, targetPos.z);
        BlockPos headPos = footPos.above();
        BlockPos aboveHeadPos = footPos.above(2);

        boolean blockedAtFeet = !level.getBlockState(footPos).getCollisionShape(level, footPos).isEmpty();
        boolean clearAtHead = level.getBlockState(headPos).getCollisionShape(level, headPos).isEmpty();
        boolean clearAboveHead = level.getBlockState(aboveHeadPos).getCollisionShape(level, aboveHeadPos).isEmpty();

        return blockedAtFeet && clearAtHead && clearAboveHead;
    }
}
