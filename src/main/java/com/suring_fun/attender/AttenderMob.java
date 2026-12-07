package com.suring_fun.attender;

import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomFlyingGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.skeleton.Skeleton;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;

public class AttenderMob extends PathfinderMob implements Enemy {

    public AttenderMob(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.moveControl = new FlyingMoveControl(this, 20, true);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new SwellAndExplodeGoal(this));
        this.goalSelector.addGoal(2, new FlyToTargetGoal(this, 1.3));
        this.goalSelector.addGoal(3, new WaterAvoidingRandomFlyingGoal(this, 1.0));
        this.goalSelector.addGoal(1, new FlyingOpenDoorGoal(this, true));
        this.targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(
                this,
                LivingEntity.class,
                false,
                (target, level) -> !(target instanceof AttenderMob)));

        this.goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 8.0f));
        this.goalSelector.addGoal(5, new RandomLookAroundGoal(this));

    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        FlyingPathNavigation navigation = new FlyingPathNavigation(this, level);
        navigation.setCanOpenDoors(true);
        navigation.setCanFloat(true);
        return navigation;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 5)
                .add(Attributes.FLYING_SPEED, 0.6)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.FOLLOW_RANGE, 32.0);
    }

    // Inside AttenderMob.java
    private static final EntityDataAccessor<Boolean> DATA_BABY_ID = SynchedEntityData.defineId(
            AttenderMob.class, EntityDataSerializers.BOOLEAN);

    @Override
    public boolean causeFallDamage(double fallDistance, float damageMultiplier, DamageSource damageSource) {
        return false;
    }

    @Override
    protected void checkFallDamage(double y, boolean onGround, BlockState state, BlockPos pos) {
        // Do nothing so fallDistance never builds up while flying
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_BABY_ID, false);
        builder.define(DATA_SWELL_TICKS, 0);
        builder.define(DATA_DYING_BRICK, false);
        builder.define(DATA_SADDLED, false);
    }

    @Override
    public boolean isBaby() {
        return this.getEntityData().get(DATA_BABY_ID);
    }

    private static final Identifier BABY_SPEED_MODIFIER_ID = Identifier.fromNamespaceAndPath("sf_attender_mode",
            "baby_speed_boost");
    private static final AttributeModifier BABY_SPEED_MODIFIER = new AttributeModifier(
            BABY_SPEED_MODIFIER_ID,
            0.5, // +50% faster (use 0.35 for +35% or 1.0 for 2x speed)
            AttributeModifier.Operation.ADD_MULTIPLIED_BASE);

    // Inside AttenderMob.java
    private int babyGrowTicks = 0;

    @Override
    public void setBaby(boolean baby) {
        this.getEntityData().set(DATA_BABY_ID, baby);
        this.refreshDimensions();
        if (baby && this.babyGrowTicks <= 0) {
            this.babyGrowTicks = 24000; // 20 minutes to grow into an adult
        } else if (!baby) {
            this.babyGrowTicks = 0;
        }

        if (this.level() != null && !this.level().isClientSide()) {
            AttributeInstance flyingSpeed = this.getAttribute(Attributes.FLYING_SPEED);
            AttributeInstance moveSpeed = this.getAttribute(Attributes.MOVEMENT_SPEED);

            if (flyingSpeed != null) {
                flyingSpeed.removeModifier(BABY_SPEED_MODIFIER_ID);
                if (baby) {
                    flyingSpeed.addTransientModifier(BABY_SPEED_MODIFIER);
                }
            }
            if (moveSpeed != null) {
                moveSpeed.removeModifier(BABY_SPEED_MODIFIER_ID);
                if (baby) {
                    moveSpeed.addTransientModifier(BABY_SPEED_MODIFIER);
                }
            }
        }
    }

    @Override
    public SpawnGroupData finalizeSpawn(
            ServerLevelAccessor level,
            DifficultyInstance difficulty,
            EntitySpawnReason reason,
            @Nullable SpawnGroupData spawnData) {

        // 15% chance to spawn as a fast baby Attender
        if (level.getRandom().nextFloat() < 0.15f) {
            this.setBaby(true);
        }

        return super.finalizeSpawn(level, difficulty, reason, spawnData);
    }

    // 1. Add synced data accessors for flashing & falling state
    private static final EntityDataAccessor<Integer> DATA_SWELL_TICKS = SynchedEntityData.defineId(
            AttenderMob.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_DYING_BRICK = SynchedEntityData.defineId(
            AttenderMob.class, EntityDataSerializers.BOOLEAN);

    private int dyingFuseTicks = 0;

    public int getSwellTicks() {
        return this.getEntityData().get(DATA_SWELL_TICKS);
    }

    public void setSwellTicks(int ticks) {
        this.getEntityData().set(DATA_SWELL_TICKS, ticks);
    }

    public boolean isDyingBrick() {
        return this.getEntityData().get(DATA_DYING_BRICK);
    }

    // Inside AttenderMob.java

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (this.isDyingBrick()) {
            return false;
        }

        boolean isLethal = (this.getHealth() - amount) <= 0.0f;
        float appliedDamage = isLethal ? Math.max(0.0f, this.getHealth() - 1.0f) : amount;

        boolean hurt = super.hurtServer(level, source, appliedDamage);

        // Propagate player kill credit through chain explosions!
        if (source.getEntity() instanceof AttenderMob sourceAttender && sourceAttender.lastHurtByPlayerMemoryTime > 0) {
            this.lastHurtByPlayer = sourceAttender.lastHurtByPlayer;
            this.lastHurtByPlayerMemoryTime = 100;
        }

        if (isLethal && !this.isDyingBrick()) {
            this.setHealth(1.0f);
            this.getEntityData().set(DATA_DYING_BRICK, true);
            this.dyingFuseTicks = 20;
            this.setTarget(null);
            this.getNavigation().stop();
            this.goalSelector.removeAllGoals(goal -> true);
            this.setNoGravity(false);
            this.playSound(SoundEvents.TNT_PRIMED, 1.0f, 1.0f);
            return true;
        }

        return hurt;
    }

    @Override
    public void tick() {
        super.tick();

        if (this.level() instanceof ServerLevel serverLevel && this.isDyingBrick()) {
            this.setDeltaMovement(this.getDeltaMovement().add(0.0, -0.08, 0.0));
            this.setSwellTicks(this.getSwellTicks() + 1);

            if (--this.dyingFuseTicks <= 0) {

                float radius = this.isBaby() ? 1.5f : 3.0f;
                this.discard();
                serverLevel.explode(
                        this,
                        this.getX(),
                        this.getY(),
                        this.getZ(),
                        radius,
                        Level.ExplosionInteraction.MOB);

                if (!this.isBaby() && serverLevel.getRandom().nextFloat() < 0.15f) {
                    this.spawnBabyPair(serverLevel);
                }

                // Vanilla's built-in 100-tick memory automatically knows if a Player (or their
                // arrow/pet) hurt it!
                if (this.lastHurtByPlayerMemoryTime > 0) {
                    int xpAmount = this.isBaby() ? 12 : 5;
                    ExperienceOrb.award(serverLevel, this.position(), xpAmount);
                }
            }
        }

        if (this.level() instanceof ServerLevel serverLevel && !this.isBaby() && !this.isDyingBrick()) {
            // Random timer for wild/tamed adults (only when not currently exploding)
            if (this.getSwellTicks() == 0 && this.babyChargeTicks <= 0 && --this.nextAutoBirthCooldown <= 0) {
                this.nextAutoBirthCooldown = 6000 + this.random.nextInt(6000);
                this.startBabySpawningFlash();
            }

            if (this.babyChargeTicks > 0) {
                this.babyChargeTicks--;
                // Flash 2x faster than normal explosion fuse!
                if (this.babyChargeTicks <= 0) {
                    this.getEntityData().set(DATA_SPAWNING_BABIES, false);
                    this.spawnBabyPair(serverLevel);
                }
            }
        }

    }

    private static final EntityDataAccessor<Boolean> DATA_SADDLED = SynchedEntityData.defineId(
            AttenderMob.class, EntityDataSerializers.BOOLEAN);

    public boolean isSaddled() {
        return this.getEntityData().get(DATA_SADDLED);
    }

    public void setSaddled(boolean saddled) {
        this.getEntityData().set(DATA_SADDLED, saddled);
        if (saddled && !this.level().isClientSide()) {
            // Calm the Attender completely: clear target, fuse, and aggressive/wandering
            // goals!
            this.setTarget(null);
            this.setSwellTicks(0);
            this.getNavigation().stop();
            this.goalSelector.removeAllGoals(goal -> true);
            this.targetSelector.removeAllGoals(goal -> true);

            // Keep only calm looking around (no random flying/walking!)
            this.goalSelector.addGoal(0, new FloatGoal(this));
            this.goalSelector.addGoal(1, new LookAtPlayerGoal(this, Player.class, 8.0f));
            this.goalSelector.addGoal(2, new RandomLookAroundGoal(this));
        }
    }

    @Override
    public boolean canBeLeashed() {
        return !this.isDyingBrick();
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);

        // 1. Equip Saddle -> Tame & calm the Attender!
        if (!this.isSaddled() && !this.isDyingBrick() && stack.is(Items.SADDLE)) {
            if (!this.level().isClientSide()) {
                this.setSaddled(true);
                stack.consume(1, player);
                this.level().playSound(null, this, SoundEvents.HORSE_SADDLE, SoundSource.NEUTRAL, 1.0f, 1.0f);
            }
            return InteractionResult.SUCCESS;
        }

        // 2. Right-click a saddled Attender with an empty hand/non-saddle item -> Ride
        // it!
        if (this.isSaddled() && !this.isVehicle() && !player.isSecondaryUseActive()) {
            if (!this.level().isClientSide()) {
                player.startRiding(this);
            }
            return InteractionResult.SUCCESS;
        }

        if (!this.isBaby() && !this.isDyingBrick() && this.babyChargeTicks <= 0 && stack.is(Items.GUNPOWDER)) {
            if (!this.level().isClientSide()) {
                stack.consume(1, player);
                this.startBabySpawningFlash();
            }
            return InteractionResult.SUCCESS;
        }

        return super.mobInteract(player, hand);
    }

    @Nullable
    @Override
    public LivingEntity getControllingPassenger() {
        if (this.isSaddled() && this.getFirstPassenger() instanceof Player player) {
            return player;
        }
        return null;
    }

    @Override
    protected void tickRidden(Player player, Vec3 travelVector) {
        super.tickRidden(player, travelVector);
        // Sync the Attender's yaw and pitch smoothly to the rider's camera!
        this.setRot(player.getYRot(), player.getXRot() * 0.5f);
        this.yRotO = this.yBodyRot = this.yHeadRot = this.getYRot();
    }

    float riddenImpulse = 0.0f;

    @Override
    protected Vec3 getRiddenInput(Player player, Vec3 travelVector) {
        float forward = player.zza;
        float strafe = player.xxa * 0.6f;
        double vertical;
        if (this.isBaby()) {
            vertical = -0.09; // Constant downward sink under player's weight
            if (player.isJumping()) {
                // Starts strong (+0.28) and weakens as riddenImpulse builds up while holding
                // Space
                vertical += 0.28 / (1.0 + riddenImpulse);
                riddenImpulse += 0.15f;
            } else {
                riddenImpulse = 0.0f;
            }
            return new Vec3(strafe * 0.7f, vertical, forward * 0.7f);
        } else {

            vertical = 0.0;
            if (forward > 0.0f) {
                vertical = -Math.sin(Math.toRadians(player.getXRot())) * forward;
            }
            if (player.isJumping()) {
                vertical += 0.6;
            }
        }
        return new Vec3(strafe, vertical, forward);
    }

    @Override
    public void travel(Vec3 travelVector) {
        if (this.isAlive() && this.isVehicle() && this.getControllingPassenger() instanceof Player rider) {
            float multiplier = this.isBaby() ? 0.25f : 0.35f;
            float speed = (float) this.getAttributeValue(Attributes.FLYING_SPEED) * multiplier;
            this.setSpeed(speed);

            this.moveRelative(speed, travelVector);
            this.move(net.minecraft.world.entity.MoverType.SELF, this.getDeltaMovement());
            this.setDeltaMovement(this.getDeltaMovement().scale(0.78));

            // Squish/pop the baby Attender if the player's weight slams it into the ground!
            if (this.isBaby() && this.onGround() && this.level() instanceof ServerLevel serverLevel) {
                rider.stopRiding();
                this.playSound(SoundEvents.SLIME_SQUISH, 1.2f, 1.4f);
                this.discard();
                serverLevel.explode(
                        this,
                        this.getX(),
                        this.getY(),
                        this.getZ(),
                        1.5f, // Small baby blast radius (launches the player!)
                        Level.ExplosionInteraction.MOB);
            }
            return;
        }
        super.travel(travelVector);
    }

    // Synced flag so the client flashes white during baby-spawning too
    private static final EntityDataAccessor<Boolean> DATA_SPAWNING_BABIES = SynchedEntityData.defineId(
            AttenderMob.class, EntityDataSerializers.BOOLEAN);

    private int babyChargeTicks = 0;
    private int nextAutoBirthCooldown = 6000 + this.random.nextInt(6000); // 5–10 minutes

    public boolean isSpawningBabies() {
        return this.getEntityData().get(DATA_SPAWNING_BABIES);
    }

    public void startBabySpawningFlash() {
        if (!this.isBaby() && !this.isDyingBrick() && this.babyChargeTicks <= 0) {
            this.babyChargeTicks = 40; // 2 seconds of rapid flashing
            this.getEntityData().set(DATA_SPAWNING_BABIES, true);
            this.playSound(SoundEvents.TNT_PRIMED, 0.8f, 1.6f); // Higher pitch fuse sound
        }
    }

    private void spawnBabyPair(ServerLevel level) {
        this.playSound(SoundEvents.CHICKEN_EGG, 1.0f, 0.8f);
        for (int i = 0; i < 2; i++) {
            AttenderMob baby = ModEntities.ATTENDER.create(level, EntitySpawnReason.BREEDING);
            if (baby != null) {
                baby.setBaby(true);
                baby.setSaddled(this.isSaddled()); // Baby inherits calm state AND tiny saddle!
                baby.snapTo(
                        this.getX() + (this.random.nextDouble() - 0.5),
                        this.getY() + 0.3,
                        this.getZ() + (this.random.nextDouble() - 0.5),
                        this.random.nextFloat() * 360.0f,
                        0.0f);
                level.addFreshEntity(baby);
            }
        }
    }

    @Override
    public void addAdditionalSaveData(net.minecraft.world.level.storage.ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("Saddled", this.isSaddled());
        output.putBoolean("IsBaby", this.isBaby());
        output.putInt("BabyGrowTicks", this.babyGrowTicks);
    }

    @Override
    public void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput input) {
        super.readAdditionalSaveData(input);
        if (input.getBooleanOr("Saddled", false)) {
            this.setSaddled(true);
        }
        int savedGrowTicks = input.getIntOr("BabyGrowTicks", 0);
        if (input.getBooleanOr("IsBaby", false)) {
            this.babyGrowTicks = savedGrowTicks > 0 ? savedGrowTicks : 24000;
            this.setBaby(true);
        }
    }

}
