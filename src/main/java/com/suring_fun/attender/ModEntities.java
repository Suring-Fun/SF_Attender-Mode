package com.suring_fun.attender;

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
import net.minecraft.world.entity.monster.Monster;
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
                    .sized(0.98f, 0.98f)
                    .build(ATTENDER_KEY));
    public static final ResourceKey<Biome> BLASTED_WASTES_KEY = ResourceKey.create(
            Registries.BIOME,
            Identifier.fromNamespaceAndPath("sf_attender_mode", "blasted_wastes"));

    public static void register() {
        FabricDefaultAttributeRegistry.register(ATTENDER, AttenderMob.createAttributes());

        SpawnPlacements.register(
                ATTENDER,
                SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                (type, level, reason, pos, random) -> {
                    // Allow daytime spawning inside your custom Blasted Wastes biome
                    if (level.getBiome(pos).is(BLASTED_WASTES_KEY)) {
                        return level.getDifficulty() != Difficulty.PEACEFUL
                                && Mob.checkMobSpawnRules(type, level, reason, pos, random);
                    }
                    // Everywhere else in the Overworld, require darkness (night / caves) like
                    // normal monsters
                    return Monster.checkMonsterSpawnRules(type, level, reason, pos, random);
                });

        BiomeModifications.addSpawn(
                BiomeSelectors.foundInOverworld(),
                MobCategory.MONSTER,
                ModEntities.ATTENDER,
                100, // (Vanilla Zombie/Creeper = 100, Enderman = 10)
                1,
                2);
    }

}
