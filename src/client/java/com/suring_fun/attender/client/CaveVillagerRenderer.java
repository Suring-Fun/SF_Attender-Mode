package com.suring_fun.attender.client;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.VillagerRenderer;
import net.minecraft.client.renderer.entity.layers.CrossedArmsItemLayer;

/**
 * A custom renderer for Villagers that adds a specific item layer.
 * This class extends the base VillagerRenderer and customizes the rendering by adding
 * a layer for the item held in the main hand over the standard crossed arms rendering.
 */
public class CaveVillagerRenderer extends VillagerRenderer {

    /**
     * Constructs a new CaveVillagerRenderer.
     *
     * @param context The context providing necessary information for entity rendering.
     */
    public CaveVillagerRenderer(EntityRendererProvider.Context context) {
        super(context);
        // Add the vanilla item rendering layer from the main hand on top of the crossed arms rendering for the villager.
        this.addLayer(new CrossedArmsItemLayer<>(this));
    }
}
