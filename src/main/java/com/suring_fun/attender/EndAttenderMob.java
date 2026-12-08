package com.suring_fun.attender;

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

public class EndAttenderMob extends AttenderMob {

    public static final BiPredicate<Level, BlockPos> END_OBJECT_PREDICATE = (level, pos) -> {
        BlockState state = level.getBlockState(pos);
        return state.is(Blocks.CHORUS_FLOWER)
                || state.is(Blocks.CHORUS_PLANT)
                || state.is(Blocks.PURPUR_BLOCK);
    };

    private int teleportCooldown = 0;

    public EndAttenderMob(EntityType<? extends AttenderMob> type, Level level) {
        super(type, level);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        if (!this.isSaddled()) {
            this.goalSelector.addGoal(2, new CuriosityToObjectGoal(this, END_OBJECT_PREDICATE, false));
        }
    }
    @Override
    protected void addCuriosityGoals() {
        this.goalSelector.addGoal(2, new CuriosityToObjectGoal(this, CuriosityToObjectGoal.DOOR_PREDICATE));
        this.goalSelector.addGoal(2, new CuriosityToObjectGoal(this, END_OBJECT_PREDICATE));
        this.goalSelector.addGoal(1, new ConsumeBlockToMultiplyGoal(this, END_OBJECT_PREDICATE));
    }

    @Override
    protected float getRiddenSpeedMultiplier() {
        return this.isBaby() ? 0.30f : 0.45f; // End Attenders are the fastest flying mounts!
    }

    @Override
    protected void awardKillLoot(ServerLevel level, boolean wasBaby) {
        if (this.lastHurtByPlayerMemoryTime > 0) {
            ExperienceOrb.award(level, this.position(), wasBaby ? 12 : 5);

            if (wasBaby || level.getRandom().nextFloat() < 0.6f) {
                level.addFreshEntity(new ItemEntity(level, this.getX(), this.getY(), this.getZ(),
                        new ItemStack(Items.ENDER_PEARL, 1)));
            }
            if (!wasBaby) {
                level.addFreshEntity(new ItemEntity(level, this.getX(), this.getY(), this.getZ(),
                        new ItemStack(Items.CHORUS_FRUIT, 1 + level.getRandom().nextInt(2))));
            }
        }
    }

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
            Vec3 behindTarget = target.position().subtract(target.getLookAngle().scale(2.0)).add(0.0, 0.5, 0.0);
            if (level.noCollision(this, this.getBoundingBox().move(behindTarget.subtract(this.position())))) {
                this.blinkTo(level, behindTarget.x, behindTarget.y, behindTarget.z);
            }
        }
    }

    private void blinkTo(ServerLevel level, double x, double y, double z) {
        level.sendParticles(ParticleTypes.PORTAL, this.getX(), this.getY() + 0.5, this.getZ(), 16, 0.3, 0.3, 0.3, 0.1);
        level.playSound(null, this.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1.0f, 1.1f);
        this.teleportTo(x, y, z);
        level.sendParticles(ParticleTypes.PORTAL, x, y + 0.5, z, 16, 0.3, 0.3, 0.3, 0.1);
        level.playSound(null, this.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1.0f, 1.1f);
        this.teleportCooldown = 60;
    }
}
