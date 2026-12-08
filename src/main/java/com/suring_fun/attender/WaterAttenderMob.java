package com.suring_fun.attender;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.ai.control.SmoothSwimmingMoveControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.RandomSwimmingGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.Random;
import java.util.function.BiPredicate;

public class WaterAttenderMob extends AttenderMob {

    public static final BiPredicate<Level, BlockPos> SEA_OBJECT_PREDICATE = (level, pos) -> {
        BlockState state = level.getBlockState(pos);
        return state.is(Blocks.SEA_LANTERN)
                || state.is(Blocks.WET_SPONGE)
                || state.is(Blocks.PRISMARINE) || state.is(Blocks.PRISMARINE_BRICKS);
    };

    private int bubbleCooldown = 0;

    public WaterAttenderMob(EntityType<? extends AttenderMob> type, Level level) {
        super(type, level);
        this.moveControl = this.moveControl = new SmoothSwimmingMoveControl(
                this,
                85, // maxTurnX: fast pitch up/down for diving and rising
                85, // maxTurnY: responsive yaw turning
                0.15f, // inWaterSpeedModifier: strong 3D thrust on X, Y, and Z
                0.05f, // outsideWaterSpeedModifier: sluggish out of water
                false // applyGravity: false = neutral 3D underwater buoyancy (no constant sinking!)
        );
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
    }

    @Override
    protected void addCuriosityGoals() {
        this.goalSelector.addGoal(2,
                new CuriosityToObjectGoal(this, CuriosityToObjectGoal.DOOR_PREDICATE).setModifier(3.5));
        this.goalSelector.addGoal(2, new CuriosityToObjectGoal(this, SEA_OBJECT_PREDICATE).setModifier(3.5));
        this.goalSelector.addGoal(1, new ConsumeBlockToMultiplyGoal(this, SEA_OBJECT_PREDICATE));
    }

    @Override
    protected float getRiddenSpeedMultiplier() {
        // Fast underwater submarine mount, sluggish out of water
        if (this.isInWater()) {
            return this.isBaby() ? 0.14f : 0.16f;
        }
        return 0.12f;
    }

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

    private int dryAirTicks = 0;

    @Override
    protected double getChaseSpeedModifier() {
        return 3.0;
    }

    @Override
    protected void onAttenderTick(ServerLevel level) {
        if (this.bubbleCooldown > 0) {
            this.bubbleCooldown--;
        }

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
            // 1. Bubble trail underwater
            if (level.getRandom().nextInt(3) == 0) {
                level.sendParticles(ParticleTypes.BUBBLE, this.getX(), this.getY() + 0.4, this.getZ(), 2, 0.25, 0.25,
                        0.25, 0.05);
            }
        } else if (!this.isSaddled() && !this.isDyingBrick()) {
            // Stranded on land: gently sinks toward water
            this.setDeltaMovement(this.getDeltaMovement().add(0.0, -0.04, 0.0));
        }
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation(this, level);
    }

    @Override
    protected void addWanderingGoal() {
        this.goalSelector.addGoal(5, new RandomSwimmingGoal(this, 1.0, 15));
    }

    @Override
    protected boolean canFlyInAir() {
        return false;
    }

    @Override
    protected void addWanderingCalmGoal() {
        // Keep it empty.
    }

    @Override
    public boolean canBreatheUnderwater() {
        return true;
    }

    @Override
    public boolean checkSpawnObstruction(net.minecraft.world.level.LevelReader level) {
        return level.isUnobstructed(this);
    }

}