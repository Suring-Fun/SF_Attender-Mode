package com.suring_fun.attender.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.suring_fun.attender.entity.attender.AttenderMob;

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
import net.minecraft.world.level.block.state.BlockState;

/**
 * Renderer for AttenderMob entities.
 * This class handles the rendering logic for AttenderMob entities, managing their
 * rendering states and submitting geometry to the rendering pipeline.
 *
 * @param <T> The type of AttenderMob this renderer is designed for.
 */
public class AttenderRenderer<T extends AttenderMob> extends EntityRenderer<T, AttenderRenderer.AttenderRenderState> {
    private final BlockModelResolver blockModelResolver;
    private final BlockState bodyBlockState;

    /**
     * Constructs an AttenderRenderer.
     *
     * @param context The context providing necessary rendering information.
     * @param bodyBlockState The block state used for rendering the main body of the entity.
     */
    public AttenderRenderer(EntityRendererProvider.Context context, BlockState bodyBlockState) {
        super(context);
        this.shadowRadius = 0.5f;
        this.blockModelResolver = context.getBlockModelResolver();
        this.bodyBlockState = bodyBlockState;
    }

    /**
     * Creates the render state for this renderer.
     *
     * @return The render state object.
     */
    @Override
    public AttenderRenderState createRenderState() {
        return new AttenderRenderState();
    }

    /**
     * Extracts the render state from the entity and updates the render state object.
     * This method populates the AttenderRenderState with necessary data for rendering.
     *
     * @param entity The entity to render.
     * @param state The render state object to populate.
     * @param partialTicks The partial tick count for interpolation.
     */
    @Override
    public void extractRenderState(T entity, AttenderRenderState state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        state.isBaby = entity.isBaby();
        state.swellTicks = entity.getSwellTicks();
        state.isDyingBrick = entity.isDyingBrick();
        state.isSaddled = entity.isSaddled();
        state.yRot = entity.getYRot(partialTicks);
        state.xRot = entity.getXRot(partialTicks);
        state.isSpawningBabies = entity.isSpawningBabies();
        state.ageInTicks = entity.tickCount;
        state.isHurt = entity.hurtTime > 0;

        // Update the block model resolver for the main body model.
        this.blockModelResolver.update(
                state.tntModel,
                this.bodyBlockState,
                TntRenderer.BLOCK_DISPLAY_CONTEXT);

        // If the entity is saddled, update the block model resolver for the saddle part.
        if (state.isSaddled) {
            this.blockModelResolver.update(
                    state.saddleModel,
                    Blocks.CARPET.brown().defaultBlockState(),
                    TntRenderer.BLOCK_DISPLAY_CONTEXT);
        }

        var rand = entity.getRandom();
        // Generate random offsets for spawning babies.
        state.randx = rand.nextFloat() * 2 - 1;
        state.randy = rand.nextFloat() * 2 - 1;
        state.randz = rand.nextFloat() * 2 - 1;
    }

    /**
     * Submits the rendering information to the rendering pipeline.
     * This method handles the transformation, scaling, and submission of the entity's model.
     *
     * @param state The render state containing entity data.
     * @param poseStack The current transformation stack to apply rendering operations.
     * @param collector The node collector to submit geometry to.
     * @param cameraState The camera render state.
     */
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

        // Apply rotation based on entity's orientation.
        poseStack.translate(0.0, 0.5, 0.0);
        poseStack.rotate(Axis.YP.rotationDegrees(-state.yRot));
        poseStack.rotate(Axis.XP.rotationDegrees(state.xRot));
        poseStack.translate(-0.5, -0.5, -0.5);

        // Determine if a normal flash or a fast baby flash should occur.
        boolean normalFlash = state.swellTicks > 0 && ((state.swellTicks / 3) % 2 == 0);
        boolean fastBabyFlash = state.isSpawningBabies && (((int) state.ageInTicks) % 2 == 0);
        boolean flashWhite = normalFlash || fastBabyFlash;

        if (state.isSpawningBabies) {
            // Apply random offset if spawning babies.
            poseStack.translate(state.randx * 0.1f, state.randy * 0.1f, state.randz * 0.1f);
        }

        // Determine the overlay texture based on flash status and hurt status.
        int overlay = OverlayTexture.pack(
                OverlayTexture.u(flashWhite ? 1.0f : 0.0f),
                OverlayTexture.v(state.isHurt));

        // Submit the main entity model.
        state.tntModel.submit(
                poseStack,
                collector,
                state.lightCoords,
                overlay,
                state.outlineColor);

        // Handle rendering for the saddle if the entity is saddled.
        if (state.isSaddled) {
            poseStack.pushPose();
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

    /**
     * Inner class holding the render state specific to AttenderMob entities.
     */
    public static class AttenderRenderState extends EntityRenderState {
        public final BlockModelRenderState tntModel = new BlockModelRenderState();
        public final BlockModelRenderState saddleModel = new BlockModelRenderState();

        public boolean isSaddled;
        public boolean isBaby;
        public int swellTicks;
        public boolean isDyingBrick;
        public boolean isHurt;

        public float xRot;
        public float yRot;

        public boolean isSpawningBabies;
        public int ageInTicks;

        public float randx, randy, randz;
    }
}
