package com.suring_fun.attender.entity;

import com.mojang.serialization.Dynamic;
import com.suring_fun.attender.AttenderMob;

import net.fabricmc.fabric.api.resource.v1.reloader.ResourceReloaderKeys.Server;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RangedBowAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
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
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.List;

public class CaveVillager extends Villager implements RangedAttackMob {

    private static final EntityDataAccessor<Boolean> DATA_CURSED = SynchedEntityData.defineId(
            CaveVillager.class, EntityDataSerializers.BOOLEAN);

    public CaveVillager(EntityType<? extends Villager> type, Level level) {
        super(type, level);
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        GroundPathNavigation nav = new GroundPathNavigation(this, level) {
            @Override
            protected PathFinder createPathFinder(int maxVisitedNodes) {
                this.nodeEvaluator = new WalkNodeEvaluator() {
                    @Override
                    public PathType getPathType(PathfindingContext context, int x, int y, int z) {
                        BlockPos pos = new BlockPos(x, y, z);
                        var state = context.getBlockState(pos);

                        // Проверяем: рельсы, трава/цветы/кнопки (без коллизии) или тонкий ковёр (высота
                        // <= 0.125)
                        boolean isPassableFloorDecor = state.is(BlockTags.RAILS)
                                || (!state.isAir()
                                        && state.getFluidState().isEmpty()
                                        && isFlatOrNoCollision(context, pos, state));

                        if (isPassableFloorDecor) {
                            BlockPos belowPos = pos.below();
                            var belowState = context.getBlockState(belowPos);
                            // Если под декором твёрдый пол — считаем клетку полностью проходимой (WALKABLE)
                            if (!belowState.getCollisionShape(context.level(), belowPos).isEmpty()) {
                                return PathType.WALKABLE;
                            }
                            return PathType.OPEN;
                        }
                        return super.getPathType(context, x, y, z);
                    }

                    private boolean isFlatOrNoCollision(PathfindingContext context, BlockPos pos,
                            net.minecraft.world.level.block.state.BlockState state) {
                        var shape = state.getCollisionShape(context.level(), pos);
                        return shape.isEmpty() || 0.15 >= shape.max(net.minecraft.core.Direction.Axis.Y);
                    }
                };
                this.nodeEvaluator.setCanPassDoors(true);
                this.nodeEvaluator.setCanOpenDoors(true);
                this.nodeEvaluator.setCanFloat(true);
                return new PathFinder(this.nodeEvaluator, maxVisitedNodes);
            }
        };
        nav.setCanOpenDoors(true);
        nav.setCanFloat(true);
        return nav;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Villager.createAttributes()
                .add(Attributes.ATTACK_DAMAGE, 5.0)
                .add(Attributes.FOLLOW_RANGE, 24.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_CURSED, false);
    }

    public boolean isCursed() {
        return this.getEntityData().get(DATA_CURSED);
    }

    public void setCursed(boolean cursed) {
        this.getEntityData().set(DATA_CURSED, cursed);
        if (!this.level().isClientSide()) {
            this.rebuildAiGoals();
        }
    }

    // Заглушаем ванильный Brain: не регистрируем расписания, поиск кроватей и
    // станков
    @Override
    public void refreshBrain(ServerLevel level) {
        // Пусто — ванильные AI-пакеты жителя не загружаются
    }

    @Override
    public int getMaxFallDistance() {
        return 1;
    }

    @Override
    public void customServerAiStep(ServerLevel level) {
        if (this.isCursed() && this.getTarget() != null) {
            LivingEntity currentTarget = this.getTarget();

            // 1. Сбрасываем агрессию, если игрок взял в руку оружие
            if (currentTarget instanceof Player player && hasWeaponInAnyHand(player)) {
                this.setTarget(null);
            }
            // 2. "Одёргиваем" бойца: если он в строю, но ушёл дальше 10 блоков от своего
            // ведущего (или цель убежала далеко от строя)
            else if (this.militiaAnchor != null && this.militiaAnchor.isAlive()) {
                double maxLeashDistSqr = 10.0 * 10.0; // Радиус, за который нельзя выбегать из строя
                if (this.distanceToSqr(this.militiaAnchor) > maxLeashDistSqr
                        || currentTarget.distanceToSqr(this.militiaAnchor) > maxLeashDistSqr) {
                    this.setTarget(null);
                    this.getNavigation().moveTo(this.militiaAnchor, 0.85); // Сразу разворачиваем к строю
                }
            }
        }

        if (this.getTarget() == null && this.militiaRank == 999 && (this.tickCount & 3) != 0
                && level.getNearestPlayer(this, 48.0) == null) {
            return;
        }
    }

    private long lastRestockTime = 0L;

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!this.level().isClientSide() && this.isAlive() && !this.isTrading()) {
            long currentTime = this.level().getGameTime();
            // Обновляем товары раз в 10 минут (12 000 тиков), если игрок открыл торговлю
            if (currentTime - this.lastRestockTime >= 12000L) {
                this.restock();
                this.lastRestockTime = currentTime;
            }
        }
        return super.mobInteract(player, hand);
    }

    @Override
    protected void registerGoals() {
        this.rebuildAiGoals();
    }

    public void rebuildAiGoals() {
        this.goalSelector.removeAllGoals(g -> true);
        this.targetSelector.removeAllGoals(g -> true);

        boolean hasBow = this.getMainHandItem().is(Items.BOW);

        // 0: Базовое выживание в воде
        this.goalSelector.addGoal(0, new FloatGoal(this));

        // 1: Умение открывать и закрывать за собой двери при ходьбе
        this.goalSelector.addGoal(1, new OpenDoorGoal(this, true));

        // 1: Побег от дронов (только у мирных жителей без лука)
        if (this.isCursed()) {
            this.goalSelector.addGoal(1, new AvoidEntityGoal<>(this, AttenderMob.class, 8.0f, 0.65, 0.8, (target) -> {
                var attender = (AttenderMob) target;
                return attender.isDyingBrick();
            }));
        } else {
            this.goalSelector.addGoal(1, new AvoidEntityGoal<>(this, AttenderMob.class, 8.0f, 0.65, 0.8, (target) -> {
                var attender = (AttenderMob) target;
                return !hasBow || attender.isDyingBrick();
            }));
        }

        // 2: Бой (стрельба из лука или атака копьём) — перебивает тусу мгновенно
        if (hasBow) {
            this.goalSelector.addGoal(2, new VillagerBowAttackGoal<CaveVillager>(this, 0.8, 25, 15.0f));
        } else {
            this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 0.7, true));
        }

        // 3: Построение в ополчение за игроком с оружием (цепочка)
        if (this.isCursed()) {
            this.goalSelector.addGoal(3, new FollowArmedMilitiaGoal(this, 0.75, 12.0, 2.0, 20));
        }

        // 3: "Вечная туса" — взаимодействие со случайными блоками в радиусе 5x5x5
        this.goalSelector.addGoal(4, new InteractWithRandomBlockGoal(this));

        // 4–5: Взгляд на игрока и фоновое брожение, когда рядом нет интересных блоков
        this.goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 8.0f));
        this.goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.45, 0.004f));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));

        // --- ВЫБОР ЦЕЛЕЙ (targetSelector) ---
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
                            return !hasWeaponInAnyHand(player);

                        // Если боец идёт в ополчении — не агримся на врагов, которые дальше 9 блоков от
                        // нашего ведущего
                        if (this.militiaAnchor != null && this.militiaAnchor.isAlive()) {
                            if (target.distanceToSqr(this.militiaAnchor) > 81.0) {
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

    // Поля для построения в цепочку ополчения
    private int militiaRank = 999;
    private net.minecraft.world.entity.LivingEntity militiaAnchor = null;
    private CaveVillager militiaFollower = null;

    public int getMilitiaRank() {
        return this.militiaRank;
    }

    public void setMilitiaRank(int rank) {
        this.militiaRank = rank;
    }

    public net.minecraft.world.entity.LivingEntity getMilitiaAnchor() {
        return this.militiaAnchor;
    }

    public void setMilitiaAnchor(net.minecraft.world.entity.LivingEntity anchor) {
        this.militiaAnchor = anchor;
    }

    public CaveVillager getMilitiaFollower() {
        return this.militiaFollower;
    }

    public void setMilitiaFollower(CaveVillager follower) {
        this.militiaFollower = follower;
    }

    public boolean isFollowerSlotFree(CaveVillager candidate) {
        if (this.militiaFollower == null || this.militiaFollower == candidate) {
            return true;
        }
        // Слот свободен, если прошлый ведомый погиб, перестал быть проклятым или ушёл
        // за другим
        return !this.militiaFollower.isAlive()
                || !this.militiaFollower.isCursed()
                || this.militiaFollower.getMilitiaAnchor() != this;
    }

    public static boolean hasWeaponInAnyHand(Player player) {
        return isMeleeWeapon(player.getMainHandItem())
                || isMeleeWeapon(player.getOffhandItem());
    }

    private static boolean isMeleeWeapon(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        // Охватывает все мечи, топоры, копья, булавы и трезубцы (включая модовые)
        return stack.is(ItemTags.WEAPON_ENCHANTABLE)
                || stack.is(ItemTags.SHARP_WEAPON_ENCHANTABLE)
                || stack.is(ItemTags.SWORDS)
                || stack.is(ItemTags.AXES);
    }

    // Реализация стрельбы из лука для RangedBowAttackGoal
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
     * Вызывается при спавне в UndergroundHouseFeature:
     * назначает профессию, торги, статус проклятия и выдаёт копьё или лук.
     */
    public void setupCaveVillager(ServerLevel level, Holder<VillagerProfession> profession,
            Holder<VillagerType> biomeType, boolean cursed) {
        VillagerData data = this.getVillagerData()
                .withType(biomeType)
                .withProfession(profession);
        this.setVillagerData(data);
        this.updateTrades(level);

        // Выдаём оружие: оружейнику или лучнику с шансом 50% — лук, остальным — копьё
        // (трезубец / копьё)
        boolean isWeaponsmithOrFletcher = profession.is(VillagerProfession.WEAPONSMITH)
                || profession.is(VillagerProfession.FLETCHER);

        if (isWeaponsmithOrFletcher && this.random.nextFloat() < 0.50f) {
            this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
        } else {
            // Если в 26.3 есть Items.IRON_SPEAR / Items.WOODEN_SPEAR — можно подставить его
            // вместо TRIDENT
            this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.TRIDENT));
        }
        // Не роняем оружие со 100% шансом при смерти (стандартный шанс дропа 8.5%)
        this.setDropChance(EquipmentSlot.MAINHAND, 0.085f);

        this.setCursed(cursed);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("cursed", this.isCursed());
        output.putLong("lastRestockTime", lastRestockTime);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.setCursed(input.getBooleanOr("cursed", false));
        lastRestockTime = input.getLongOr("lastRestockTime", 0);
    }
}
