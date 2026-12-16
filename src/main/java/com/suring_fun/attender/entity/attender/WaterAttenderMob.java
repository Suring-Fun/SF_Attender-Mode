package com.suring_fun.attender.entity.attender;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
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
 * A mob entity that is designed to swim or interact with water-based
 * structures.
 */
public class WaterAttenderMob extends AttenderMob {

    /**
     * Predicate to check if a given BlockPos is occupied by a sea object relevant
     * to water attenders.
     * This includes sea lanterns, wet sponges, prisms, and prismine bricks.
     *
     * @param level The level context.
     * @param pos   The block position to check.
     * @return true if the block state matches any of the specified sea block types,
     *         false otherwise.
     */
    public static final BiPredicate<Level, BlockPos> SEA_OBJECT_PREDICATE = (level, pos) -> {
        BlockState state = level.getBlockState(pos);
        return state.is(Blocks.SEA_LANTERN)
                || state.is(Blocks.WET_SPONGE)
                || state.is(Blocks.PRISMARINE)
                || state.is(Blocks.PRISMARINE_BRICKS);
    };

    private int dryAirTicks = 0;

    /**
     * Constructs a new WaterAttenderMob.
     *
     * @param type  The entity type this mob will use.
     * @param level The level context where the entity will be spawned.
     */
    public WaterAttenderMob(EntityType<? extends AttenderMob> type, Level level) {
        super(type, level);
        this.moveControl = new DirectSwimmingMoveControl(
                this,
                85, // maxTurnX: fast pitch up/down for diving and rising
                85, // maxTurnY: responsive yaw turning
                0.15f, // inWaterSpeedModifier: strong 3D thrust on X, Y, and Z
                0.05f, // outsideWaterSpeedModifier: sluggish out of water
                false, // applyGravity: false = neutral 3D underwater buoyancy (no constant sinking!)
                0.0
        );
        this.setPathfindingMalus(PathType.WATER, 0.0f);
    }

    /**
     * Adds curiosity goals to the mob's goal selector.
     * This sets up goals to interact with sea objects and consume blocks.
     */
    @Override
    protected void addCuriosityGoals() {
        this.goalSelector.addGoal(2,
                new CuriosityToObjectGoal(this, CuriosityToObjectGoal.DOOR_PREDICATE).setModifier(3.5));
        this.goalSelector.addGoal(2, new CuriosityToObjectGoal(this, SEA_OBJECT_PREDICATE).setModifier(3.5));
        this.goalSelector.addGoal(1, new ConsumeBlockToMultiplyOrGrowGoal(this, SEA_OBJECT_PREDICATE));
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
        // Fast underwater submarine mount, sluggish out of water
        if (this.isInWater()) {
            return this.isBaby() ? 0.14f : 0.16f;
        }
        return 0.12f;
    }

    /**
     * Handles the explosion effect when the mob detonates.
     * This implements a depth-charge explosion that damages entities and launches
     * water geysers
     * without destroying the ocean floor blocks.
     *
     * @param level  The server level context.
     * @param radius The radius of the explosion.
     */
    @Override
    protected void detonate(ServerLevel level, float radius) {
        // Depth-charge explosion: damages entities & launches water geysers without
        // destroying ocean floor blocks
        level.explode(
                this,
                this.getX(),
                this.getY(),
                this.getZ(),
                radius,
                Level.ExplosionInteraction.NONE);
        level.sendParticles(ParticleTypes.BUBBLE_COLUMN_UP, this.getX(), this.getY(), this.getZ(), 35, 1.5, 1.5, 1.5,
                0.2);
    }

    /**
     * Awards loot when the mob is killed.
     * This logic handles awarding experience orbs and spawning item entities
     * (shards, crystals, or a nautilus shell).
     *
     * @param level   The server level context.
     * @param wasBaby Indicates whether the mob was a baby entity.
     */
    @Override
    protected void awardKillLoot(ServerLevel level, boolean wasBaby) {
        if (this.lastHurtByPlayerMemoryTime > 0) {
            ExperienceOrb.award(level, this.position(), wasBaby ? 12 : 5);

            int shards = wasBaby ? 1 : 2 + level.getRandom().nextInt(3);
            level.addFreshEntity(new ItemEntity(level, this.getX(), this.getY(), this.getZ(),
                    new ItemStack(Items.PRISMARINE_SHARD, shards)));

            if (!wasBaby) {
                int crystals = 1 + level.getRandom().nextInt(2);
                level.addFreshEntity(new ItemEntity(level, this.getX(), this.getY(), this.getZ(),
                        new ItemStack(Items.PRISMARINE_CRYSTALS, crystals)));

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
        // Suffocate ("drown in air") if stranded out of water and rain for > 10
        // seconds!
        if (this.isInWater() || this.isInWaterOrRain()) {
            this.dryAirTicks = 0;
        } else if (!this.isDyingBrick()) {
            this.dryAirTicks++;
            if (this.dryAirTicks > 200 && this.dryAirTicks % 20 == 0) {
                this.hurtServer(level, this.damageSources().dryOut(), 2.0f);
            }
        }

        if (this.isInWater()) {
            // Bubble trail underwater
            if (level.getRandom().nextInt(3) == 0) {
                level.sendParticles(ParticleTypes.BUBBLE, this.getX(), this.getY() + 0.4, this.getZ(), 2, 0.25, 0.25,
                        0.25, 0.05);
            }
        } else if (!this.isSaddled() && !this.isDyingBrick()) {
            // Stranded on land: gently sinks toward water
            this.setDeltaMovement(this.getDeltaMovement().add(0.0, -0.04, 0.0));
        }
    }

    /**
     * Creates the navigation path used for movement.
     *
     * @param level The level context.
     * @return The created PathNavigation instance.
     */
    @Override
    protected PathNavigation createNavigation(Level level) {
        return new WaterBoundPathNavigation(this, level);
    }

    /**
     * Adds wandering goals to the mob's goal selector.
     * This adds a goal for random swimming behavior.
     */
    @Override
    protected void addWanderingGoal() {
        this.goalSelector.addGoal(5, new RandomSwimmingGoal(this, 10.0, 10));
    }

    /**
     * Checks if the mob can fly in the air.
     *
     * @return true if the mob can fly, false otherwise.
     */
    @Override
    protected boolean canFlyInAir() {
        return false;
    }

    /**
     * Adds calm wandering goals to the mob's goal selector.
     * This method is intentionally left empty.
     */
    @Override
    protected void addWanderingCalmGoal() {
        // Keep it empty.
    }

    /**
     * Checks if the mob can breathe underwater.
     *
     * @return true if the mob can breathe underwater, false otherwise.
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
     * Checks if mob can eat it to multiply or grow up.
     *
     * @param stack item that is offered.
     * @return true if it can be eaten.
     */
    public boolean isConsumableByMob(ItemStack stack) {
        return stack.is(Items.GUNPOWDER) ||
                stack.is(Items.PRISMARINE_SHARD) ||
                stack.is(Items.PRISMARINE_CRYSTALS) ||
                stack.is(Items.NAUTILUS_SHELL);
    }

    /**    (non-Javadoc)
     * 
     * @see net.minecraft.world.entity.PathfinderMob#getWalkTargetValue(net.minecraft.core.BlockPos, net.minecraft.world.level.LevelReader)
     */
    @Override
    public float getWalkTargetValue(BlockPos pos, LevelReader level) {
        // Make water attractive.
        return level.getFluidState(pos).is(FluidTags.WATER) ? 10.0F : super.getWalkTargetValue(pos, level);
    }
}
