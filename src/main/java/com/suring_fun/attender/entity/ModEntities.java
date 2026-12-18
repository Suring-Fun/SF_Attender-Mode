package com.suring_fun.attender.entity;

import com.suring_fun.attender.entity.attender.AttenderMob;
import com.suring_fun.attender.entity.attender.EndAttenderMob;
import com.suring_fun.attender.entity.attender.NetherAttenderMob;
import com.suring_fun.attender.entity.attender.WaterAttenderMob;
import com.suring_fun.attender.entity.cave_villager.CaveVillager;

import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Manages the registration and configuration of custom Attender mobs and related entities
 * for the mod, including entity types, attributes, and biome spawning rules.
 */
public class ModEntities {
    // ==================== FIELDS ====================
    /** The identifier for the standard Attender mob entity type. */
    public static final Identifier ATTENDER_ID = Identifier.fromNamespaceAndPath("sf_attender_mode", "attender");
    /** The ResourceKey for the Attender entity type. */
    public static final ResourceKey<EntityType<?>> ATTENDER_KEY = ResourceKey.create(Registries.ENTITY_TYPE,
            ATTENDER_ID);

    /** The identifier for the Nether Attender mob entity type. */
    public static final Identifier NETHER_ATTENDER_ID = Identifier.fromNamespaceAndPath("sf_attender_mode",
            "nether_attender");
    /** The ResourceKey for the Nether Attender entity type. */
    public static final ResourceKey<EntityType<?>> NETHER_ATTENDER_KEY = ResourceKey.create(Registries.ENTITY_TYPE,
            NETHER_ATTENDER_ID);

    /** The identifier for the End Attender mob entity type. */
    public static final Identifier END_ATTENDER_ID = Identifier.fromNamespaceAndPath("sf_attender_mode",
            "end_attender");
    /** The ResourceKey for the End Attender entity type. */
    public static final ResourceKey<EntityType<?>> END_ATTENDER_KEY = ResourceKey.create(Registries.ENTITY_TYPE,
            END_ATTENDER_ID);

    /** The identifier for the Water Attender mob entity type. */
    public static final Identifier WATER_ATTENDER_ID = Identifier.fromNamespaceAndPath("sf_attender_mode",
            "water_attender");
    /** The ResourceKey for the Water Attender entity type. */
    public static final ResourceKey<EntityType<?>> WATER_ATTENDER_KEY = ResourceKey.create(Registries.ENTITY_TYPE,
            WATER_ATTENDER_ID);

    /** The identifier for the Cave Villager entity type. */
    public static final Identifier CAVE_VILLAGER_ID = Identifier.fromNamespaceAndPath("sf_attender_mode",
            "cave_villager");
    /** The ResourceKey for the CaveVillager entity type. */
    public static final ResourceKey<EntityType<?>> CAVE_VILLAGER_KEY = ResourceKey.create(Registries.ENTITY_TYPE,
            CAVE_VILLAGER_ID);

    /** The ResourceKey for the Biome identified as "blasted_wastes". */
    public static final ResourceKey<Biome> BLASTED_WASTES_KEY = ResourceKey.create(
            Registries.BIOME,
            Identifier.fromNamespaceAndPath("sf_attender_mode", "blasted_wastes"));

    // ==================== METHODS ====================

    /**
     * Registers the AttenderMob entity type.
     * @return The registered EntityType for AttenderMob.
     */
    public static final EntityType<AttenderMob> ATTENDER = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            ATTENDER_KEY,
            EntityType.Builder.of(AttenderMob::new, MobCategory.MONSTER)
                    .sized(0.7f, 0.7f)
                    .build(ATTENDER_KEY));

    /**
     * Registers the NetherAttenderMob entity type.
     * @return The registered EntityType for NetherAttenderMob.
     */
    public static final EntityType<NetherAttenderMob> NETHER_ATTENDER = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            NETHER_ATTENDER_KEY,
            EntityType.Builder.of(NetherAttenderMob::new, MobCategory.MONSTER)
                    .sized(0.7f, 0.7f)
                    .fireImmune()
                    .build(NETHER_ATTENDER_KEY));

    /**
     * Registers the EndAttenderMob entity type.
     * @return The registered EntityType for EndAttenderMob.
     */
    public static final EntityType<EndAttenderMob> END_ATTENDER = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            END_ATTENDER_KEY,
            EntityType.Builder.of(EndAttenderMob::new, MobCategory.MONSTER)
                    .sized(0.7f, 0.7f)
                    .build(END_ATTENDER_KEY));

    /**
     * Registers the WaterAttenderMob entity type.
     * @return The registered EntityType for WaterAttenderMob.
     */
    public static final EntityType<WaterAttenderMob> WATER_ATTENDER = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            WATER_ATTENDER_KEY,
            EntityType.Builder.of(WaterAttenderMob::new, MobCategory.MONSTER)
                    .sized(0.7f, 0.7f)
                    .build(WATER_ATTENDER_KEY));

    /**
     * Registers the CaveVillager entity type.
     * @return The registered EntityType for CaveVillager.
     */
    public static final EntityType<CaveVillager> CAVE_VILLAGER = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            CAVE_VILLAGER_KEY,
            EntityType.Builder.of(CaveVillager::new, MobCategory.MISC)
                    .sized(0.6f, 1.95f)
                    .clientTrackingRange(10)
                    .build(CAVE_VILLAGER_KEY));

    /**
     * Registers attributes and spawn placement rules for a given Attender entity type.
     *
     * @param type The EntityType to configure.
     * @param <T> The type of AttenderMob this method handles.
     */
    private static <T extends AttenderMob> void registerAttender(EntityType<T> type) {
        // Register custom attributes for the entity type.
        FabricDefaultAttributeRegistry.register(type, AttenderMob.createAttributes());

        // Register spawn placement rules for the entity type.
        SpawnPlacements.register(
                type,
                SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                (entityType, level, reason, pos, random) -> level.getDifficulty() != Difficulty.PEACEFUL
                        && Mob.checkMobSpawnRules(entityType, level, reason, pos, random));
    }

    /**
     * Initializes the registration process for all custom entities and biome modifications.
     */
    public static void register() {
        // Register standard Attender entities and their spawn rules.
        registerAttender(ATTENDER);
        registerAttender(NETHER_ATTENDER);
        registerAttender(END_ATTENDER);

        // Register attributes for the CaveVillager.
        FabricDefaultAttributeRegistry.register(CAVE_VILLAGER, CaveVillager.createAttributes());

        // Register attributes for the WaterAttender.
        FabricDefaultAttributeRegistry.register(WATER_ATTENDER, AttenderMob.createAttributes());

        // Register spawn placement rules for the WaterAttender, specifically in water.
        SpawnPlacements.register(
                WATER_ATTENDER,
                SpawnPlacementTypes.IN_WATER,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                (type, level, reason, pos, random) -> level.getDifficulty() != Difficulty.PEACEFUL
                        && level.getFluidState(pos).is(net.minecraft.tags.FluidTags.WATER));

        // Configure biome modifications for Attender mobs.
        BiomeModifications.addSpawn(
                BiomeSelectors.foundInOverworld(),
                MobCategory.MONSTER,
                ATTENDER,
                100,
                1,
                2);

        BiomeModifications.addSpawn(
                BiomeSelectors.foundInTheNether(),
                MobCategory.MONSTER,
                NETHER_ATTENDER,
                45,
                1,
                2);

        BiomeModifications.addSpawn(
                BiomeSelectors.foundInTheEnd(),
                MobCategory.MONSTER,
                END_ATTENDER,
                35,
                1,
                2);

        // Configure biome modifications for Water Attenders.
        BiomeModifications.addSpawn(
                BiomeSelectors.foundInOverworld(),
                MobCategory.MONSTER,
                WATER_ATTENDER,
                80,
                1,
                2);
    }
}
