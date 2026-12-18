package com.suring_fun.attender.entity.attender;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.function.BiPredicate;

/**
 * A specialized version of AttenderMob designed to interact with specific
 * end-game blocks (like Chorus Flower or Chorus Plant) for its curiosity goals.
 * This mob is characterized by its fast flight and ability to teleport behind targets.
 */
public class EndAttenderMob extends AttenderMob {

    // ==================== FIELDS ====================
    /**
     * Predicate to check if a given block position contains an object that triggers
     * the End Attender's curiosity goals.
     * This predicate checks for Chorus Flower, Chorus Plant, or Purpur Block.
     */
    public static final BiPredicate<Level, BlockPos> END_OBJECT_PREDICATE = (level, pos) -> {
        BlockState state = level.getBlockState(pos);
        return state.is(Blocks.CHORUS_FLOWER)
                || state.is(Blocks.CHORUS_PLANT)
                || state.is(Blocks.PURPUR_BLOCK);
    };

    /**
     * Internal counter tracking the cooldown for the teleport mechanic.
     */
    private int teleportCooldown = 0;

    // ==================== METHODS ====================

    /**
     * Constructs an EndAttenderMob.
     *
     * @param type  The entity type this mob will use.
     * @param level The level where the entity will spawn.
     */
    public EndAttenderMob(EntityType<? extends AttenderMob> type, Level level) {
        super(type, level);
    }

    /**
     * Overrides the method to configure the curiosity goals for this mob.
     * This sets up goals to interact with doors, end-game objects, and consume
     * blocks.
     */
    @Override
    protected void addCuriosityGoals() {
        // Add a goal to interact with doors.
        this.goalSelector.addGoal(2, new CuriosityToObjectGoal(this, CuriosityToObjectGoal.DOOR_PREDICATE));
        // Add a goal to interact with end-game objects defined by END_OBJECT_PREDICATE.
        this.goalSelector.addGoal(2, new CuriosityToObjectGoal(this, END_OBJECT_PREDICATE));
        // Add a goal to consume a block if the block matches the end-game criteria.
        this.goalSelector.addGoal(1, new ConsumeBlockToMultiplyOrGrowGoal(this, END_OBJECT_PREDICATE));
        this.goalSelector.addGoal(1, new FlyingOpenDoorGoal(this));
    }

    /**
     * Determines the speed multiplier when the mob is ridden.
     *
     * @return The speed multiplier, 0.30f if the mob is a baby, otherwise 0.45f.
     */
    @Override
    protected float getRiddenSpeedMultiplier() {
        // End Attenders are the fastest flying mounts!
        return this.isBaby() ? 0.30f : 0.45f;
    }

    /**
     * Awards loot when the mob is killed.
     * This method handles awarding Experience Orbs and item drops based on whether
     * the mob was a baby.
     *
     * @param level   The server level where loot should be added.
     * @param wasBaby Indicates whether the mob was a baby when killed.
     */
    @Override
    protected void awardKillLoot(ServerLevel level, boolean wasBaby) {
        if (this.lastHurtByPlayerMemoryTime > 0) {
            // Award experience orb based on the mob's position.
            ExperienceOrb.award(level, this.position(), wasBaby ? 12 : 5);

            if (wasBaby || level.getRandom().nextFloat() < 0.6f) {
                // Chance to drop an Ender Pearl if it was a baby or a random roll succeeds.
                level.addFreshEntity(new ItemEntity(level, this.getX(), this.getY(), this.getZ(),
                        new ItemStack(Items.ENDER_PEARL, 1)));
            }
            if (!wasBaby) {
                // Chance to drop a Chorus Fruit if it was not a baby.
                level.addFreshEntity(new ItemEntity(level, this.getX(), this.getY(), this.getZ(),
                        new ItemStack(Items.CHORUS_FRUIT, 1 + level.getRandom().nextInt(2))));
            }
        }
    }

    /**
     * Handles the logic executed every tick for the AttenderMob.
     * This includes managing teleport cooldown and handling particle effects and
     * blink mechanics.
     *
     * @param level The server level context.
     */
    @Override
    protected void onAttenderTick(ServerLevel level) {
        if (this.teleportCooldown > 0) {
            this.teleportCooldown--;
        }

        // 1. Portal particle trail
        if (level.getRandom().nextInt(3) == 0) {
            level.sendParticles(ParticleTypes.PORTAL, this.getX(), this.getY() + 0.4, this.getZ(), 2, 0.25, 0.25, 0.25,
                    0.05);
        }

        // 2. Blink-strike behind target right as fuse hits 10 ticks!
        LivingEntity target = this.getTarget();
        if (target != null && this.getSwellTicks() == 10 && this.teleportCooldown <= 0) {
            // Calculate position behind the target, slightly above them.
            Vec3 behindTarget = target.position().subtract(target.getLookAngle().scale(2.0)).add(0.0, 0.5, 0.0);
            // Check if the movement is valid (no collision) before attempting the blink.
            if (level.noCollision(this, this.getBoundingBox().move(behindTarget.subtract(this.position())))) {
                this.blinkTo(level, behindTarget.x, behindTarget.y, behindTarget.z);
            }
        }
    }

    /**
     * Executes the visual and movement effects for the teleport blink.
     *
     * @param level The server level context.
     * @param x     The target X coordinate for the blink.
     * @param y     The target Y coordinate for the blink.
     * @param z     The target Z coordinate for the blink.
     */
    private void blinkTo(ServerLevel level, double x, double y, double z) {
        // Send particles for the initial blink.
        level.sendParticles(ParticleTypes.PORTAL, this.getX(), this.getY() + 0.5, this.getZ(), 16, 0.3, 0.3, 0.3, 0.1);
        // Play a sound effect for the teleport.
        level.playSound(null, this.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1.0f, 1.1f);
        // Perform the actual teleport.
        this.teleportTo(x, y, z);
        // Send particles for the arrival at the destination.
        level.sendParticles(ParticleTypes.PORTAL, x, y + 0.5, z, 16, 0.3, 0.3, 0.3, 0.1);
        // Play the sound effect again for the arrival.
        level.playSound(null, this.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1.0f, 1.1f);
        // Reset the teleport cooldown.
        this.teleportCooldown = 60;
    }

    /**
     * Checks if mob can eat it to multiply or grow up.
     *
     * @param stack item that is offered.
     * @return true if it can be eaten.
     */
    public boolean isConsumableByMob(ItemStack stack) {
        return stack.is(Items.GUNPOWDER)
                || stack.is(Items.ENDER_PEARL)
                || stack.is(Items.CHORUS_FRUIT);
    }
}
