package com.suring_fun.attender.entity.attender;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.SmoothSwimmingMoveControl;

/**
 * A specialized {@link SmoothSwimmingMoveControl} with a configurable arrival/braking distance threshold.
 * <p>
 * Unlike vanilla {@code SmoothSwimmingMoveControl}, which hardcodes a 2.0-block ({@code 4.0} squared)
 * deceleration cutoff around the target position, this controller maintains full swimming thrust
 * until the mob reaches {@code stopDistanceBlocks}, preventing aquatic mobs from stalling just outside
 * melee or detonation range.
 */
public class DirectSwimmingMoveControl extends SmoothSwimmingMoveControl {
    private final int maxTurnX;
    private final int maxTurnY;
    private final float inWaterSpeedModifier;
    private final float outsideWaterSpeedModifier;
    private final double stopDistanceSqr;

    /**
     * Constructs a new DirectSwimmingMoveControl.
     *
     * @param mob                       The {@link Mob} entity controlled by this move controller.
     * @param maxTurnX                  The maximum pitch angle (in degrees) the mob can tilt up or down.
     * @param maxTurnY                  The maximum yaw angle (in degrees) the mob can turn per tick.
     * @param inWaterSpeedModifier      The speed multiplier applied when the mob is submerged in water.
     * @param outsideWaterSpeedModifier The speed multiplier applied when the mob is out of water.
     * @param applyGravity              Whether vanilla underwater gravity should be applied by the base controller.
     * @param stopDistanceBlocks        The distance (in blocks) from the target coordinate at which forward thrust stops.
     */
    public DirectSwimmingMoveControl(
            Mob mob,
            int maxTurnX,
            int maxTurnY,
            float inWaterSpeedModifier,
            float outsideWaterSpeedModifier,
            boolean applyGravity,
            double stopDistanceBlocks
    ) {
        super(mob, maxTurnX, maxTurnY, inWaterSpeedModifier, outsideWaterSpeedModifier, applyGravity);
        this.maxTurnX = maxTurnX;
        this.maxTurnY = maxTurnY;
        this.inWaterSpeedModifier = inWaterSpeedModifier;
        this.outsideWaterSpeedModifier = outsideWaterSpeedModifier;
        this.stopDistanceSqr = stopDistanceBlocks * stopDistanceBlocks;
    }

    /**
     * Updates the mob's rotation, pitch, and directional movement impulses every game tick.
     * <p>
     * Supports both path-based navigation and direct {@link #setWantedPosition(double, double, double, double)}
     * calls without prematurely braking before reaching {@code stopDistanceSqr}.
     */
    @Override
    public void tick() {
        // Proceed whenever a movement target is active (via navigation or direct setWantedPosition).
        if (this.operation == Operation.MOVE_TO) {
            double dx = this.wantedX - this.mob.getX();
            double dy = this.wantedY - this.mob.getY();
            double dz = this.wantedZ - this.mob.getZ();
            double distSqr = dx * dx + dy * dy + dz * dz;

            // Stop forward propulsion once the mob enters the configured arrival radius.
            if (distSqr < this.stopDistanceSqr) {
                this.operation = Operation.WAIT;
                this.mob.setZza(0.0F);
                this.mob.setYya(0.0F);
                return;
            }

            // Smoothly interpolate the mob's horizontal yaw toward the target coordinate.
            float targetYaw = (float) (Mth.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0F;
            this.mob.setYRot(this.rotlerp(this.mob.getYRot(), targetYaw, (float) this.maxTurnY));
            this.mob.yBodyRot = this.mob.getYRot();
            this.mob.yHeadRot = this.mob.getYRot();

            // Calculate base movement speed from the mob's MOVEMENT_SPEED attribute and goal modifier.
            float baseSpeed = (float) (this.speedModifier * this.mob.getAttributeValue(Attributes.MOVEMENT_SPEED));

            if (this.mob.isInWater()) {
                // Apply the underwater speed multiplier.
                this.mob.setSpeed(baseSpeed * this.inWaterSpeedModifier);

                // Calculate and clamp the vertical pitch angle toward the target's Y elevation.
                double horizontalDist = Math.sqrt(dx * dx + dz * dz);
                if (Math.abs(dy) > 1.0E-5 || Math.abs(horizontalDist) > 1.0E-5) {
                    float targetPitch = -((float) (Mth.atan2(dy, horizontalDist) * (180.0 / Math.PI)));
                    targetPitch = Mth.clamp(Mth.wrapDegrees(targetPitch), (float) (-this.maxTurnX), (float) this.maxTurnX);
                    this.mob.setXRot(this.rotlerp(this.mob.getXRot(), targetPitch, 5.0F));
                }

                // Decompose speed into forward (zza) and vertical (yya) thrust vectors based on current pitch.
                float cosPitch = Mth.cos(this.mob.getXRot() * (float) (Math.PI / 180.0));
                float sinPitch = Mth.sin(this.mob.getXRot() * (float) (Math.PI / 180.0));
                this.mob.zza = cosPitch * baseSpeed;
                this.mob.yya = -sinPitch * baseSpeed;
            } else {
                // Apply reduced ground/air speed when stranded outside of water.
                this.mob.setSpeed(baseSpeed * this.outsideWaterSpeedModifier);
            }
        } else {
            // Zero out all movement velocities when idle (Operation.WAIT).
            this.mob.setSpeed(0.0F);
            this.mob.setXxa(0.0F);
            this.mob.setYya(0.0F);
            this.mob.setZza(0.0F);
        }
    }
}
