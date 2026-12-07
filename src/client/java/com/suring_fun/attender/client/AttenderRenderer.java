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
        state.isSaddled = entity.isSaddled();
        state.yRot = entity.getYRot(partialTicks);
        state.xRot = entity.getXRot(partialTicks);
        state.isSpawningBabies = entity.isSpawningBabies();
        state.ageInTicks = entity.tickCount;

        this.blockModelResolver.update(
                state.tntModel,
                Blocks.TNT.defaultBlockState(),
                TntRenderer.BLOCK_DISPLAY_CONTEXT);

        if (state.isSaddled) {
            this.blockModelResolver.update(
                    state.saddleModel,
                    Blocks.CARPET.brown().defaultBlockState(),
                    TntRenderer.BLOCK_DISPLAY_CONTEXT);
        }

        var rand = entity.getRandom();
        state.randx = rand.nextFloat() * 2 - 1;
        state.randy = rand.nextFloat() * 2 - 1;
        state.randz = rand.nextFloat() * 2 - 1;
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
        boolean normalFlash = state.swellTicks > 0 && ((state.swellTicks / 3) % 2 == 0);
        boolean fastBabyFlash = state.isSpawningBabies && (((int) state.ageInTicks) % 2 == 0);
        boolean flashWhite = normalFlash || fastBabyFlash;

        if (state.isSpawningBabies) {
            poseStack.translate(state.randx * 0.1f, state.randy * 0.1f, state.randz * 0.1f);
        }

        int overlay = flashWhite
                ? OverlayTexture.pack(OverlayTexture.u(1.0f), 10)
                : OverlayTexture.NO_OVERLAY;

        state.tntModel.submit(
                poseStack,
                collector,
                state.lightCoords,
                overlay,
                state.outlineColor);

        if (state.isSaddled) {
            poseStack.pushPose();
            // Place centered on top of the 1x1x1 TNT cube and scale to 70% width/length
            poseStack.translate(0.15, 0.98, 0.15);
            poseStack.scale(0.7f, 0.8f, 0.7f);
            state.saddleModel.submit(
                    poseStack,
                    collector,
                    state.lightCoords,
                    OverlayTexture.NO_OVERLAY,
                    state.outlineColor);
            poseStack.popPose();
        }

        poseStack.popPose();
        super.submit(state, poseStack, collector, cameraState);
    }

    public static class AttenderRenderState extends EntityRenderState {
        public final BlockModelRenderState tntModel = new BlockModelRenderState();
        public final BlockModelRenderState saddleModel = new BlockModelRenderState();

        public boolean isSaddled;
        public boolean isBaby;
        public int swellTicks;
        public boolean isDyingBrick;

        public float xRot;
        public float yRot;

        public boolean isSpawningBabies;
        public int ageInTicks;

        public float randx, randy, randz;
    }

}
