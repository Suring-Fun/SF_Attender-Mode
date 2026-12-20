package com.suring_fun.attender;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import net.minecraft.world.level.BaseSpawner;
import net.minecraft.world.level.biome.Biome;

import java.io.IOException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.suring_fun.attender.biome.blasted_wastes.BlastedWastesRegenHandler;
import com.suring_fun.attender.block.ModBlocks;
import com.suring_fun.attender.entity.ModEntities;
import com.suring_fun.attender.entity.attender.AttenderMob;
import com.suring_fun.attender.entity.cave_villager.CaveVillager;
import com.suring_fun.attender.entity.cave_villager.CaveVillagerNames;
import com.suring_fun.attender.entity.cave_villager.GlobalFollowMilitiaCalculator;
import com.suring_fun.attender.item.ModItems;
import com.suring_fun.attender.loot.TowerChestPoolEntry;
import com.suring_fun.attender.mixin.MobAccessor;
import com.suring_fun.attender.worldgen.UndergroundHouseFeature;
import com.suring_fun.attender.worldgen.UndergroundRailBridgeFeature;
import com.suring_fun.attender.worldgen.WoodenSpiralTowerFeature;

/**
 * ModInitializer for the SF Attender Mode mod.
 * This class handles the initialization of the mod, registering blocks, entities, items,
 * and setting up custom game logic via server entity events and loot table modifications.
 */
public class SF_AttenderMode implements ModInitializer {
    // ==================== FIELDS ====================
    /** The unique identifier for the mod. */
    public static final String MOD_ID = "sf_attender_mode";

    /**
     * Resource key for the Blasted Wastes biome.
     */
    public static final ResourceKey<Biome> BLASTED_WASTES = ResourceKey.create(
            Registries.BIOME,
            Identifier.fromNamespaceAndPath("sf_attender_mode", "blasted_wastes"));

    /**
     * Logger used to write text to the console and the log file.
     * It is considered best practice to use your mod id as the logger's name.
     * That way, it's clear which mod wrote info, warnings, and errors.
     */
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    // ==================== METHODS ====================

    /**
     * Initializes the mod by registering all necessary components.
     * This method is called when the mod is loaded by Minecraft.
     */
    @Override
    public void onInitialize() {
        // This code runs as soon as Minecraft is in a mod-load-ready state.
        // However, some things (like resources) may still be uninitialized.
        // Proceed with mild caution.

        LOGGER.info("Attender mod is initializing..");
        ModBlocks.register();
        ModEntities.register();
        ModItems.register();

        // Register custom features for world generation
        Registry.register(
                BuiltInRegistries.FEATURE_TYPE,
                id("wooden_spiral_tower"),
                WoodenSpiralTowerFeature.CODEC);
        Registry.register(
                BuiltInRegistries.FEATURE_TYPE,
                id("underground_rail_bridge"),
                UndergroundRailBridgeFeature.CODEC);

        Registry.register(
                BuiltInRegistries.FEATURE_TYPE,
                id("underground_house"),
                UndergroundHouseFeature.CODEC);

        // Register custom loot pool entry
        Registry.register(
                BuiltInRegistries.LOOT_POOL_ENTRY_TYPE,
                id("tower_chest"),
                TowerChestPoolEntry.CODEC);

        // Register server entity events to handle mob AI and behavior
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (entity instanceof PathfinderMob mob && !(entity instanceof CaveVillager)) {
                // 1. Flee when an Attender is fusing or falling as a brick
                ((MobAccessor) mob).sf_getGoalSelector().addGoal(1, new AvoidEntityGoal<>(
                        mob,
                        AttenderMob.class,
                        8.0f,
                        1.2,
                        1.5,
                        target -> target instanceof AttenderMob attender
                                && (attender.isDyingBrick() || attender.getSwellTicks() > 0)));

                // 2. Skeletons hunt Attenders when not fleeing (priority 3 = slightly lower
                // than Players at 2, or use 2 for equal priority)
                if (mob instanceof AbstractSkeleton || mob instanceof Enderman) {
                    ((MobAccessor) mob).sf_getTargetSelector().addGoal(
                            0,
                            new NearestAttackableTargetGoal<>(mob, AttenderMob.class, true));
                }

                if (mob instanceof AbstractSkeleton skeleton) {
                    // Equip a helmet in Blasted Wastes so Skeletons don't burn in daylight
                    if (world.getBiome(skeleton.blockPosition()).is(ModEntities.BLASTED_WASTES_KEY)
                            && skeleton.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty()) {
                        skeleton.setItemSlot(
                                net.minecraft.world.entity.EquipmentSlot.HEAD,
                                new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_HELMET));
                        skeleton.setDropChance(EquipmentSlot.HEAD, 0);
                    }
                }

                // Inside ServerEntityEvents.ENTITY_LOAD in SF_AttenderMode.java
                if (mob instanceof Enderman enderman) {
                    ((MobAccessor) mob).sf_getTargetSelector().addGoal(
                            0,
                            new NearestAttackableTargetGoal<>(
                                    enderman,
                                    AttenderMob.class,
                                    false,
                                    (target, lvl) -> target instanceof AttenderMob attender
                                            && !attender.isDyingBrick() && !attender.isSaddled()));

                }

            }
        });

        // Modify loot tables to add a chance for the Blasted Compass in certain structures
        net.fabricmc.fabric.api.loot.v3.LootTableEvents.MODIFY.register((key, tableBuilder, source, registries) -> {
            if (source.isBuiltin()
                    && (key.equals(net.minecraft.world.level.storage.loot.BuiltInLootTables.RUINED_PORTAL) ||
                            key.equals(net.minecraft.world.level.storage.loot.BuiltInLootTables.SIMPLE_DUNGEON) ||
                            key.equals(net.minecraft.world.level.storage.loot.BuiltInLootTables.DESERT_PYRAMID) ||
                            key.equals(net.minecraft.world.level.storage.loot.BuiltInLootTables.ABANDONED_MINESHAFT))) {
                net.minecraft.world.level.storage.loot.LootPool.Builder pool = net.minecraft.world.level.storage.loot.LootPool
                        .lootPool()
                        .when(net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition
                                .randomChance(0.25f))
                        .add(net.minecraft.world.level.storage.loot.entries.LootItem
                                .lootTableItem(ModItems.BLASTED_COMPASS));

                tableBuilder.pool(pool.build());
            }
        });

        // Register the regeneration handler for the Blasted Wastes biome
        BlastedWastesRegenHandler.register();

        // Registers default instance of GlobalFollowMilitiaCalculator to
        // handle CaveVillager movenment.
        GlobalFollowMilitiaCalculator.registerDefault();
        
        try {
                CaveVillagerNames.register();
        } catch (IOException e) {
                LOGGER.error("CaveVillagerNames can't load LLM. Entire game can crash.", e);;
        }

        LOGGER.info("DONE!");
    }

    /**
     * Generates a unique Identifier for a given path within the mod's namespace.
     *
     * @param path The path segment to append to the mod ID.
     * @return The constructed Identifier.
     */
    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }
}
