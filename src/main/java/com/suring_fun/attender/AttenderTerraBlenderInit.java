package com.suring_fun.attender;

import net.minecraft.resources.Identifier;
import terrablender.api.Regions;
import terrablender.api.TerraBlenderApi;

public class AttenderTerraBlenderInit implements TerraBlenderApi {
    @Override
    public void onTerraBlenderInitialized() {
        // Weight = 2 gives full, normal-sized regions without taking over the whole world
        Regions.register(new BlastedWastesRegion(
            Identifier.fromNamespaceAndPath("sf_attender_mode", "overworld"),
            2
        ));
    }
}
