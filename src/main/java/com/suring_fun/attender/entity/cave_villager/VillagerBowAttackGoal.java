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

/**
 * A Goal implementation for a Mob that uses a bow for ranged attacks.
 * This goal manages the logic for the mob to aim, move, and attack using a bow.
 *
 * @param <T> The type of Mob, which must extend both LivingEntity and RangedAttackMob.
 */
public class VillagerBowAttackGoal<T extends Mob & RangedAttackMob> extends Goal {
    // ==================== FIELDS ====================
    private final T mob;
    private final double speedModifier;
    private final int attackIntervalMin;
    private final float attackRadiusSqr;
    private int attackTime = -1;
    private int seeTime;
    private boolean strafingClockwise;
    private boolean strafingBackwards;
    private int strafingTime = -1;

    // ==================== METHODS ====================

    /**
     * Constructs a new VillagerBowAttackGoal.
     *
     * @param mob The Mob entity this goal is applied to.
     * @param speedModifier A multiplier for movement speed.
     * @param attackIntervalMin The minimum time between attacks.
     * @param attackRadius The radius for the attack detection.
     */
    public VillagerBowAttackGoal(T mob, double speedModifier, int attackIntervalMin, float attackRadius) {
        this.mob = mob;
        this.speedModifier = speedModifier;
        this.attackIntervalMin = attackIntervalMin;
        this.attackRadiusSqr = attackRadius * attackRadius;
        this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    /**
     * Checks if the mob is currently able to use the bow (i.e., has a target and is holding the bow).
     *
     * @return true if the mob can use the bow, false otherwise.
     */
    @Override
    public boolean canUse() {
        return this.mob.getTarget() != null && this.isHoldingBow();
    }

    /**
     * Checks if the mob is currently holding the Bow item.
     *
     * @return true if the mob is holding the Bow, false otherwise.
     */
    private boolean isHoldingBow() {
        return this.mob.isHolding(Items.BOW);
    }

    /**
     * Checks if the mob can continue to use the bow. This is true if it can use it now,
     * or if it is not done navigating and is holding the bow.
     *
     * @return true if the mob can continue using the bow, false otherwise.
     */
    @Override
    public boolean canContinueToUse() {
        return (this.canUse() || !this.mob.getNavigation().isDone()) && this.isHoldingBow();
    }

    /**
     * Initializes the goal by setting the mob to aggressive mode.
     */
    @Override
    public void start() {
        super.start();
        this.mob.setAggressive(true);
    }

    /**
     * Stops the goal, cleaning up state and stopping the mob from using the item.
     */
    @Override
    public void stop() {
        super.stop();
        this.mob.setAggressive(false);
        this.seeTime = 0;
        this.attackTime = -1;
        this.mob.stopUsingItem();
    }

    /**
     * Determines if this goal requires updates every game tick.
     *
     * @return true, as this goal needs constant updates.
     */
    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    /**
     * Executes the main logic for the goal every tick. This handles targeting, line-of-sight checks,
     * movement, and attack timing.
     */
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

            // Check for obstacles and breaks along the strafe direction
            Vec3 nextStep = getStrafeWorldOffset(forwardSpeed, strafeSpeed, 0.85);
            if (!isStepSafe(nextStep)) {
                // Try only lateral strafe without retreating forward/backward
                forwardSpeed = 0.0f;
                nextStep = getStrafeWorldOffset(0.0f, strafeSpeed, 0.85);
                if (!isStepSafe(nextStep)) {
                    // Stuck in a corner or break from all sides — stop and change direction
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
     * Converts local forward/strafe coordinates into world coordinates at a distance checkDist.
     *
     * @param forward The forward movement component.
     * @param strafe The lateral movement component.
     * @param checkDist The distance to calculate the offset.
     * @return A Vec3 representing the calculated world offset.
     */
    private Vec3 getStrafeWorldOffset(float forward, float strafe, double checkDist) {
        float yawRad = this.mob.getYRot() * Mth.DEG_TO_RAD;
        float sin = Mth.sin(yawRad);
        float cos = Mth.cos(yawRad);

        // In Minecraft: forward is along (-sin, cos), strafe (left +) is along (cos, sin)
        double dx = strafe * cos - forward * sin;
        double dz = forward * cos + strafe * sin;
        double len = Math.sqrt(dx * dx + dz * dz);

        if (len < 1.0E-4) {
            return this.mob.position();
        }
        return this.mob.position().add((dx / len) * checkDist, 0.0, (dz / len) * checkDist);
    }

    /**
     * Checks if there is a break or lava deeper than 2 blocks in front of the mob.
     *
     * @param targetPos The world position to check.
     * @return true if the path is safe (no deep breaks or lava), false otherwise.
     */
    private boolean isStepSafe(Vec3 targetPos) {
        Level level = this.mob.level();
        BlockPos basePos = BlockPos.containing(targetPos.x, this.mob.getY() + 0.1, targetPos.z);

        // Search for solid support on the floor level or maximum 2 blocks below (safe descent)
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
        return false; // Too deep a break
    }

    /**
     * Checks if the mob should jump over an obstacle of height 1 block.
     *
     * @param targetPos The position of the obstacle to check.
     * @return true if the mob should jump, false otherwise.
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
