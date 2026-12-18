package com.suring_fun.attender.item;

import com.suring_fun.attender.entity.ModEntities;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;

/**
 * Manages the registration of custom items related to the Attender mod,
 * including spawn eggs for various Attender variants and utility items like the Blasted Compass.
 */
public class ModItems {
    // ==================== FIELDS ====================
    /**
     * Identifier for the standard Attender spawn egg item.
     */
    public static final Identifier ATTENDER_EGG_ID = Identifier.fromNamespaceAndPath("sf_attender_mode",
            "attender_spawn_egg");
    /**
     * ResourceKey used for registering the standard Attender spawn egg item.
     */
    public static final ResourceKey<Item> ATTENDER_EGG_KEY = ResourceKey.create(Registries.ITEM, ATTENDER_EGG_ID);

    /**
     * The registered Attender spawn egg item, used to spawn the base Attender entity.
     */
    public static final Item ATTENDER_SPAWN_EGG = Registry.register(
            BuiltInRegistries.ITEM,
            ATTENDER_EGG_KEY,
            new SpawnEggItem(new Item.Properties().setId(ATTENDER_EGG_KEY).spawnEgg(ModEntities.ATTENDER)));

    /**
     * Identifier for the Nether Attender spawn egg item.
     */
    public static final Identifier NETHER_ATTENDER_EGG_ID = Identifier.fromNamespaceAndPath("sf_attender_mode",
            "nether_attender_spawn_egg");
    /**
     * ResourceKey used for registering the Nether Attender spawn egg item.
     */
    public static final ResourceKey<Item> NETHER_ATTENDER_EGG_KEY = ResourceKey.create(Registries.ITEM,
            NETHER_ATTENDER_EGG_ID);

    /**
     * The registered Nether Attender spawn egg item, used to spawn the Nether Attender entity.
     */
    public static final Item NETHER_ATTENDER_SPAWN_EGG = Registry.register(
            BuiltInRegistries.ITEM,
            NETHER_ATTENDER_EGG_KEY,
            new SpawnEggItem(new Item.Properties().setId(NETHER_ATTENDER_EGG_KEY)
                    .spawnEgg(ModEntities.NETHER_ATTENDER)));

    /**
     * Identifier for the End Attender spawn egg item.
     */
    public static final Identifier END_ATTENDER_EGG_ID = Identifier.fromNamespaceAndPath("sf_attender_mode",
            "end_attender_spawn_egg");
    /**
     * ResourceKey used for registering the End Attender spawn egg item.
     */
    public static final ResourceKey<Item> END_ATTENDER_EGG_KEY = ResourceKey.create(Registries.ITEM,
            END_ATTENDER_EGG_ID);

    /**
     * The registered End Attender spawn egg item, used to spawn the End Attender entity.
     */
    public static final Item END_ATTENDER_SPAWN_EGG = Registry.register(
            BuiltInRegistries.ITEM,
            END_ATTENDER_EGG_KEY,
            new SpawnEggItem(new Item.Properties().setId(END_ATTENDER_EGG_KEY)
                    .spawnEgg(ModEntities.END_ATTENDER)));

    /**
     * Identifier for the Water Attender spawn egg item.
     */
    public static final Identifier WATER_ATTENDER_EGG_ID = Identifier.fromNamespaceAndPath("sf_attender_mode",
            "water_attender_spawn_egg");
    /**
     * ResourceKey used for registering the Water Attender spawn egg item.
     */
    public static final ResourceKey<Item> WATER_ATTENDER_EGG_KEY = ResourceKey.create(Registries.ITEM,
            WATER_ATTENDER_EGG_ID);

    /**
     * The registered Water Attender spawn egg item, used to spawn the Water Attender entity.
     */
    public static final Item WATER_ATTENDER_SPAWN_EGG = Registry.register(
            BuiltInRegistries.ITEM,
            WATER_ATTENDER_EGG_KEY,
            new SpawnEggItem(new Item.Properties().setId(WATER_ATTENDER_EGG_KEY)
                    .spawnEgg(ModEntities.WATER_ATTENDER)));

    /**
     * Identifier for the Blasted Compass item, which points to the Blasted Wastes biome.
     */
    public static final Identifier BLASTED_COMPASS_ID = Identifier.fromNamespaceAndPath("sf_attender_mode",
            "blasted_compass");
    /**
     * ResourceKey used for registering the Blasted Compass item.
     */
    public static final ResourceKey<Item> BLASTED_COMPASS_KEY = ResourceKey.create(Registries.ITEM,
            BLASTED_COMPASS_ID);

    /**
     * The registered Blasted Compass item, which is a non-stackable utility item.
     */
    public static final Item BLASTED_COMPASS = Registry.register(
            BuiltInRegistries.ITEM,
            BLASTED_COMPASS_KEY,
            new BlastedCompassItem(new Item.Properties().setId(BLASTED_COMPASS_KEY).stacksTo(1)));

    /**
     * Identifier for the Cave Villager spawn egg item.
     */
    public static final Identifier CAVE_VILLAGER_EGG_ID = Identifier.fromNamespaceAndPath("sf_attender_mode",
            "cave_villager_spawn_egg");
    /**
     * ResourceKey used for registering the Cave Villager spawn egg item.
     */
    public static final ResourceKey<Item> CAVE_VILLAGER_EGG_KEY = ResourceKey.create(Registries.ITEM,
            CAVE_VILLAGER_EGG_ID);

    /**
     * The registered Cave Villager spawn egg item, used to spawn subterranean villagers.
     */
    public static final Item CAVE_VILLAGER_SPAWN_EGG = Registry.register(
            BuiltInRegistries.ITEM,
            CAVE_VILLAGER_EGG_KEY,
            new SpawnEggItem(new Item.Properties().setId(CAVE_VILLAGER_EGG_KEY)
                    .spawnEgg(ModEntities.CAVE_VILLAGER)));

    // ==================== METHODS ====================
    /**
     * Registers all custom items and adds them to the appropriate creative tabs in the game.
     */
    public static void register() {
        // Register Attender and Cave Villager spawn eggs to the Spawn Eggs creative tab.
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(creativeTab -> {
                creativeTab.accept(ATTENDER_SPAWN_EGG);
                creativeTab.accept(NETHER_ATTENDER_SPAWN_EGG);
                creativeTab.accept(END_ATTENDER_SPAWN_EGG);
                creativeTab.accept(WATER_ATTENDER_SPAWN_EGG);
                creativeTab.accept(CAVE_VILLAGER_SPAWN_EGG);
        });

        // Register the Blasted Compass to the Tools and Utilities creative tab.
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(tab -> {
                tab.accept(BLASTED_COMPASS);
        });
    }
}
