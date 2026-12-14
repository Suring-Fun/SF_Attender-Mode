package com.suring_fun.attender.client;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.VillagerRenderer;
import net.minecraft.client.renderer.entity.layers.CrossedArmsItemLayer;

public class CaveVillagerRenderer extends VillagerRenderer {

    public CaveVillagerRenderer(EntityRendererProvider.Context context) {
        super(context);
        // Добавляем ванильный слой рендера предмета из главной руки поверх скрещённых рук жителя
        this.addLayer(new CrossedArmsItemLayer<>(this));
    }
}
