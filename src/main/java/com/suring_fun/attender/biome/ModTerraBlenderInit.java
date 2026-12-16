package com.suring_fun.attender.biome;

import com.suring_fun.attender.biome.blasted_wastes.BlastedWastesRegion;

import net.minecraft.resources.Identifier;
import terrablender.api.Regions;
import terrablender.api.TerraBlenderApi;

/**
 * Implements the TerraBlenderApi interface to register custom regions during the initialization phase.
 */
public class ModTerraBlenderInit implements TerraBlenderApi {
    /**
     * Registers custom regions with the TerraBlender system when the API is initialized.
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
