package com.suring_fun.attender.entity.attender;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomFlyingGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.function.BiPredicate;

import org.apache.commons.lang3.EnumUtils;
import org.jetbrains.annotations.Nullable;

import com.suring_fun.attender.entity.ModDamageTypes;

/**
 * A specialized PathfinderMob designed to act as an Attender, capable of
 * various behaviors
 * including baby spawning, flying, and interaction with environmental elements.
 */
public class AttenderMob extends PathfinderMob implements Enemy, DoorListener {

    private static final EntityDataAccessor<Boolean> DATA_BABY_ID = SynchedEntityData.defineId(
            AttenderMob.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_SWELL_TICKS = SynchedEntityData.defineId(
            AttenderMob.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_IS_DYING_BRICK = SynchedEntityData.defineId(
            AttenderMob.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_SADDLED = SynchedEntityData.defineId(
            AttenderMob.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_IS_SPAWNING_BABIES_RIGHT_NOW = SynchedEntityData.defineId(
            AttenderMob.class, EntityDataSerializers.BOOLEAN);

    private static final Identifier BABY_SPEED_MODIFIER_ID = Identifier.fromNamespaceAndPath(
            "sf_attender_mode", "baby_speed_boost");
    private static final AttributeModifier BABY_SPEED_MODIFIER = new AttributeModifier(
            BABY_SPEED_MODIFIER_ID,
            0.5,
            AttributeModifier.Operation.ADD_MULTIPLIED_BASE);

    private int babyGrowTicks = 0;
    private int dyingFuseTicks = 0;
    private int babyChargeTicks = 0;
    private int nextAutoBirthCooldown = 6000 + this.random.nextInt(6000);
    private float riddenImpulse = 0.0f;
    private boolean isEverBeenTouchedByPlayer;

    @Nullable
    private String explosionCause = null;

    /**
     * Constructs an AttenderMob.
     *
     * @param type  The type of entity this mob represents.
     * @param level The level the entity is spawned in.
     */
    public AttenderMob(EntityType<? extends AttenderMob> type, Level level) {
        super(type, level);
        this.moveControl = new FlyingMoveControl(this, 20, true);
        setNoGravity(true); // Exculde moving down first tick.
    }

    /**
     * Creates a builder for configuring the attributes of this mob.
     *
     * @return An AttributeSupplier.Builder configured for this mob.
     */
    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 5.0)
                .add(Attributes.FLYING_SPEED, 0.6)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.FOLLOW_RANGE, 32.0);
    }

    /**
     * Defines the synchronized entity data for this mob.
     *
     * @param builder The SynchedEntityData.Builder to configure.
     */
    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_BABY_ID, false);
        builder.define(DATA_SWELL_TICKS, 0);
        builder.define(DATA_IS_DYING_BRICK, false);
        builder.define(DATA_SADDLED, false);
        builder.define(DATA_IS_SPAWNING_BABIES_RIGHT_NOW, false);
    }

    /**
     * Registers the AI goals for this mob.
     */
    @Override
    protected void registerGoals() {
        if (this.isSaddled()) {
            this.applyCalmGoals();
            return;
        }
        this.goalSelector.addGoal(1, new SwellAndExplodeGoal(this));
        this.addCuriosityGoals();
        this.goalSelector.addGoal(3, new FlyToTargetGoal(this, getChaseSpeedModifier()));
        this.addWanderingGoal();
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8.0f));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));

        this.targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(
                this,
                LivingEntity.class,
                25,
                true,
                false,
                (target, level) -> !(target instanceof AttenderMob)));
    }

    /**
     * Calculates the speed modifier for chasing goals.
     *
     * @return The chase speed modifier.
     */
    protected double getChaseSpeedModifier() {
        return 1.3;
    }

    /**
     * Predicate to check if a given BlockPos is made of redstone or TNT blocks.
     *
     * @param level The level to check the block state against.
     * @param pos   The block position to check.
     * @return true if the block is Redstone, Redstone Ore, Deepslate Redstone Ore,
     *         or TNT.
     */
    public static final BiPredicate<Level, BlockPos> REDSTONE_FOOD_PREDICATE = (level, pos) -> {
        BlockState s = level.getBlockState(pos);
        return s.is(Blocks.REDSTONE_BLOCK) || s.is(Blocks.REDSTONE_ORE) || s.is(Blocks.DEEPSLATE_REDSTONE_ORE)
                || s.is(Blocks.TNT) || s.is(Blocks.REDSTONE_WIRE); // Sniff redstone!
    };

    /**
     * Adds curiosity-based goals to the goal selector.
     */
    protected void addCuriosityGoals() {
        this.goalSelector.addGoal(2, new CuriosityToObjectGoal(this, CuriosityToObjectGoal.DOOR_PREDICATE));
        this.goalSelector.addGoal(2, new CuriosityToObjectGoal(this, REDSTONE_FOOD_PREDICATE));
        this.goalSelector.addGoal(1, new ConsumeBlockToMultiplyOrGrowGoal(this, REDSTONE_FOOD_PREDICATE));
        this.goalSelector.addGoal(1, new FlyingOpenDoorGoal(this));
    }

    /**
     * Checks if the mob can fly in the air.
     *
     * @return true if the mob can fly in the air.
     */
    protected boolean canFlyInAir() {
        return true;
    }

    /**
     * Adds wandering goals, allowing the mob to float or fly randomly.
     */
    protected void addWanderingGoal() {
        this.goalSelector.addGoal(4, new FloatGoal(this));
        this.goalSelector.addGoal(5, new RandomAirAndWaterFlyingGoal(this, 1.0));
    }

    /**
     * Applies calm goals when the mob is saddled.
     */
    protected void applyCalmGoals() {
        this.setTarget(null);
        this.setSwellTicks(0);
        this.getNavigation().stop();
        this.goalSelector.removeAllGoals(goal -> true);
        this.targetSelector.removeAllGoals(goal -> true);

        this.goalSelector.addGoal(1, new LookAtPlayerGoal(this, Player.class, 8.0f));
        this.goalSelector.addGoal(2, new RandomLookAroundGoal(this));

        addWanderingCalmGoal();
        addCuriosityGoals();
    }

    /**
     * Adds a calm wandering goal.
     */
    protected void addWanderingCalmGoal() {
        this.goalSelector.addGoal(0, new RandomAirAndWaterFlyingGoal(this, 1.1));
        this.goalSelector.addGoal(0, new FloatGoal(this));
    }

    /**
     * Creates the navigation pathing system for this mob.
     *
     * @param level The level context.
     * @return A configured PathNavigation instance.
     */
    @Override
    protected PathNavigation createNavigation(Level level) {
        FlyingPathNavigation navigation = new FlyingPathNavigation(this, level);
        navigation.setCanOpenDoors(true);
        navigation.setCanFloat(true);
        return navigation;
    }

    // --- Subclass Extension Hooks (Override in NetherAttenderMob / EndAttenderMob)
    // ---

    /**
     * Retrieves the specific EntityType for this AttenderMob.
     *
     * @return The EntityType of this mob.
     */
    @SuppressWarnings("unchecked")
    protected EntityType<? extends AttenderMob> getAttenderType() {
        return (EntityType<? extends AttenderMob>) this.getType();
    }

    /**
     * Handles the explosion effect when the mob dies.
     *
     * @param level  The server level where the explosion occurs.
     * @param radius The radius of the explosion.
     */
    protected void detonate(ServerLevel level, float radius) {
        level.explode(
                this,
                getExplosionDamageSource(level),
                null, // Standard Explosion Calculator
                this.getX(),
                this.getY(),
                this.getZ(),
                radius,
                false, // No fire.
                Level.ExplosionInteraction.MOB);
    }

    protected DamageSource getExplosionDamageSource(ServerLevel level) {
        var kind = EnumUtils.getEnum(ModDamageTypes.class, explosionCause);
        if (kind != null) {
            return kind.source(level, this);
        }

        return Explosion.getDefaultDamageSource(level, this);
    }

    /**
     * Awards loot upon the mob's death.
     *
     * @param level   The server level where loot is dropped.
     * @param wasBaby Indicates whether the mob was a baby upon death.
     */
    protected void awardKillLoot(ServerLevel level, boolean wasBaby) {
        if (this.lastHurtByPlayerMemoryTime > 0) {
            // 1. Base XP awarded by ALL Drone variants (Overworld, Nether, End, Water)
            int xpAmount = wasBaby ? 12 : 5;
            ExperienceOrb.award(level, this.position(), xpAmount);

            // 2. Overworld Drone item drops: Gunpowder & Redstone Dust
            int gunpowder = wasBaby ? 1 : 1 + level.getRandom().nextInt(3); // 1–3 Gunpowder
            level.addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(
                    level, this.getX(), this.getY(), this.getZ(),
                    new ItemStack(Items.GUNPOWDER, gunpowder)));

            if (!wasBaby || level.getRandom().nextFloat() < 0.5f) {
                int redstone = wasBaby ? 1 : 1 + level.getRandom().nextInt(3); // 1–3 Redstone
                level.addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(
                        level, this.getX(), this.getY(), this.getZ(),
                        new ItemStack(Items.REDSTONE, redstone)));
            }
        }
    }

    /**
     * Hook for handling subclass effects, such as flame particles or End
     * teleporting effects.
     *
     * @param level The server level context.
     */
    protected void onAttenderTick(ServerLevel level) {
        // Hook for Nether/End subclass effects (e.g., flame particles, End teleporting)
    }

    /**
     * Gets the speed multiplier when riding this mob.
     *
     * @return The speed multiplier.
     */
    protected float getRiddenSpeedMultiplier() {
        return this.isBaby() ? 0.25f : 0.35f;
    }

    // --- State Getters & Setters ---

    /**
     * Checks if the mob is currently in baby mode.
     *
     * @return true if the mob is a baby.
     */
    @Override
    public boolean isBaby() {
        return this.getEntityData().get(DATA_BABY_ID);
    }

    /**
     * Sets the baby status and manages associated tick counters and attribute
     * modifiers. No animations.
     *
     * @param baby The new baby status.
     */
    @Override
    public void setBaby(boolean baby) {
        this.getEntityData().set(DATA_BABY_ID, baby);
        this.refreshDimensions();
        if (baby && this.babyGrowTicks <= 0) {
            this.babyGrowTicks = 24000;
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

    /**
     * Grows baby up, plays appropriate sound.
     */
    public void growUp() {
        if (!isBaby()) {
            return;
        }

        setBaby(false);
        babyGrowTicks = 0;
        this.level().playSound(
                null,
                this.getX(),
                this.getY(),
                this.getZ(),
                SoundEvents.CHICKEN_EGG,
                SoundSource.NEUTRAL,
                0.8f,
                1.1f);
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        // Saddled or ever onece leashed shall be saved.
        return !this.isSaddled() && !this.isLeashed() && !isEverBeenTouchedByPlayer && !(getCustomName() != null);
    }

    /**
     * Gets the current swelling tick count.
     *
     * @return The number of swelling ticks.
     */
    public int getSwellTicks() {
        return this.getEntityData().get(DATA_SWELL_TICKS);
    }

    /**
     * Sets the swelling tick count.
     *
     * @param ticks The new number of swelling ticks.
     */
    public void setSwellTicks(int ticks) {
        this.getEntityData().set(DATA_SWELL_TICKS, ticks);
    }

    /**
     * Checks if the mob is in the dying brick state.
     *
     * @return true if the mob is in the dying brick state.
     */
    public boolean isDyingBrick() {
        return this.getEntityData().get(DATA_IS_DYING_BRICK);
    }

    /**
     * Checks if the mob is saddled.
     *
     * @return true if the mob is saddled.
     */
    public boolean isSaddled() {
        return this.getEntityData().get(DATA_SADDLED);
    }

    /**
     * Sets the saddled status and triggers calm goals if saddled on the server
     * side.
     *
     * @param saddled The new saddled status.
     */
    public void setSaddled(boolean saddled) {
        this.getEntityData().set(DATA_SADDLED, saddled);
        if (saddled && !this.level().isClientSide()) {
            this.applyCalmGoals();
        }
    }

    /**
     * Checks if the mob is configured to spawn babies.
     *
     * @return true if baby spawning is enabled.
     */
    public boolean isSpawningBabiesRightNow() {
        return this.getEntityData().get(DATA_IS_SPAWNING_BABIES_RIGHT_NOW);
    }

    /**
     * Initiates the visual flash for baby spawning if conditions are met.
     */
    public void startBabySpawningFlash(ServerLevel level) {
        if (!this.isBaby() && !this.isDyingBrick() && this.babyChargeTicks <= 0) {
            this.babyChargeTicks = 40;
            this.getEntityData().set(DATA_IS_SPAWNING_BABIES_RIGHT_NOW, true);
            this.playSound(SoundEvents.TNT_PRIMED, 0.8f, 1.6f);
        }

        level.sendParticles(
            ParticleTypes.HEART,
            this.getX(),
            this.getY() + this.getBbHeight() * 0.5, // высота центра моба
            this.getZ(),
            7,    // количество частиц
            0.35, // разброс по X
            0.35, // разброс по Y
            0.35, // разброс по Z
            0.0   // скорость разлёта (для сердечек всегда 0.0)
    );

    }

    // --- Lifecycle, Damage & Tick ---

    /**
     * Finalizes the spawning process.
     *
     * @param level      The server level.
     * @param difficulty The difficulty instance.
     * @param reason     The reason for spawning.
     * @param spawnData  Optional spawn data.
     * @return The finalized SpawnGroupData.
     */
    @Override
    public SpawnGroupData finalizeSpawn(
            ServerLevelAccessor level,
            DifficultyInstance difficulty,
            EntitySpawnReason reason,
            @Nullable SpawnGroupData spawnData) {
        if (reason != EntitySpawnReason.BREEDING && level.getRandom().nextFloat() < 0.15f) {
            this.setBaby(true);
        }
        return super.finalizeSpawn(level, difficulty, reason, spawnData);
    }

    /**
     * Determines if fall damage should be applied.
     *
     * @param fallDistance     The distance fallen.
     * @param damageMultiplier The damage multiplier.
     * @param damageSource     The source of the damage.
     * @return true if damage should be applied.
     */
    @Override
    public boolean causeFallDamage(double fallDistance, float damageMultiplier, DamageSource damageSource) {
        return false;
    }

    /**
     * Checks for fall damage when the entity lands.
     *
     * @param y        The landing height.
     * @param onGround Whether the entity is on the ground.
     * @param state    The block state at the position.
     * @param pos      The position where the entity landed.
     */
    @Override
    protected void checkFallDamage(double y, boolean onGround, BlockState state, BlockPos pos) {
        // Flying mob: ignore fall distance buildup
    }

    /**
     * Checks if the mob can be leashed.
     *
     * @return true if the mob can be leashed.
     */
    @Override
    public boolean canBeLeashed() {
        return !this.isDyingBrick();
    }

    /**
     * Handles damage received by the mob.
     *
     * @param level  The server level.
     * @param source The damage source.
     * @param amount The base damage amount.
     * @return true if the mob died.
     */
    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (this.isDyingBrick()) {
            return false;
        }
        boolean isLethal = (this.getHealth() - amount) <= 0.0f;
        float appliedDamage = isLethal ? Math.max(0.0f, this.getHealth() - 1.0f) : amount;
        boolean hurt = super.hurtServer(level, source, appliedDamage);
        if (source.getEntity() instanceof AttenderMob sourceAttender && sourceAttender.lastHurtByPlayerMemoryTime > 0) {
            this.lastHurtByPlayer = sourceAttender.lastHurtByPlayer;
            this.lastHurtByPlayerMemoryTime = 100;
        }
        if (isLethal && !this.isDyingBrick()) {
            this.setHealth(1.0f);
            this.getEntityData().set(DATA_IS_DYING_BRICK, true);
            this.dyingFuseTicks = 20;
            this.setTarget(null);
            this.getNavigation().stop();
            this.goalSelector.removeAllGoals(goal -> true);
            this.playSound(SoundEvents.TNT_PRIMED, 1.0f, 1.0f);
            return true;
        }
        return hurt;
    }

    /**
     * The main tick method for the mob.
     */
    @Override
    public void tick() {
        super.tick();
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }

        // Breath.
        suffocateTick(serverLevel);

        // Overbreeding calm.
        if (!isSpawningBabiesRightNow()) {
            spawnBabyOverbreedingTicks--;
            if (spawnBabyOverbreedingTicks < 0) {
                spawnBabyOverbreedingTicks = 0;
            }
        }

        // Control the gravity.
        boolean hasBuoyancy = !isDyingBrick() && (this.canFlyInAir() || this.isInWater());
        this.setNoGravity(hasBuoyancy);

        if (this.shouldDieFromCringe) {
            this.doorFrustration = 0;
            this.shouldDieFromCringe = false;
            explosionCause = ModDamageTypes.CRINGE.name();
            this.kill(serverLevel);
        }

        this.onAttenderTick(serverLevel);
        // 1. Dying falling-brick fuse countdown
        if (this.isDyingBrick()) {
            this.setDeltaMovement(this.getDeltaMovement().add(0.0, -0.08, 0.0));
            this.setSwellTicks(this.getSwellTicks() + 1);
            if (--this.dyingFuseTicks <= 0) {
                boolean wasBaby = this.isBaby();
                float radius = wasBaby ? 1.5f : 3.0f;

                this.detonate(serverLevel, radius);

                if (!wasBaby && serverLevel.getRandom().nextFloat() < 0.15f) {
                    this.spawnBabyPair(serverLevel);
                }

                if (!isSaddled())
                    this.awardKillLoot(serverLevel, wasBaby);

                this.discard();
            }
            return;
        }
        // 2. Server-side check: squish ridden baby if player's weight presses it onto
        // the ground
        if (this.isBaby() && this.isVehicle() && this.onGround()
                && this.getControllingPassenger() instanceof Player rider) {
            rider.stopRiding();
            this.playSound(SoundEvents.SLIME_SQUISH, 1.2f, 1.4f);
            this.discard();
            this.detonate(serverLevel, 1.5f);
            return;
        }
        // 3. Baby growth countdown
        if (this.isBaby()) {
            if (this.babyGrowTicks > 0 && --this.babyGrowTicks <= 0) {
                growUp();
            }
        }
        // 4. Adult auto-birth & rapid baby-spawning flash countdown
        else if (this.getSwellTicks() == 0 && this.babyChargeTicks <= 0 && --this.nextAutoBirthCooldown <= 0) {
            this.nextAutoBirthCooldown = 6000 + this.random.nextInt(6000);
            this.startBabySpawningFlash(serverLevel);
        }
        if (this.babyChargeTicks > 0) {
            if (--this.babyChargeTicks <= 0) {
                this.getEntityData().set(DATA_IS_SPAWNING_BABIES_RIGHT_NOW, false);
                this.spawnBabyPair(serverLevel);
            }
        }

        if (this.doorFrustration > 0) {
            this.doorFrustration--;
        }

        // Keep unmounted saddled adults and babies hovering calmly instead of falling
        if (this.isSaddled() && !this.isDyingBrick()) {
            if (!this.isVehicle()) {
                if (hasBuoyancy) {
                    this.setDeltaMovement(this.getDeltaMovement().scale(0.8));
                } else {
                    // Saddled WaterAttenderMob out of water sinks back down instead of floating in
                    // air!
                    this.setDeltaMovement(this.getDeltaMovement().add(0.0, -0.05, 0.0));
                }
            }
        }
    }

    int spawnBabyOverbreedingTicks = 0;

    /**
     * Spawns a pair of AttenderMob entities.
     *
     * @param level The server level where entities are spawned.
     */
    protected void spawnBabyPair(ServerLevel level) {
        spawnBabyOverbreedingTicks += 100;
        if (spawnBabyOverbreedingTicks >= 500) {
            explosionCause = ModDamageTypes.OVERBREEDING.name();
            kill(level);
            return;
        }

        this.playSound(SoundEvents.CHICKEN_EGG, 1.0f, 0.8f);
        EntityType<? extends AttenderMob> spawnType = this.getAttenderType();
        for (int i = 0; i < 2; i++) {
            AttenderMob baby = spawnType.create(level, EntitySpawnReason.BREEDING);
            if (baby != null) {
                baby.setBaby(true);
                if (this.isSaddled()) {
                    baby.setSaddled(true);
                }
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

    // --- Interaction & Riding ---
    /**
     * Handles player interaction with the mob.
     *
     * @param player The player interacting with the mob.
     * @param hand   The hand used for interaction.
     * @return The result of the interaction.
     */
    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!this.isSaddled() && !this.isDyingBrick() && stack.is(Items.SADDLE)) {
            if (this.level() instanceof ServerLevel serverLevel) {
                this.setSaddled(true);
                stack.consume(1, player);
                this.level().playSound(null, this, SoundEvents.HORSE_SADDLE, SoundSource.NEUTRAL, 1.0f, 1.0f);
                isEverBeenTouchedByPlayer = true;
            }
            return InteractionResult.SUCCESS;
        }
        if (!this.isDyingBrick() && this.babyChargeTicks <= 0 && isConsumableByMob(stack)) {
            if (this.level() instanceof ServerLevel serverLevel) {
                stack.consume(1, player);
                if (this.isBaby()) {
                    growUp();
                } else {
                    this.startBabySpawningFlash(serverLevel);
                }
                isEverBeenTouchedByPlayer = true;
            }
            return InteractionResult.SUCCESS;
        }
        if (this.isSaddled() && !this.isVehicle() && !player.isSecondaryUseActive()) {
            if (this.level() instanceof ServerLevel serverLevel) {
                player.startRiding(this);
                isEverBeenTouchedByPlayer = true;
            }
            return InteractionResult.SUCCESS;
        }
        return super.mobInteract(player, hand);
    }

    /**
     * Checks if mob can eat it to multiply or grow up.
     *
     * @param stack item that is offered.
     * @return true if it can be eaten.
     */
    public boolean isConsumableByMob(ItemStack stack) {
        return stack.is(Items.GUNPOWDER) || stack.is(Items.REDSTONE);
    }

    /**
     * Gets the controlling passenger if the mob is saddled.
     *
     * @return The controlling Player entity, or null.
     */
    @Nullable
    @Override
    public LivingEntity getControllingPassenger() {
        if (this.isSaddled() && this.getFirstPassenger() instanceof Player player) {
            return player;
        }
        return null;
    }

    /**
     * Handles the movement when the mob is ridden.
     *
     * @param player       The riding player.
     * @param travelVector The vector representing the desired movement.
     */
    @Override
    protected void tickRidden(Player player, Vec3 travelVector) {
        super.tickRidden(player, travelVector);
        this.setRot(player.getYRot(), player.getXRot() * 0.5f);
        this.yRotO = this.yBodyRot = this.yHeadRot = this.getYRot();
    }

    /**
     * Calculates the movement vector input for riding.
     *
     * @param player       The riding player.
     * @param travelVector The movement vector from the player.
     * @return The calculated movement vector.
     */
    @Override
    protected Vec3 getRiddenInput(Player player, Vec3 travelVector) {
        float forward = player.zza;
        float strafe = player.xxa * 0.6f;

        double vertical = 0.0;
        if (!this.isBaby() && forward > 0.0f) {
            vertical = -Math.sin(Math.toRadians(player.getXRot())) * forward;
        }
        if (player.isJumping()) {
            vertical += 0.6;
        }
        if (!this.isBaby() && player.isSprinting()) {
            vertical -= 0.5;
        }
        return new Vec3(strafe, vertical, forward);
    }

    /**
     * Applies the movement vector to the mob, handling physics specific to riding.
     *
     * @param travelVector The movement vector provided by the player.
     */
    @Override
    public void travel(Vec3 travelVector) {
        if (this.isAlive() && this.isVehicle() && this.getControllingPassenger() instanceof Player player) {
            float speed = (float) this.getAttributeValue(Attributes.FLYING_SPEED) * this.getRiddenSpeedMultiplier();
            this.setSpeed(speed);

            double thrustX = travelVector.x;
            double thrustY = travelVector.y;
            double thrustZ = travelVector.z;

            if (this.isBaby()) {
                // Baby fatigue physics: Space lift decays while held and recovers when released
                if (player.isJumping()) {
                    thrustY = 0.28 / (1.0 + this.riddenImpulse);
                    this.riddenImpulse += 0.15f;
                } else {
                    thrustY = 0.0;
                    this.riddenImpulse = 0.0f;
                }
            } else if (!this.canFlyInAir() && !this.isInWater() && thrustY > 0.0) {
                // Sea Drones cannot climb into the air above water
                thrustY = 0.0;
            }

            this.moveRelative(speed, new Vec3(thrustX, thrustY, thrustZ));

            // Gravity / rider-weight forces
            Vec3 motion = this.getDeltaMovement();
            if (this.isBaby()) {
                motion = motion.add(0.0, -0.025, 0.0);
            } else if (!this.canFlyInAir() && !this.isInWater()) {
                motion = motion.add(0.0, -0.06, 0.0);
            }

            this.setDeltaMovement(motion);
            this.move(MoverType.SELF, this.getDeltaMovement());
            this.setDeltaMovement(this.getDeltaMovement().scale(0.78));
            return;
        }
        super.travel(travelVector);
    }

    // --- Serialization ---
    /**
     * Writes additional data to the save output.
     *
     * @param output The ValueOutput to write to.
     */
    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if (explosionCause != null)
            output.putString("explosionCause", explosionCause);
        output.putInt("spawnBabyOverbreedingTicks", spawnBabyOverbreedingTicks);
        output.putBoolean("isBaby", this.isBaby());
        output.putBoolean("isSaddled", this.isSaddled());
        output.putInt("swellTicks", this.getSwellTicks());
        output.putInt("babyGrowTicks", this.babyGrowTicks);
        output.putInt("nextAutoBirthCooldown", this.nextAutoBirthCooldown);
        output.putInt("doorFrustration", this.doorFrustration);
        output.putBoolean("shouldDieFromCringe", this.shouldDieFromCringe);
        output.putBoolean("isDyingBrick", this.isDyingBrick());
        output.putInt("dyingFuseTicks", this.dyingFuseTicks);
        output.putBoolean("isSpawningBabiesRightNow", this.isSpawningBabiesRightNow());
        output.putInt("babyChargeTicks", this.babyChargeTicks);
        output.putBoolean("isEverBeenTouchedByPlayer", isEverBeenTouchedByPlayer);
    }

    /**
     * Reads additional data from the save input.
     *
     * @param input The ValueInput to read from.
     */
    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        spawnBabyOverbreedingTicks = input.getIntOr("spawnBabyOverbreedingTicks", 0);
        explosionCause = input.getStringOr("explosionCause", null);
        setBaby(input.getBooleanOr("isBaby", false));
        this.babyGrowTicks = input.getIntOr("babyGrowTicks", 0);
        super.readAdditionalSaveData(input);
        this.setSaddled(input.getBooleanOr("isSaddled", false));
        this.setSwellTicks(input.getIntOr("swellTicks", 0));
        this.nextAutoBirthCooldown = input.getIntOr("nextAutoBirthCooldown", 8000);
        this.doorFrustration = input.getIntOr("doorFrustration", 0);
        this.shouldDieFromCringe = input.getBooleanOr("shouldDieFromCringe", false) || this.doorFrustration >= 500;
        this.getEntityData().set(DATA_IS_DYING_BRICK, input.getBooleanOr("isDyingBrick", false));
        this.dyingFuseTicks = input.getIntOr("dyingFuseTicks", 0);
        this.getEntityData().set(DATA_IS_SPAWNING_BABIES_RIGHT_NOW,
                input.getBooleanOr("isSpawningBabiesRightNow", false));
        this.babyChargeTicks = input.getIntOr("babyChargeTicks", 0);
        this.isEverBeenTouchedByPlayer = input.getBooleanOr("isEverBeenTouchedByPlayer",
                this.isEverBeenTouchedByPlayer);

        if (this.isSaddled() && !this.isDyingBrick()) {
            this.applyCalmGoals();
        }
    }

    private int doorFrustration = 0;
    private boolean shouldDieFromCringe = false;

    /**
     * Handles door toggling events.
     *
     * @param level    The server level.
     * @param pos      The block position of the door.
     * @param newState The new state of the door block.
     */
    @Override
    public void onDoorToggled(ServerLevel level, BlockPos pos, BlockState newState) {
        this.doorFrustration += 100;
        level.sendParticles(ParticleTypes.ANGRY_VILLAGER, this.getX(), this.getY() + 0.8, this.getZ(), 3, 0.25, 0.25,
                0.25, 0.0);

        if (this.doorFrustration >= 500) {
            shouldDieFromCringe = true;
        }
    }

    @Override
    public void setLeashedTo(Entity holder, boolean synch) {
        isEverBeenTouchedByPlayer = true;
        super.setLeashedTo(holder, synch);
    }

    @Override
    public void setCustomName(@org.jspecify.annotations.Nullable Component name) {
        isEverBeenTouchedByPlayer = true;
        super.setCustomName(name);
    }

    /**
     * Calculates delta for air supply logic.
     *
     * @return delta of current air supply based on entity
     *         state.
     * @see #increaseAirSupply(int)
     * @see #canBreatheUnderwater()
     */
    protected int getAirSupplyDelta() {
        if (isEyeInFluid(FluidTags.WATER)) {
            return MobEffectUtil.hasWaterBreathing(this) ? 4 : -1;
        }

        // Keep it currently. In vanilla minecraft entities
        // won't drown out of lava.
        // if (isEyeInFluid(FluidTags.LAVA)) {
        // return this.fireImmune() ? 4 : -1;
        // }
        return 4;
    }

    /**
     * Vanilla minecraft air-supply on air logic overriden to
     * handle it manually.
     *
     * @param currentAir current air supply to change.
     * @see #suffocateTick(ServerLevel)
     */
    @Override
    protected int increaseAirSupply(int currentAir) {
        // Override it to handle air supply manually.
        return currentAir;
    }

    /**
     * Vanilla minecraft air-drowning underwater logic overriden
     * to handle it manually.
     *
     * @see #suffocateTick(ServerLevel)
     */
    @Override
    public boolean canBreatheUnderwater() {
        return true;
    }

    /**
     * Forwards suffocation state next frame.
     * 
     * @param level
     * @see #getAirSupplyDelta()
     */
    void suffocateTick(ServerLevel level) {

        // Air supply is always fixed (due to overloads).
        // So, we have to handle supply/suffocate by our own.
        // Use built-in `airSupply` synced property to get
        // correct air supply bar while we riding on mob.

        int delta = getAirSupplyDelta();

        int maxVal = getMaxAirSupply();

        int newVal = getAirSupply() + delta;

        if (newVal <= -20) {
            newVal = 0;
            this.hurtServer(level, damageSources().drown(), 2.0f);
        } else if (newVal > maxVal) {
            newVal = maxVal;
        }

        setAirSupply(newVal);
    }
}
