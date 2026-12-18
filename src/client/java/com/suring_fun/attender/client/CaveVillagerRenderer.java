package com.suring_fun.attender.client;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.VillagerRenderer;
import net.minecraft.client.renderer.entity.layers.CrossedArmsItemLayer;

/**
 * A custom renderer for Cave Villagers that enhances the standard Villager rendering
 * by adding a specific item layer. This allows the renderer to display items held
 * in the main hand on top of the base crossed arms animation.
 */
public class CaveVillagerRenderer extends VillagerRenderer {

    /**
     * Constructs a new CaveVillagerRenderer.
     *
     * @param context The rendering context providing necessary information for entity rendering.
     */
    public CaveVillagerRenderer(EntityRendererProvider.Context context) {
        super(context);
        // Add the vanilla item rendering layer from the main hand on top of the crossed arms rendering for the villager.
        this.addLayer(new CrossedArmsItemLayer<>(this));
    }
}
