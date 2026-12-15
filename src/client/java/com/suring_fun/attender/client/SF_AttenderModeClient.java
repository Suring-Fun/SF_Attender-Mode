package com.suring_fun.attender.client;

import com.suring_fun.attender.entity.ModEntities;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.VillagerRenderer;
import net.minecraft.world.level.block.Blocks;

public class SF_AttenderModeClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		// This entrypoint is suitable for setting up client-specific logic, such as
		// rendering.
		EntityRenderers.register(ModEntities.ATTENDER,
				ctx -> new AttenderRenderer<>(ctx, Blocks.TNT.defaultBlockState()));
		EntityRenderers.register(ModEntities.NETHER_ATTENDER,
				ctx -> new AttenderRenderer<>(ctx, Blocks.GILDED_BLACKSTONE.defaultBlockState()));
		EntityRenderers.register(ModEntities.END_ATTENDER,
				ctx -> new AttenderRenderer<>(ctx, Blocks.PURPUR_BLOCK.defaultBlockState()));
		EntityRenderers.register(ModEntities.WATER_ATTENDER,
				ctx -> new AttenderRenderer<>(ctx, Blocks.PRISMARINE_BRICKS.defaultBlockState()));

		EntityRenderers.register(ModEntities.CAVE_VILLAGER, CaveVillagerRenderer::new);
	}
}