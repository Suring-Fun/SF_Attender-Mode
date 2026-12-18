package com.suring_fun.attender.entity.attender;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.SmoothSwimmingMoveControl;

/**
 * A specialized {@link SmoothSwimmingMoveControl} that overrides the default deceleration logic.
 * <p>
 * Unlike the vanilla implementation which stops movement when the distance to the target is less than 2.0 blocks,
 * this controller maintains full swimming thrust until the mob reaches a configurable {@code stopDistanceBlocks}.
 * This ensures aquatic mobs do not stall prematurely just outside the intended melee or detonation range.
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
     * @param mob The {@link Mob} entity controlled by this move controller.
     * @param maxTurnX The maximum pitch angle (in degrees) the mob can tilt up or down.
     * @param maxTurnY The maximum yaw angle (in degrees) the mob can turn per tick.
     * @param inWaterSpeedModifier The speed multiplier applied when the mob is submerged in water.
     * @param outsideWaterSpeedModifier The speed multiplier applied when the mob is out of water.
     * @param applyGravity Whether vanilla underwater gravity should be applied by the base controller.
     * @param stopDistanceBlocks The distance (in blocks) from the target coordinate at which forward thrust stops.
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
        // Pre-calculate the squared stop distance for efficient comparison against squared distances.
        this.stopDistanceSqr = stopDistanceBlocks * stopDistanceBlocks;
    }

    /**
     * Updates the mob's rotation, pitch, and directional movement impulses every game tick.
     * <p>
     * This method handles movement logic for both pathfinding navigation and direct target setting,
     * ensuring the mob continues to move until it reaches the configured stop distance squared.
     */
    @Override
    public void tick() {
        // Only execute movement logic if the current operation is to move to a target.
        if (this.operation == Operation.MOVE_TO) {
            double dx = this.wantedX - this.mob.getX();
            double dy = this.wantedY - this.mob.getY();
            double dz = this.wantedZ - this.mob.getZ();
            double distSqr = dx * dx + dy * dy + dz * dz;

            // Check if the mob has entered the configured arrival radius.
            if (distSqr < this.stopDistanceSqr) {
                // Stop forward propulsion and set rotation to face the target.
                this.operation = Operation.WAIT;
                this.mob.setZza(0.0F);
                this.mob.setYya(0.0F);
                return;
            }

            // Smoothly interpolate the mob's horizontal yaw toward the target coordinate.
            // Convert radians to degrees and adjust by -90.0F to align with Minecraft's rotation system.
            float targetYaw = (float) (Mth.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0F;
            this.mob.setYRot(this.rotlerp(this.mob.getYRot(), targetYaw, (float) this.maxTurnY));
            this.mob.yBodyRot = this.mob.getYRot();
            this.mob.yHeadRot = this.mob.getYRot();

            // Calculate base movement speed derived from the mob's movement attribute and current speed modifier.
            float baseSpeed = (float) (this.speedModifier * this.mob.getAttributeValue(Attributes.MOVEMENT_SPEED));

            if (this.mob.isInWater()) {
                // Apply the specialized speed multiplier for aquatic movement.
                this.mob.setSpeed(baseSpeed * this.inWaterSpeedModifier);

                // Calculate and clamp the vertical pitch angle toward the target's Y elevation.
                double horizontalDist = Math.sqrt(dx * dx + dz * dz);
                if (Math.abs(dy) > 1.0E-5 || Math.abs(horizontalDist) > 1.0E-5) {
                    // Calculate the required pitch angle to aim at the target's vertical position.
                    float targetPitch = -((float) (Mth.atan2(dy, horizontalDist) * (180.0 / Math.PI)));
                    // Clamp the pitch within the allowed limits defined by maxTurnX.
                    targetPitch = Mth.clamp(Mth.wrapDegrees(targetPitch), (float) (-this.maxTurnX), (float) this.maxTurnX);
                    // Smoothly interpolate the mob's vertical rotation (pitch).
                    this.mob.setXRot(this.rotlerp(this.mob.getXRot(), targetPitch, 5.0F));
                }

                // Decompose the base speed into forward (zza) and vertical (yya) thrust vectors based on the current pitch.
                float cosPitch = Mth.cos(this.mob.getXRot() * (float) (Math.PI / 180.0));
                float sinPitch = Mth.sin(this.mob.getXRot() * (float) (Math.PI / 180.0));
                this.mob.zza = cosPitch * baseSpeed;
                this.mob.yya = -sinPitch * baseSpeed;
            } else {
                // Apply reduced speed modifier when the mob is outside of water (e.g., on land or in air).
                this.mob.setSpeed(baseSpeed * this.outsideWaterSpeedModifier);
            }
        } else {
            // If the operation is not MOVE_TO (e.g., Operation.WAIT), zero out all movement velocities.
            this.mob.setSpeed(0.0F);
            this.mob.setXxa(0.0F);
            this.mob.setYya(0.0F);
            this.mob.setZza(0.0F);
        }
    }
}
