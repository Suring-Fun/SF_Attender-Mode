package com.suring_fun.attender.entity.cave_villager;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerData;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.npc.villager.VillagerType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;

import com.suring_fun.attender.entity.attender.AttenderMob;
import com.suring_fun.attender.entity.attender.DoorUtils;

/**
 * Represents a Villager entity that can be a RangedAttackMob, specifically
 * designed
 * for cave environments, potentially featuring unique AI behaviors related to
 * passages and traps.
 * MilitaNode is implemented via mixin (LivingEntity).
 */
public class CaveVillager extends Villager implements RangedAttackMob {

    private final float MAX_COMBAT_RANGE_FROM_LEADER = 16.0f;
    private final float MAX_COMBAT_RANGE_FROM_LEADER_SQRT = MAX_COMBAT_RANGE_FROM_LEADER * MAX_COMBAT_RANGE_FROM_LEADER;

    /**
     * EntityDataAccessor for storing whether the villager is cursed.
     */
    private static final EntityDataAccessor<Boolean> DATA_CURSED = SynchedEntityData.defineId(
            CaveVillager.class, EntityDataSerializers.BOOLEAN);

    /**
     * Stores the positions of doors and passages opened by this villager,
     * used to ensure they are closed behind him.
     */
    private final Set<BlockPos> openedPassages = new HashSet<>();

    /**
     * Constructs a new CaveVillager.
     *
     * @param type  The entity type this villager will use.
     * @param level The level this villager will be spawned in.
     */
    public CaveVillager(EntityType<? extends Villager> type, Level level) {
        super(type, level);
    }

    /**
     * Flag indicating whether a player is nearby, used for AI decision-making.
     */
    private boolean isPlayerNearby = false;

    /**
     * Updates the AI state every tick. This method handles checks for nearby
     * players
     * and manages the villager's state based on proximity to other entities.
     */
    @Override
    public void aiStep() {
        // Check for player proximity every 20 ticks (1 time per second)
        if ((this.tickCount % 20) == 0 && !this.level().isClientSide()) {
            this.isPlayerNearby = this.getTarget() != null
                    || MilitiaNodeUtils.getLeaderSafe((MilitiaNode) this) != null
                    || this.isTrading()
                    || this.level().getNearestPlayer(this, 32.0) != null;
        }

        // If no one is nearby, the villager "sleeps": it stops rotating AI and
        // searching for paths.
        if (!this.level().isClientSide() && !this.isPlayerNearby) {
            return;
        }

        super.aiStep();
    }

    /**
     * Creates the navigation path used by this entity.
     *
     * @param level The level the entity is in.
     * @return The PathNavigation instance for this villager.
     */
    @Override
    protected PathNavigation createNavigation(Level level) {
        return new CaveVillagerNavigation(this, level);
    }

    /**
     * Creates a builder for configuring the AI attributes for this villager.
     *
     * @return An AttributeSupplier.Builder configured for the villager.
     */
    public static AttributeSupplier.Builder createAttributes() {
        return Villager.createAttributes()
                .add(Attributes.ATTACK_DAMAGE, 5.0)
                .add(Attributes.FOLLOW_RANGE, 24.0);
    }

    /**
     * Defines synchronized entity data for this entity.
     *
     * @param builder The builder to configure synchronized data.
     */
    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_CURSED, false);
    }

    /**
     * Checks if the villager is currently cursed.
     *
     * @return true if the villager is cursed, false otherwise.
     */
    public boolean isCursed() {
        return this.getEntityData().get(DATA_CURSED);
    }

    /**
     * Sets the curse status of the villager and updates AI goals if necessary.
     *
     * @param cursed The new curse status.
     */
    public void setCursed(boolean cursed) {
        this.getEntityData().set(DATA_CURSED, cursed);
        if (!this.level().isClientSide()) {
            if (!cursed) {
                MilitiaNodeUtils.eject((MilitiaNode) this);
            }
            this.rebuildAiGoals();
        }
    }

    /**
     * Refreshes the brain (AI logic) for the entity on the server side.
     *
     * @param level The server level.
     */
    @Override
    public void refreshBrain(ServerLevel level) {
        // If the world is empty, vanilla villager AI packets are not loaded.
    }

    /**
     * Gets the maximum distance the entity can fall from.
     *
     * @return The maximum fall distance.
     */
    @Override
    public int getMaxFallDistance() {
        return 2; // Damage from falling occurs only from 4 blocks; the value 2 allows safely
                  // exiting a fence (1.5 blocks), but prevents jumping from cliffs.
    }

    /**
     * Determines if this entity can be pushed by another entity.
     *
     * @return true if the entity can be pushed, false otherwise.
     */
    @Override
    public boolean isPushable() {
        if (this.isCursed() && MilitiaNodeUtils.getLeaderSafe((MilitiaNode) this) != null && this.getTarget() == null
                && !this.getNavigation().isDone()) {
            return false;
        }
        return super.isPushable();
    }

    /**
     * Removes the entity from the world.
     *
     * @param reason The reason for removal.
     */
    @Override
    public void remove(RemovalReason reason) {
        MilitiaNodeUtils.eject((MilitiaNode) this);
        super.remove(reason);
    }

    /**
     * Handles the movement of the entity based on the provided travel vector.
     *
     * @param travelVector The vector representing the desired movement.
     */
    @Override
    public void travel(Vec3 travelVector) {
        if (this.isEffectiveAi() && this.getNavigation() instanceof CaveVillagerNavigation nav) {
            Vec3 ladderVel = nav.getLadderClimbVelocity();
            if (ladderVel != null) {
                super.travel(travelVector);
                this.setDeltaMovement(ladderVel);
                this.fallDistance = 0.0F;

                // If pushed into a ledge exit with feet in the top block, jump onto the floor.
                if (this.horizontalCollision && ladderVel.y >= 0.0) {
                    this.getJumpControl().jump();
                }
                return;
            }
        }
        super.travel(travelVector);
    }

    /**
     * Custom AI step executed on the server side, overriding the default AI logic.
     * This method handles complex interactions like target management and passage
     * opening/closing.
     *
     * @param level The server level.
     */
    @Override
    public void customServerAiStep(ServerLevel level) {

        if (this.isCursed() && this.getTarget() != null) {
            LivingEntity currentTarget = this.getTarget();

            // 1. Reset aggression if the player has taken up a weapon in hand
            if (currentTarget instanceof Player player && canBeLeader(player)) {
                this.setTarget(null);
            }
        }

        // Always update the closing of previously opened doors/passages, even in sleep
        // mode
        if (!this.openedPassages.isEmpty()) {
            closePassedDoorsAndTrapdoors(level);
        }

        // Slow down nav updating in far.
        if (this.getTarget() == null && MilitiaNodeUtils.getLeaderSafe((MilitiaNode) this) == null
                && (this.tickCount & 3) != 0
                && level.getNearestPlayer(this, 48.0) == null) {
            return;
        }

        // Open doors and passages on the path of movement or on the ladder
        if (!this.getNavigation().isDone() || this.onClimbable()) {
            openDoorsAndTrapdoorsNearby(level);
        }
    }

    /**
     * Attempts to open doors and trapdoors nearby.
     *
     * @param level The server level.
     */
    private void openDoorsAndTrapdoorsNearby(ServerLevel level) {
        BlockPos center = this.blockPosition();
        BlockPos front = center.relative(this.getDirection());

        for (int dy = -1; 2 >= dy; dy++) {
            tryOpenPassageAt(level, center.above(dy));
            if (1 >= dy) {
                tryOpenPassageAt(level, front.above(dy));
            }
        }
    }

    /**
     * Attempts to open a passage at a specific block position.
     *
     * @param level The server level.
     * @param pos   The block position to check.
     */
    private void tryOpenPassageAt(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);

        if (state.getBlock() instanceof DoorBlock door
                && door.type().canOpenByHand()
                && !state.getValue(DoorBlock.OPEN)) {
            door.setOpen(this, level, state, pos, true);
            this.openedPassages.add(pos.immutable());
        } else if (state.getBlock() instanceof TrapDoorBlock
                && !state.getValue(TrapDoorBlock.OPEN)) {
            state.useWithoutItem(level, null, new BlockHitResult(
                    Vec3.atCenterOf(pos), Direction.UP, pos, false));
            if (level.getBlockState(pos).getValue(TrapDoorBlock.OPEN)) {
                this.openedPassages.add(pos.immutable());
            }
        }
    }

    /**
     * Closes doors and passages that were previously opened by this entity.
     *
     * @param level The server level.
     */
    private void closePassedDoorsAndTrapdoors(ServerLevel level) {
        Iterator<BlockPos> it = this.openedPassages.iterator();
        while (it.hasNext()) {
            BlockPos pos = it.next();
            // Wait until the villager is at least 2.2 blocks away from the door/passage
            if (4.84 > this.distanceToSqr(Vec3.atCenterOf(pos))) {
                continue;
            }

            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof DoorBlock door && state.getValue(DoorBlock.OPEN)) {
                door.setOpen(this, level, state, pos, false);
            } else if (state.getBlock() instanceof TrapDoorBlock && state.getValue(TrapDoorBlock.OPEN)) {
                state.useWithoutItem(level, null, new BlockHitResult(
                        Vec3.atCenterOf(pos), Direction.UP, pos, false));
            }
            it.remove();
        }
    }

    /**
     * Stores the time of the last restock to control when the villager can restock.
     */
    private long lastRestockTime = 0L;

    /**
     * Handles interaction with other mobs. This method manages the villager's
     * restock timing.
     *
     * @param player The player interacting with the mob.
     * @param hand   The hand used for interaction.
     * @return The interaction result.
     */
    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!this.level().isClientSide() && this.isAlive() && !this.isTrading()) {
            long currentTime = this.level().getGameTime();
            if (currentTime - this.lastRestockTime >= 12000L) {
                this.restock();
                this.lastRestockTime = currentTime;
            }
        }
        return super.mobInteract(player, hand);
    }

    /**
     * Registers the AI goals for this entity.
     */
    @Override
    protected void registerGoals() {
        this.rebuildAiGoals();
    }

    /**
     * Rebuilds and sets the AI goals based on the current state (cursed status,
     * held items).
     */
    public void rebuildAiGoals() {
        this.goalSelector.removeAllGoals(g -> true);
        this.targetSelector.removeAllGoals(g -> true);

        boolean hasBow = this.getMainHandItem().is(Items.BOW);

        // 0: Basic survival in water
        this.goalSelector.addGoal(0, new FloatGoal(this));

        // 1: Escape from drones
        if (this.isCursed()) {
            this.goalSelector.addGoal(1, new AvoidEntityGoal<>(this, AttenderMob.class, 8.0f, 0.65, 0.8, (target) -> {
                var attender = (AttenderMob) target;
                return attender.isDyingBrick() || (attender.getSwellTicks() > 20);
            }));
        } else {
            this.goalSelector.addGoal(1, new AvoidEntityGoal<>(this, AttenderMob.class, 8.0f, 0.65, 0.8, (target) -> {
                var attender = (AttenderMob) target;
                return !hasBow || attender.isDyingBrick() || (attender.getSwellTicks() > 15);
            }));
        }
        // 2: Combat (shooting with bow or melee with spear) — overrides wandering and
        // formation
        // instantly
        if (hasBow) {
            this.goalSelector.addGoal(2, new VillagerBowAttackGoal(this, 0.8, 25, 15.0f));
        } else {
            this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 0.7, true));
        }
        // 3: Formation in a militia behind a player with a weapon (doubly linked list)
        if (this.isCursed()) {
            this.goalSelector.addGoal(3, new FollowMilitiaGoal(this, 0.75, 12.0, 2.0));
        }
        // 4: "Eternal party" — interaction with random blocks within a 5x5x5 radius
        this.goalSelector.addGoal(4, new InteractWithRandomBlockGoal(this));
        // 5–7: Looking at the player and background wandering
        this.goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 8.0f));
        // this.goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.45,
        // 0.004f));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        // --- SELECTION OF TARGETS (targetSelector) ---
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this, CaveVillager.class).setAlertOthers());
        if (this.isCursed()) {
            this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(
                    this,
                    LivingEntity.class,
                    20,
                    true,
                    false,
                    (target, level) -> {
                        if (target instanceof CaveVillager villager)
                            return !villager.isCursed();
                        if (target instanceof Player player)
                            return !canBeLeader(player);
                        LivingEntity leader = (LivingEntity) MilitiaNodeUtils.getLeaderSafe((MilitiaNode) this);
                        if (leader != null && leader.isAlive()) {
                            if (target.distanceToSqr(leader) > (MAX_COMBAT_RANGE_FROM_LEADER_SQRT)) {
                                return false;
                            }
                        }
                        return true;
                    }));
        } else if (hasBow) {
            this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(
                    this,
                    AttenderMob.class,
                    15,
                    true,
                    false,
                    (target, level) -> {
                        var att = (AttenderMob) target;
                        return !att.isDyingBrick();
                    }));
        }
    }

    /**
     * Checks if the player is holding a melee weapon in either the main or offhand
     * slot.
     *
     * @param player The player entity to check.
     * @return true if a melee weapon is present in either hand, false otherwise.
     */
    public static boolean hasWeaponInAnyHand(Player player) {
        return isMeleeWeapon(player.getMainHandItem())
                || isMeleeWeapon(player.getOffhandItem());
    }

    /**
     * Checks if a given ItemStack represents a melee weapon.
     *
     * @param stack The ItemStack to check.
     * @return true if the item is a recognized melee weapon tag, false otherwise.
     */
    private static boolean isMeleeWeapon(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        return stack.is(ItemTags.WEAPON_ENCHANTABLE)
                || stack.is(ItemTags.SHARP_WEAPON_ENCHANTABLE)
                || stack.is(ItemTags.SWORDS)
                || stack.is(ItemTags.AXES);
    }

    /**
     * Performs a ranged attack using a bow.
     *
     * @param target   The entity being targeted.
     * @param velocity The initial velocity for the projectile.
     */
    @Override
    public void performRangedAttack(LivingEntity target, float velocity) {
        ItemStack bow = this.getItemInHand(ProjectileUtil.getWeaponHoldingHand(this, Items.BOW));
        ItemStack arrowStack = new ItemStack(Items.ARROW);
        AbstractArrow arrow = ProjectileUtil.getMobArrow(this, arrowStack, velocity, bow);
        double dx = target.getX() - this.getX();
        double dy = target.getY(0.3333333333333333) - arrow.getY();
        double dz = target.getZ() - this.getZ();
        double dist = Math.sqrt(dx * dx + dz * dz);
        arrow.shoot(dx, dy + dist * 0.2, dz, 1.6f, 10.0f);
        this.playSound(SoundEvents.SKELETON_SHOOT, 1.0f, 1.0f / (this.getRandom().nextFloat() * 0.4f + 0.8f));
        this.level().addFreshEntity(arrow);
    }

    /**
     * Sets up the villager's data, including profession and initial equipment, upon
     * spawning.
     *
     * @param level      The server level.
     * @param profession The profession data to apply.
     * @param biomeType  The biome type to apply.
     * @param cursed     Whether the villager should be cursed.
     */
    public void setupCaveVillager(ServerLevel level, Holder profession,
            Holder biomeType, boolean cursed) {
        VillagerData data = this.getVillagerData()
                .withType(biomeType)
                .withProfession(profession);
        this.setVillagerData(data);
        this.updateTrades(level);
        boolean isWeaponsmithOrFletcher = profession.is(VillagerProfession.WEAPONSMITH)
                || profession.is(VillagerProfession.FLETCHER);
        if (isWeaponsmithOrFletcher && this.random.nextFloat() < 0.50f) {
            this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
        } else {
            this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.TRIDENT));
        }
        this.setDropChance(EquipmentSlot.MAINHAND, 0.085f);
        this.setCursed(cursed);
    }

    /**
     * Adds additional save data to the entity's data output.
     *
     * @param output The output object to write data to.
     */
    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("isCursed", this.isCursed());
        output.putLong("lastRestockTime", lastRestockTime);
    }

    /**
     * Reads additional save data from the input object.
     *
     * @param input The input object containing saved data.
     */
    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.setCursed(input.getBooleanOr("isCursed", false));
        lastRestockTime = input.getLongOr("lastRestockTime", 0);
    }

    /**
     * Checks if a given entity is a valid leader for combat purposes.
     * This check is stricter than the general linkage check, focusing on combat
     * readiness.
     *
     * @param leader The entity being checked as a potential combat leader.
     * @return true if the leader is valid for combat, false otherwise.
     */
    public static boolean canBeLeader(LivingEntity leader) {
        if (leader == null || !leader.isAlive() || leader.isRemoved()) {
            return false;
        }

        if (leader instanceof Player player && !player.isSpectator()) {
            return CaveVillager.hasWeaponInAnyHand(player);
        }

        return false;
    }
}
