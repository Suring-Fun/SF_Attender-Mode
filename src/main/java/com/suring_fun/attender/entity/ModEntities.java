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

public class ModEntities {
        public static final Identifier ATTENDER_ID = Identifier.fromNamespaceAndPath("sf_attender_mode", "attender");
        public static final ResourceKey<EntityType<?>> ATTENDER_KEY = ResourceKey.create(Registries.ENTITY_TYPE,
                        ATTENDER_ID);

        public static final EntityType<AttenderMob> ATTENDER = Registry.register(
                        BuiltInRegistries.ENTITY_TYPE,
                        ATTENDER_KEY,
                        EntityType.Builder.of(AttenderMob::new, MobCategory.MONSTER)
                                        .sized(0.7f, 0.7f)
                                        .build(ATTENDER_KEY));

        public static final Identifier NETHER_ATTENDER_ID = Identifier.fromNamespaceAndPath("sf_attender_mode",
                        "nether_attender");
        public static final ResourceKey<EntityType<?>> NETHER_ATTENDER_KEY = ResourceKey.create(Registries.ENTITY_TYPE,
                        NETHER_ATTENDER_ID);

        public static final EntityType<NetherAttenderMob> NETHER_ATTENDER = Registry.register(
                        BuiltInRegistries.ENTITY_TYPE,
                        NETHER_ATTENDER_KEY,
                        EntityType.Builder.of(NetherAttenderMob::new, MobCategory.MONSTER)
                                        .sized(0.7f, 0.7f)
                                        .fireImmune()
                                        .build(NETHER_ATTENDER_KEY));

        public static final Identifier END_ATTENDER_ID = Identifier.fromNamespaceAndPath("sf_attender_mode",
                        "end_attender");
        public static final ResourceKey<EntityType<?>> END_ATTENDER_KEY = ResourceKey.create(Registries.ENTITY_TYPE,
                        END_ATTENDER_ID);

        public static final EntityType<EndAttenderMob> END_ATTENDER = Registry.register(
                        BuiltInRegistries.ENTITY_TYPE,
                        END_ATTENDER_KEY,
                        EntityType.Builder.of(EndAttenderMob::new, MobCategory.MONSTER)
                                        .sized(0.7f, 0.7f)
                                        .build(END_ATTENDER_KEY));

        public static final Identifier WATER_ATTENDER_ID = Identifier.fromNamespaceAndPath("sf_attender_mode",
                        "water_attender");
        public static final ResourceKey<EntityType<?>> WATER_ATTENDER_KEY = ResourceKey.create(Registries.ENTITY_TYPE,
                        WATER_ATTENDER_ID);

        public static final EntityType<WaterAttenderMob> WATER_ATTENDER = Registry.register(
                        BuiltInRegistries.ENTITY_TYPE,
                        WATER_ATTENDER_KEY,
                        EntityType.Builder.of(WaterAttenderMob::new, MobCategory.MONSTER)
                                        .sized(0.7f, 0.7f)
                                        .build(WATER_ATTENDER_KEY));

        public static final Identifier CAVE_VILLAGER_ID = Identifier.fromNamespaceAndPath("sf_attender_mode",
                        "cave_villager");
        public static final ResourceKey<EntityType<?>> CAVE_VILLAGER_KEY = ResourceKey.create(Registries.ENTITY_TYPE,
                        CAVE_VILLAGER_ID);

        public static final EntityType<CaveVillager> CAVE_VILLAGER = Registry.register(
                        BuiltInRegistries.ENTITY_TYPE,
                        CAVE_VILLAGER_KEY,
                        EntityType.Builder.of(CaveVillager::new, MobCategory.MISC)
                                        .sized(0.6f, 1.95f)
                                        .clientTrackingRange(10)
                                        .build(CAVE_VILLAGER_KEY));

        public static final ResourceKey<Biome> BLASTED_WASTES_KEY = ResourceKey.create(
                        Registries.BIOME,
                        Identifier.fromNamespaceAndPath("sf_attender_mode", "blasted_wastes"));

        private static <T extends AttenderMob> void registerAttender(EntityType<T> type) {
                FabricDefaultAttributeRegistry.register(type, AttenderMob.createAttributes());

                SpawnPlacements.register(
                                type,
                                SpawnPlacementTypes.ON_GROUND,
                                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                                (entityType, level, reason, pos, random) -> level.getDifficulty() != Difficulty.PEACEFUL
                                                && Mob.checkMobSpawnRules(entityType, level, reason, pos, random));
        }

        public static void register() {
                registerAttender(ATTENDER);
                registerAttender(NETHER_ATTENDER);
                registerAttender(END_ATTENDER);

                FabricDefaultAttributeRegistry.register(CAVE_VILLAGER, CaveVillager.createAttributes());

                FabricDefaultAttributeRegistry.register(WATER_ATTENDER, AttenderMob.createAttributes());
                SpawnPlacements.register(
                                WATER_ATTENDER,
                                SpawnPlacementTypes.IN_WATER,
                                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                                (type, level, reason, pos, random) -> level.getDifficulty() != Difficulty.PEACEFUL
                                                && level.getFluidState(pos).is(net.minecraft.tags.FluidTags.WATER));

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

                BiomeModifications.addSpawn(
                                BiomeSelectors.foundInOverworld(),
                                MobCategory.MONSTER,
                                WATER_ATTENDER,
                                80,
                                1,
                                2);

        }
}
