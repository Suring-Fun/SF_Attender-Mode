package com.suring_fun.attender.client;

import com.suring_fun.attender.ModEntities;

import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.renderer.entity.EntityRenderers;

public class SF_AttenderModeClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		// This entrypoint is suitable for setting up client-specific logic, such as rendering.
		EntityRenderers.register(ModEntities.ATTENDER, AttenderRenderer::new);
	}
}