package com.suring_fun.attender.client;

import com.suring_fun.attender.entity.ModEntities;
import com.suring_fun.attender.generators.ModLanguageSupply;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.VillagerRenderer;
import net.minecraft.world.entity.vehicle.minecart.Minecart;
import net.minecraft.world.level.block.Blocks;

/**
 * Client-side initializer for the Attender mode features.
 * This class is responsible for registering custom entity renderers for various
 * modded entities
 * to ensure they are displayed correctly in the game world.
 */
public class SF_AttenderModeClient implements ClientModInitializer {
        // ==================== FIELDS ====================

        // ==================== METHODS ====================

        /**
         * Initializes the client-side rendering components for the mod.
         * This method is called when the client initializes and sets up the visual
         * representation
         * for all custom entities.
         */
        @Override
        public void onInitializeClient() {
                // Register the renderer for the ATTENDER entity type, using TNT blocks for
                // rendering.
                EntityRenderers.register(ModEntities.ATTENDER,
                                ctx -> new AttenderRenderer<>(ctx, Blocks.TNT.defaultBlockState()));
                // Register the renderer for the NETHER_ATTENDER entity type, using Gilded
                // Blackstone blocks for rendering.
                EntityRenderers.register(ModEntities.NETHER_ATTENDER,
                                ctx -> new AttenderRenderer<>(ctx, Blocks.GILDED_BLACKSTONE.defaultBlockState()));
                // Register the renderer for the END_ATTENDER entity type, using Purpur blocks
                // for rendering.
                EntityRenderers.register(ModEntities.END_ATTENDER,
                                ctx -> new AttenderRenderer<>(ctx, Blocks.PURPUR_BLOCK.defaultBlockState()));
                // Register the renderer for the WATER_ATTENDER entity type, using Prismarine
                // Bricks blocks for rendering.
                EntityRenderers.register(ModEntities.WATER_ATTENDER,
                                ctx -> new AttenderRenderer<>(ctx, Blocks.PRISMARINE_BRICKS.defaultBlockState()));

                // Register the custom renderer for the Cave Villager entity type using a method
                // reference.
                EntityRenderers.register(ModEntities.CAVE_VILLAGER, CaveVillagerRenderer::new);

                ModLanguageSupply.clientLangSupplier = () -> Minecraft.getInstance().getLanguageManager().getSelected();
        }
}
