package com.suring_fun.attender.entity.cave_villager;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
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
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import com.suring_fun.attender.entity.attender.AttenderMob;
import com.suring_fun.attender.entity.attender.DoorUtils;
import com.suring_fun.attender.generators.ModLanguageSupply;
import com.suring_fun.attender.generators.NameTranslatorSeq;
import com.suring_fun.attender.generators.NameTranslatorSeq.Lang;

/**
 * Represents a Villager entity that can act as a RangedAttackMob, specifically
 * designed for cave environments. This entity features unique AI behaviors
 * related to
 * navigating passages, opening/closing doors, and forming a militia when
 * cursed.
 */
public class CaveVillager extends Villager implements RangedAttackMob {

    /**
     * Maximum combat range for a leader when checking for nearby targets.
     */
    private final float MAX_COMBAT_RANGE_FROM_LEADER = 16.0f;
    /**
     * Squared value of MAX_COMBAT_RANGE_FROM_LEADER for efficient distance checks.
     */
    private final float MAX_COMBAT_RANGE_FROM_LEADER_SQRT = MAX_COMBAT_RANGE_FROM_LEADER * MAX_COMBAT_RANGE_FROM_LEADER;

    /**
     * EntityDataAccessor used to store whether this villager is cursed.
     */
    private static final EntityDataAccessor<Boolean> DATA_CURSED = SynchedEntityData.defineId(
            CaveVillager.class, EntityDataSerializers.BOOLEAN);

    private static final EntityDataAccessor<Long> DATA_DISPLAY_SEED = SynchedEntityData.defineId(
            CaveVillager.class, EntityDataSerializers.LONG);

    /**
     * Stores the positions of doors and trapdoors that this villager has opened,
     * ensuring they are closed behind him when he moves away.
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
     * Flag indicating whether a player is nearby, used to gate AI activity.
     */
    private boolean isPlayerNearby = false;

    /**
     * Updates the AI state every tick. This method checks for player proximity
     * and manages the villager's activity based on whether a player is present.
     */
    @Override
    public void aiStep() {
        // Check for player proximity every 20 ticks (once per second) to save
        // processing.
        if ((this.tickCount % 20) == 0 && !this.level().isClientSide()) {
            this.isPlayerNearby = this.getTarget() != null
                    || MilitiaNodeUtils.getLeaderSafe((MilitiaNode) this) != null
                    || this.isTrading()
                    || this.level().getNearestPlayer(this, 32.0) != null;
        }

        // If no player is nearby and we are on the server side, the villager enters a
        // passive state.
        if (!this.level().isClientSide() && !this.isPlayerNearby) {
            return;
        }

        super.aiStep();
    }

    /**
     * Creates the custom navigation path used by this entity, allowing for
     * specialized movement.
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
     * Defines synchronized entity data for this entity, including the curse status.
     *
     * @param builder The builder to configure synchronized data.
     */
    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_CURSED, false);
        builder.define(DATA_DISPLAY_SEED, 0L);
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
                // Remove from militia structure if the curse is removed.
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
        // Vanilla villager AI packets are not loaded in empty worlds, so no action is
        // taken here.
    }

    /**
     * Gets the maximum distance the entity can fall from.
     *
     * @return The maximum fall distance.
     */
    @Override
    public int getMaxFallDistance() {
        // Set to 2 to allow safe exiting of 1.5 block fences, but prevent cliff jumps.
        return 2;
    }

    /**
     * Determines if this entity can be pushed by another entity.
     *
     * @return true if the entity can be pushed, false otherwise.
     */
    @Override
    public boolean isPushable() {
        // Cursed leaders cannot be pushed if they have a target and are not yet
        // finished navigating.
        if (this.isCursed() && MilitiaNodeUtils.getLeaderSafe((MilitiaNode) this) != null && this.getTarget() == null
                && !this.getNavigation().isDone()) {
            return false;
        }
        return super.isPushable();
    }

    /**
     * Removes the entity from the world, ensuring it is ejected from any militia
     * structure first.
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
        // If custom navigation is active and we are climbing a ladder, handle movement
        // specially.
        if (this.isEffectiveAi() && this.getNavigation() instanceof CaveVillagerNavigation nav) {
            Vec3 ladderVel = nav.getLadderClimbVelocity();
            if (ladderVel != null) {
                super.travel(travelVector);
                this.setDeltaMovement(ladderVel);
                this.fallDistance = 0.0F;

                // If pushed into a ledge exit while climbing upwards, force a jump onto the
                // floor.
                if (this.horizontalCollision && ladderVel.y >= 0.0) {
                    this.getJumpControl().jump();
                }
                return;
            }
        }
        super.travel(travelVector);
    }

    /**
     * Custom AI step executed on the server side, overriding default logic to
     * handle
     * complex interactions like target management and passage manipulation.
     *
     * @param level The server level.
     */
    @Override
    public void customServerAiStep(ServerLevel level) {

        // If cursed and targeting a player, reset aggression if the player is holding a
        // weapon.
        if (this.isCursed() && this.getTarget() != null) {
            LivingEntity currentTarget = this.getTarget();

            if (currentTarget instanceof Player player && canBeLeader(player)) {
                this.setTarget(null);
            }
        }

        // Always attempt to close previously opened doors/passages, even when the
        // entity is idle.
        if (!this.openedPassages.isEmpty()) {
            closePassedDoorsAndTrapdoors(level);
        }

        // Optimization: Slow down navigation updates if no target is present and no
        // player is nearby.
        if (this.getTarget() == null && MilitiaNodeUtils.getLeaderSafe((MilitiaNode) this) == null
                && (this.tickCount & 3) != 0
                && level.getNearestPlayer(this, 48.0) == null) {
            return;
        }

        // Open doors and passages if the entity is moving or is currently climbing.
        if (!this.getNavigation().isDone() || this.onClimbable()) {
            openDoorsAndTrapdoorsNearby(level);
        }
    }

    /**
     * Attempts to open doors and trapdoors in the immediate vicinity of the entity.
     *
     * @param level The server level.
     */
    private void openDoorsAndTrapdoorsNearby(ServerLevel level) {
        BlockPos center = this.blockPosition();
        BlockPos front = center.relative(this.getDirection());

        // Check blocks in a 3x3 area around the entity's current position.
        for (int dy = -1; 2 >= dy; dy++) {
            tryOpenPassageAt(level, center.above(dy));
            if (1 >= dy) {
                tryOpenPassageAt(level, front.above(dy));
            }
        }
    }

    /**
     * Attempts to open a passage (DoorBlock or TrapDoorBlock) at a specific block
     * position.
     *
     * @param level The server level.
     * @param pos   The block position to check.
     */
    private void tryOpenPassageAt(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);

        // Handle DoorBlock opening
        if (state.getBlock() instanceof DoorBlock door
                && door.type().canOpenByHand()
                && !state.getValue(DoorBlock.OPEN)) {
            door.setOpen(this, level, state, pos, true);
            this.openedPassages.add(pos.immutable());
        }
        // Handle TrapDoorBlock opening
        else if (state.getBlock() instanceof TrapDoorBlock
                && !state.getValue(TrapDoorBlock.OPEN)) {
            // Use item interaction to trigger the trap door mechanism.
            state.useWithoutItem(level, null, new BlockHitResult(
                    Vec3.atCenterOf(pos), Direction.UP, pos, false));
            if (level.getBlockState(pos).getValue(TrapDoorBlock.OPEN)) {
                this.openedPassages.add(pos.immutable());
            }
        }
    }

    /**
     * Closes doors and trapdoors that were previously opened by this entity.
     *
     * @param level The server level.
     */
    private void closePassedDoorsAndTrapdoors(ServerLevel level) {
        Iterator<BlockPos> it = this.openedPassages.iterator();
        while (it.hasNext()) {
            BlockPos pos = it.next();
            // Only close if the entity is sufficiently far away (4.84 squared distance
            // check).
            if (4.84 > this.distanceToSqr(Vec3.atCenterOf(pos))) {
                continue;
            }

            BlockState state = level.getBlockState(pos);
            // Close DoorBlock
            if (state.getBlock() instanceof DoorBlock door && state.getValue(DoorBlock.OPEN)) {
                door.setOpen(this, level, state, pos, false);
            }
            // Close TrapDoorBlock
            else if (state.getBlock() instanceof TrapDoorBlock && state.getValue(TrapDoorBlock.OPEN)) {
                state.useWithoutItem(level, null, new BlockHitResult(
                        Vec3.atCenterOf(pos), Direction.UP, pos, false));
            }
            it.remove();
        }
    }

    /**
     * Stores the time of the last successful restock to enforce cooldown.
     */
    private long lastRestockTime = 0L;

    /**
     * Handles interaction with other mobs, specifically managing the villager's
     * restock cooldown.
     *
     * @param player The player interacting with the mob.
     * @param hand   The hand used for interaction.
     * @return The interaction result.
     */
    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        // Only process interaction if on server, alive, and not currently trading.
        if (!this.level().isClientSide() && this.isAlive() && !this.isTrading()) {
            long currentTime = this.level().getGameTime();
            // Check if 12000 ticks (10 minutes) have passed since the last restock.
            if (currentTime - this.lastRestockTime >= 12000L) {
                this.restock();
                this.lastRestockTime = currentTime;
            }
        }
        return super.mobInteract(player, hand);
    }

    /**
     * Registers the AI goals for this entity, ensuring custom goals are set up.
     */
    @Override
    protected void registerGoals() {
        this.rebuildAiGoals();
    }

    /**
     * Rebuild and set the AI goals based on the current state, including curse
     * status and held items.
     */
    public void rebuildAiGoals() {
        this.goalSelector.removeAllGoals(g -> true);
        this.targetSelector.removeAllGoals(g -> true);

        boolean hasBow = this.getMainHandItem().is(Items.BOW);

        // 0: Basic survival goal.
        this.goalSelector.addGoal(0, new FloatGoal(this));

        // 1: Avoidance goal.
        if (this.isCursed()) {
            // Cursed villagers avoid AttenderMobs that are dying or have high swell ticks.
            this.goalSelector.addGoal(1, new AvoidEntityGoal<>(this, AttenderMob.class, 8.0f, 0.65, 0.8, (target) -> {
                var attender = (AttenderMob) target;
                return attender.isDyingBrick() || (attender.getSwellTicks() > 20);
            }));
        } else {
            // Normal villagers avoid AttenderMobs that are dying or have moderate swell
            // ticks.
            this.goalSelector.addGoal(1, new AvoidEntityGoal<>(this, AttenderMob.class, 8.0f, 0.65, 0.8, (target) -> {
                var attender = (AttenderMob) target;
                return !hasBow || attender.isDyingBrick() || (attender.getSwellTicks() > 15);
            }));
        }
        // 2: Combat goal (Bow attack or Melee attack).
        if (hasBow) {
            this.goalSelector.addGoal(2, new VillagerBowAttackGoal(this, 0.8, 25, 15.0f));
        } else {
            this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 0.7, true));
        }
        // 3: Militia formation goal (only for cursed villagers).
        if (this.isCursed()) {
            this.goalSelector.addGoal(3, new FollowMilitiaGoal(this, 0.75, 12.0, 2.0));
        }
        // 4: Interaction goal (interact with random blocks).
        this.goalSelector.addGoal(4, new InteractWithRandomBlockGoal(this));
        // 5–7: Look at player and wander randomly.
        this.goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 8.0f));
        // Goal 6 (WaterAvoidingRandomStrollGoal) is commented out.
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));

        // --- SELECTION OF TARGETS (targetSelector) ---
        // Target 1: HurtByTargetGoal (alerts others when damaged).
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this, CaveVillager.class).setAlertOthers());

        if (this.isCursed()) {
            // Cursed villagers target other non-cursed villagers or players who are not
            // leaders.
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
                        // Check range relative to the militia leader.
                        if (leader != null && leader.isAlive()) {
                            if (target.distanceToSqr(leader) > (MAX_COMBAT_RANGE_FROM_LEADER_SQRT)) {
                                return false;
                            }
                        }
                        return true;
                    }));
        } else if (hasBow) {
            // Normal villagers with bows target AttenderMobs that are not in their final
            // stage.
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
     * Checks if a given ItemStack represents a recognized melee weapon.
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
     * Performs a ranged attack using a bow, calculating trajectory and applying
     * velocity.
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
        // Calculate vertical offset based on target height and arrow's initial Y.
        double dy = target.getY(0.3333333333333333) - arrow.getY();
        double dz = target.getZ() - this.getZ();
        double dist = Math.sqrt(dx * dx + dz * dz);
        // Shoot the arrow with adjusted velocity components.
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

        // Determine if the villager is a weaponsmith or fletcher to equip them
        // appropriately.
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
     * Adds additional save data to the entity's data output, preserving curse
     * status and restock time.
     *
     * @param output The output object to write data to.
     */
    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putLong("displaySeed", getDisplaySeed());
        output.putBoolean("isCursed", this.isCursed());
        output.putLong("lastRestockTime", lastRestockTime);
    }

    /**
     * Reads additional save data from the input object, restoring curse status and
     * restock time.
     *
     * @param input The input object containing saved data.
     */
    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setDisplaySeed(input.getLongOr("displaySeed", -1));
        setCursed(input.getBooleanOr("isCursed", false));
        lastRestockTime = input.getLongOr("lastRestockTime", 0);
    }

    /**
     * Checks if a given entity is a valid leader for combat purposes. This is a
     * strict check
     * ensuring the entity is alive, not a spectator, and holds a melee weapon.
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

    // RENDERING

    @Nullable
    private Component displayName; // Clinet dependable, no save.

    @Nullable
    private String displayLang;

    private long usedDisplaySeed;
    /**
     * Retrieves the seed used for deterministic generation of this entity's display name.
     *
     * @return the display seed stored in the entity's synchronized data
     */
    long getDisplaySeed() {
        return this.getEntityData().get(DATA_DISPLAY_SEED);
    }

    /**
     * Sets a new seed for generating this entity's display name and invalidates
     * the currently cached name so it will be regenerated on the next request.
     *
     * @param displaySeed the new seed value to synchronize across clients
     */
    public void setDisplaySeed(long displaySeed) {
        this.getEntityData().set(DATA_DISPLAY_SEED, displaySeed);
        displayName = null;
    }

    /**
     * Generates a formatted display name component for this cave villager based on its
     * current {@linkplain #getDisplaySeed() display seed} and state.
     * <p>
     * If the entity {@linkplain #isCursed() is cursed}, a red, non-italicized "patient"
     * identifier with a random 5-digit number is generated. Otherwise, a procedural name
     * is created and translated into the target language.
     *
     * @param lang the Minecraft language code (e.g., {@code "en_us"}, {@code "ru_ru"}, {@code "rpr"})
     * @return the newly constructed {@link Component} representing the entity's name
     */
    private Component createDisplayName(String lang) {
        long displaySeed = getDisplaySeed();
        var random = RandomSource.create(displaySeed);
        if (this.isCursed()) {
            int patientNumber = random.nextIntBetweenInclusive(10000, 99999);
            return Component.translatable(
                    "entity.sf_attender_mode.cave_villager.cursed_name",
                    String.valueOf(patientNumber)).setStyle(Style.EMPTY.withColor(0xFF5555).withItalic(false));
        }

        var name = CaveVillagerNames.NAMES.generate(random, 4, 16);
        NameTranslatorSeq.Lang langObj;

        switch (lang) {
            case "ru_ru":
                langObj = Lang.RU_RU;
                break;

            case "rpr":
                langObj = Lang.RPR;
                break;

            default:
                langObj = Lang.EN_US;
                break;
        }

        name = CaveVillagerNames.LLM_TRANSLATOR.translate(name, langObj);
        return Component.literal(name);
    }

    /**
     * Returns the display name of this entity for client-side rendering.
     * <p>
     * If a custom name (e.g., via a Name Tag) is assigned, it takes precedence.
     * Otherwise, returns a cached procedurally generated name, regenerating it only
     * if the cache is empty or if the active language or display seed has changed.
     *
     * @return the {@link Component} to render as the entity's display name
     */
    @Override
    public Component getDisplayName() {
        // Client-side rendering.
        var customName = getCustomName();
        if (customName != null) {
            return customName;
        }

        var lang = ModLanguageSupply.getLanguage();
        var displaySeed = getDisplaySeed();
        if (displayName == null || !Objects.equals(lang, displayLang) || usedDisplaySeed != displaySeed) {
            displayName = createDisplayName(lang);
            displayLang = lang;
            usedDisplaySeed = displaySeed;
        }

        return displayName;
    }
}
