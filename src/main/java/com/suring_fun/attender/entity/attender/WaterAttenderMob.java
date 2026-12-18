package com.suring_fun.attender.entity.attender;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.control.SmoothSwimmingMoveControl;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation;
import net.minecraft.world.entity.ai.util.AirAndWaterRandomPos;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;

import java.util.function.BiPredicate;

/**
 * Represents a Water Attender Mob, designed to navigate and interact with aquatic environments.
 * This mob behaves like a flying entity but is specialized for underwater movement and interaction with sea-themed blocks.
 */
public class WaterAttenderMob extends AttenderMob {

    /**
     * Predicate used to identify sea-related blocks that Water Attenders are interested in consuming or interacting with.
     * This includes Sea Lantern, Wet Sponge, Prismarine, and Prismarine Bricks.
     *
     * @param level The level context.
     * @param pos   The block position to check.
     * @return true if the block state matches any of the specified sea block types, false otherwise.
     */
    public static final BiPredicate<Level, BlockPos> SEA_OBJECT_PREDICATE = (level, pos) -> {
        BlockState state = level.getBlockState(pos);
        return state.is(Blocks.SEA_LANTERN)
                || state.is(Blocks.WET_SPONGE)
                || state.is(Blocks.PRISMARINE)
                || state.is(Blocks.PRISMARINE_BRICKS);
    };

    /**
     * Overrides the curiosity goal setup to include specific goals for interacting with sea objects
     * and consuming blocks to trigger growth or multiplication.
     */
    @Override
    protected void addCuriosityGoals() {
        this.goalSelector.addGoal(2,
                new CuriosityToObjectGoal(this, CuriosityToObjectGoal.DOOR_PREDICATE).setModifier(3.5));
        this.goalSelector.addGoal(2, new CuriosityToObjectGoal(this, SEA_OBJECT_PREDICATE).setModifier(3.5));
        this.goalSelector.addGoal(1, new ConsumeBlockToMultiplyOrGrowGoal(this, SEA_OBJECT_PREDICATE));
        this.goalSelector.addGoal(1, new FlyingOpenDoorGoal(this));
    }

    /**
     * Constructs a new WaterAttenderMob.
     *
     * @param type  The entity type this mob will use.
     * @param level The level context where the entity will be spawned.
     */
    public WaterAttenderMob(EntityType<? extends AttenderMob> type, Level level) {
        super(type, level);
        // Set movement control to FlyingMoveControl, allowing for aerial movement simulation.
        this.moveControl = new FlyingMoveControl<WaterAttenderMob>(this, 20, false);
        // Set pathfinding penalty for water to zero, allowing smooth movement through water.
        this.setPathfindingMalus(PathType.WATER, 0.0f);
    }

    /**
     * Determines the speed multiplier for the mob's movement.
     * This handles different movement speeds based on whether the mob is
     * underwater.
     *
     * @return A float representing the speed multiplier.
     */
    @Override
    protected float getRiddenSpeedMultiplier() {
        // When submerged, the mob moves faster relative to its base speed.
        if (this.isInWater()) {
            // Baby Water Attenders move slower while submerged than adults.
            return this.isBaby() ? 0.14f : 0.16f;
        }
        // Slower movement when out of water.
        return 0.12f;
    }

    /**
     * Handles the explosion effect when the mob detonates.
     * This implements a depth-charge explosion that damages entities and creates water geysers
     * without destroying the underlying terrain blocks.
     *
     * @param level  The server level context.
     * @param radius The radius of the explosion.
     */
    @Override
    protected void detonate(ServerLevel level, float radius) {
        // Execute a depth-charge explosion: damages entities and simulates water geysers
        // without breaking terrain blocks.
        level.explode(
                this,
                getExplosionDamageSource(level),
                null,
                this.getX(),
                this.getY(),
                this.getZ(),
                radius,
                false,
                Level.ExplosionInteraction.NONE);
        // Emit bubbles upwards to simulate the depth charge effect.
        level.sendParticles(ParticleTypes.BUBBLE_COLUMN_UP, this.getX(), this.getY(), this.getZ(), 35, 1.5, 1.5, 1.5,
                0.2);
    }

    /**
     * Awards loot when the mob is killed.
     * This logic handles awarding experience orbs and spawning item entities
     * (Prismarine Shards, Crystals, or a Nautilus Shell).
     *
     * @param level   The server level context.
     * @param wasBaby Indicates whether the mob was a baby entity.
     */
    @Override
    protected void awardKillLoot(ServerLevel level, boolean wasBaby) {
        if (this.lastHurtByPlayerMemoryTime > 0) {
            // Award experience based on whether the mob was a baby.
            ExperienceOrb.award(level, this.position(), wasBaby ? 12 : 5);

            // Baby loot: Spawn a variable number of Prismarine Shards.
            int shards = wasBaby ? 1 : 2 + level.getRandom().nextInt(3);
            level.addFreshEntity(new ItemEntity(level, this.getX(), this.getY(), this.getZ(),
                    new ItemStack(Items.PRISMARINE_SHARD, shards)));

            if (!wasBaby) {
                // Adult loot: Spawn Prismarine Crystals.
                int crystals = 1 + level.getRandom().nextInt(2);
                level.addFreshEntity(new ItemEntity(level, this.getX(), this.getY(), this.getZ(),
                        new ItemStack(Items.PRISMARINE_CRYSTALS, crystals)));

                // 10% chance to drop a rare Nautilus Shell.
                if (level.getRandom().nextFloat() < 0.10f) {
                    level.addFreshEntity(new ItemEntity(level, this.getX(), this.getY(), this.getZ(),
                            new ItemStack(Items.NAUTILUS_SHELL, 1)));
                }
            }
        }
    }

    /**
     * Gets the chase speed modifier for the mob.
     *
     * @return The chase speed modifier.
     */
    @Override
    protected double getChaseSpeedModifier() {
        return 3.0;
    }

    /**
     * Handles the main logic tick for the mob, managing its state, movement, and
     * environmental interactions.
     * This includes handling suffocation checks, bubble particle emission, and
     * sinking behavior.
     *
     * @param level The server level context.
     */
    @Override
    protected void onAttenderTick(ServerLevel level) {
        blowBubbles(level);
    }

    /**
     * Emits bubble particles if the mob is currently submerged in water.
     *
     * @param level The server level context.
     */
    protected void blowBubbles(ServerLevel level) {
        if (this.isInWater()) {
            // Randomly emit bubbles to simulate movement through water.
            if (level.getRandom().nextInt(3) == 0) {
                level.sendParticles(ParticleTypes.BUBBLE, this.getX(), this.getY() + 0.4, this.getZ(), 2, 0.25, 0.25,
                        0.25, 0.05);
            }
        }
    }

    /**
     * Calculates the air supply delta based on the mob's current location.
     *
     * @return 4 if the mob is in water (providing air), -1 otherwise.
     */
    protected int getAirSupplyDelta() {
        if (isEyeInFluid(FluidTags.WATER)) {
            return 4;
        }
        return -1;
    }

    /**
     * Creates the navigation path used for movement.
     *
     * @param level The level context.
     * @return The created PathNavigation instance, specialized for water movement.
     */
    @Override
    protected PathNavigation createNavigation(Level level) {
        return new WaterBoundPathNavigation(this, level);
    }

    /**
     * Adds wandering goals to the mob's goal selector, enabling random swimming behavior.
     */
    @Override
    protected void addWanderingGoal() {
        this.goalSelector.addGoal(5, new RandomSwimmingGoal(this, 10.0, 10));
    }

    /**
     * Checks if the mob can fly in the air.
     *
     * @return false, as this mob is primarily designed for water movement.
     */
    @Override
    protected boolean canFlyInAir() {
        return false;
    }

    /**
     * Adds calm wandering goals to the mob's goal selector, allowing for less erratic movement.
     */
    @Override
    protected void addWanderingCalmGoal() {
        this.goalSelector.addGoal(5, new RandomSwimmingGoal(this, 5.0, 10));
    }

    /**
     * Checks if the mob can breathe underwater.
     *
     * @return true, as the mob is aquatic by nature.
     */
    @Override
    public boolean canBreatheUnderwater() {
        return true;
    }

    /**
     * Checks if the mob can spawn in the given location without obstruction.
     *
     * @param levelReader The level reader context.
     * @return true if the level is unobstructed for this entity.
     */
    @Override
    public boolean checkSpawnObstruction(LevelReader level) {
        return level.isUnobstructed(this);
    }

    /**
     * Checks if the mob can consume a given item stack to multiply or grow.
     *
     * @param stack item that is offered.
     * @return true if the item is consumable by the Water Attender Mob.
     */
    public boolean isConsumableByMob(ItemStack stack) {
        return stack.is(Items.GUNPOWDER) ||
                stack.is(Items.PRISMARINE_SHARD) ||
                stack.is(Items.PRISMARINE_CRYSTALS) ||
                stack.is(Items.NAUTILUS_SHELL);
    }

    /**
     * Determines the walk target value for pathfinding.
     * It prioritizes water blocks, giving them a high attraction value.
     *
     * @param pos The block position to check.
     * @param level The level reader context.
     * @return A float representing the attraction value, favoring water.
     */
    @Override
    public float getWalkTargetValue(BlockPos pos, LevelReader level) {
        // Make water attractive.
        return level.getFluidState(pos).is(FluidTags.WATER) ? 10.0F : super.getWalkTargetValue(pos, level);
    }
}
