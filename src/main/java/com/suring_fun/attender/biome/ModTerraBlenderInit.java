package com.suring_fun.attender.biome;

import com.suring_fun.attender.biome.blasted_wastes.BlastedWastesRegion;

import net.minecraft.resources.Identifier;
import terrablender.api.Regions;
import terrablender.api.TerraBlenderApi;

/**
 * Implements the TerraBlenderApi interface to register custom regions during the initialization phase.
 * This class is responsible for injecting custom biome logic into the world generation pipeline.
 */
public class ModTerraBlenderInit implements TerraBlenderApi {
    // ==================== FIELDS ====================

    // ==================== METHODS ====================

    /**
     * Registers custom regions with the TerraBlender system when the API is initialized.
     * This method sets up the Blasted Wastes region to be generated in the Overworld.
     *
     * @implNote The weight of 2 ensures the region is generated at a standard, full size without
     * taking over the entire world generation space.
     */
    @Override
    public void onTerraBlenderInitialized() {
        // Weight = 2 gives full, normal-sized regions without taking over the whole world
        Regions.register(new BlastedWastesRegion(
            Identifier.fromNamespaceAndPath("sf_attender_mode", "overworld"),
            2
        ));
    }
}
