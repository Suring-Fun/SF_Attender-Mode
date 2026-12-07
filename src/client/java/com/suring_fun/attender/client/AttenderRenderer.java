package com.suring_fun.attender.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.suring_fun.attender.AttenderMob;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.TntRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.level.block.Blocks;

public class AttenderRenderer extends EntityRenderer<AttenderMob, AttenderRenderer.AttenderRenderState> {
    private final BlockModelResolver blockModelResolver;

    public AttenderRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.5f;
        this.blockModelResolver = context.getBlockModelResolver();
    }

    @Override
    public AttenderRenderState createRenderState() {
        return new AttenderRenderState();
    }

    @Override
    public void extractRenderState(AttenderMob entity, AttenderRenderState state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        state.isBaby = entity.isBaby();
        state.swellTicks = entity.getSwellTicks();
        state.isDyingBrick = entity.isDyingBrick();
        state.yRot = entity.getYRot(partialTicks);
        state.xRot = entity.getXRot(partialTicks);
        this.blockModelResolver.update(
                state.tntModel,
                Blocks.TNT.defaultBlockState(),
                TntRenderer.BLOCK_DISPLAY_CONTEXT);
    }

    @Override
    public void submit(AttenderRenderState state, PoseStack poseStack, SubmitNodeCollector collector,
            CameraRenderState cameraState) {
        poseStack.pushPose();
        if (state.isBaby) {
            poseStack.scale(0.5f, 0.5f, 0.5f);
            this.shadowRadius = 0.25f;
        } else {
            this.shadowRadius = 0.5f;
        }

        // Move pivot to center of the block (0, 0.5, 0), apply Yaw (Y) then Pitch (X),
        // then offset block origin
        poseStack.translate(0.0, 0.5, 0.0);
        poseStack.rotate(Axis.YP.rotationDegrees(-state.yRot));
        poseStack.rotate(Axis.XP.rotationDegrees(state.xRot));
        poseStack.translate(-0.5, -0.5, -0.5);

        // Flash white every 4 ticks when fusing or falling as a brick (faster flash
        // right before blast)
        boolean flashWhite = state.swellTicks > 0 && ((state.swellTicks / 3) % 2 == 0);
        int overlay = flashWhite
                ? OverlayTexture.pack(OverlayTexture.u(1.0f), 10)
                : OverlayTexture.NO_OVERLAY;

        state.tntModel.submit(
                poseStack,
                collector,
                state.lightCoords,
                overlay,
                state.outlineColor);
        poseStack.popPose();
        super.submit(state, poseStack, collector, cameraState);
    }

    public static class AttenderRenderState extends EntityRenderState {
        public final BlockModelRenderState tntModel = new BlockModelRenderState();
        public boolean isBaby;
        public int swellTicks;
        public boolean isDyingBrick;

        public float xRot;
        public float yRot;
    }

}
