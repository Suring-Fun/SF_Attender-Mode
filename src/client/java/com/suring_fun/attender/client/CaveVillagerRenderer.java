package com.suring_fun.attender.client;

import com.suring_fun.attender.entity.cave_villager.CaveVillager;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.VillagerRenderer;
import net.minecraft.client.renderer.entity.layers.CrossedArmsItemLayer;
import net.minecraft.world.entity.npc.villager.Villager;

/**
 * A custom renderer for Cave Villagers that enhances the standard Villager
 * rendering
 * by adding a specific item layer. This allows the renderer to display items
 * held
 * in the main hand on top of the base crossed arms animation.
 */
public class CaveVillagerRenderer extends VillagerRenderer {

    /**
     * Constructs a new CaveVillagerRenderer.
     *
     * @param context The rendering context providing necessary information for
     *                entity rendering.
     */
    public CaveVillagerRenderer(EntityRendererProvider.Context context) {
        super(context);
        // Add the vanilla item rendering layer from the main hand on top of the crossed
        // arms rendering for the villager.
        this.addLayer(new CrossedArmsItemLayer<>(this));
    }

    @Override
    protected boolean shouldShowName(Villager entity, double distanceToCameraSq) {
        // Check if the player's crosshair is pointing directly at this villager within
        // 64 blocks

        double maxDistSqr = entity.isDiscrete() ? 32.0 * 32.0 : 64.0 * 64.0;
        if (distanceToCameraSq >= maxDistSqr) {
            return false;
        }

        // Show if hovered (for either generated name or custom name).
        boolean isHovered = entity == this.entityRenderDispatcher.crosshairPickEntity;
        return isHovered;
    }

}
