package com.suring_fun.attender.biome.blasted_wastes;

import com.mojang.datafixers.util.Pair;
import com.suring_fun.attender.entity.ModEntities;

import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.Climate;
import terrablender.api.Region;
import terrablender.api.RegionType;

import java.util.function.Consumer;

/**
 * Represents a region within the TerraBlender system, specifically designed to modify biomes
 * within the Overworld dimension by replacing vanilla biomes with the Blasted Wastes biome.
 */
public class BlastedWastesRegion extends Region {
    /**
     * Constructs a new BlastedWastesRegion.
     *
     * @param name The identifier name for this region.
     * @param weight The weight associated with this region, influencing its generation probability.
     */
    public BlastedWastesRegion(Identifier name, int weight) {
        super(name, RegionType.OVERWORLD, weight);
    }

    /**
     * Adds biomes to this region, applying modifications based on the provided mapper.
     * This method is responsible for overriding vanilla biomes within this region to enforce the Blasted Wastes theme.
     *
     * @param registry The registry containing biome definitions.
     * @param mapper A consumer function used to map climate parameters to biome resource keys.
     */
    @Override
    public void addBiomes(Registry<Biome> registry, Consumer<Pair<Climate.ParameterPoint, ResourceKey<Biome>>> mapper) {
        this.addModifiedVanillaOverworldBiomes(mapper, builder -> {
            // Replaces standard Desert and Badlands biomes within this TerraBlender region
            // with the custom Blasted Wastes biome defined in ModEntities.
            builder.replaceBiome(Biomes.DESERT, ModEntities.BLASTED_WASTES_KEY);
            builder.replaceBiome(Biomes.BADLANDS, ModEntities.BLASTED_WASTES_KEY);
        });
    }
}
