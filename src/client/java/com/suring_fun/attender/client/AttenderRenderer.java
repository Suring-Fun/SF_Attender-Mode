package com.suring_fun.attender.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.suring_fun.attender.entity.attender.AttenderMob;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.TntRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Renderer responsible for drawing {@link AttenderMob} entities in the client.
 * This class manages the entity's visual representation, including body geometry
 * and saddle rendering, and handles state extraction for rendering.
 *
 * @param <T> The specific type of AttenderMob being rendered.
 */
public class AttenderRenderer<T extends AttenderMob> extends EntityRenderer<T, AttenderRenderer.AttenderRenderState> {

    // Texture identifier for the saddle equipment.
    private static final Identifier SADDLE_TEXTURE = Identifier.fromNamespaceAndPath(
            "sf_attender_mode", "textures/entity/equipment/drone_saddle/saddle.png");

    private final BlockModelResolver blockModelResolver;
    private final BlockState bodyBlockState;
    private final ModelPart saddlePart;

    /**
     * Constructs an AttenderRenderer, initializing the block model resolver and
     * defining the saddle part geometry.
     *
     * @param context The context providing necessary rendering resources.
     * @param bodyBlockState The block state defining the main body of the AttenderMob.
     */
    public AttenderRenderer(EntityRendererProvider.Context context, BlockState bodyBlockState) {
        super(context);
        this.shadowRadius = 0.5f;
        this.blockModelResolver = context.getBlockModelResolver();
        this.bodyBlockState = bodyBlockState;

        // Initialize the mesh structure for the saddle part.
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("saddle",
                CubeListBuilder.create()
                        .texOffs(0, 0)
                        .addBox(0.0f, 0.0f, 0.0f, 16.0f, 16.0f, 16.0f, new CubeDeformation(0.25f)),
                PartPose.ZERO);

        // Bake the saddle part into a usable ModelPart for rendering.
        saddlePart = LayerDefinition.create(mesh, 64, 128).bakeRoot();
    }

    /**
     * Creates and returns the specific render state object for this renderer.
     *
     * @return A new instance of AttenderRenderState.
     */
    @Override
    public AttenderRenderState createRenderState() {
        return new AttenderRenderState();
    }

    /**
     * Extracts necessary data from the entity to populate the render state.
     * This includes light coordinates, rotation, and status flags.
     *
     * @param entity The AttenderMob entity to render.
     * @param state The render state object to populate.
     * @param partialTicks The interpolation factor between ticks.
     */
    @Override
    public void extractRenderState(T entity, AttenderRenderState state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);

        // Adjust light coordinates based on the entity's air supply.
        // If the entity is suffocating, the light level is reduced.
        int block = LightCoordsUtil.block(state.lightCoords);
        int sky = LightCoordsUtil.sky(state.lightCoords);

        float suffocateFactor = entity.getAirSupply() / (float) entity.getMaxAirSupply();
        suffocateFactor = Math.max(0.0f, suffocateFactor);

        block *= suffocateFactor;
        sky *= suffocateFactor;

        state.lightCoords = LightCoordsUtil.pack(block, sky);

        // Sync core mob render state properties.
        state.isBaby = entity.isBaby();
        state.swellTicks = entity.getSwellTicks();
        state.isDyingBrick = entity.isDyingBrick();
        state.isSaddled = entity.isSaddled();
        state.yRot = entity.getYRot(partialTicks);
        state.xRot = entity.getXRot(partialTicks);
        state.isSpawningBabies = entity.isSpawningBabiesRightNow();
        state.ageInTicks = entity.tickCount;
        state.isHurt = entity.hurtTime > 0;

        // Update the block model resolver with the current body block state.
        this.blockModelResolver.update(
                state.tntModel,
                this.bodyBlockState,
                TntRenderer.BLOCK_DISPLAY_CONTEXT);

        var rand = entity.getRandom();
        // Generate random offsets used for baby spawning visual effects.
        state.randx = rand.nextFloat() * 2 - 1;
        state.randy = rand.nextFloat() * 2 - 1;
        state.randz = rand.nextFloat() * 2 - 1;
    }

    /**
     * Submits the entity's geometry to the rendering pipeline.
     * This method handles transformations, scaling, and texture overlays.
     *
     * @param state The render state containing entity data.
     * @param poseStack The current transformation stack for rendering.
     * @param collector The node collector to submit geometry to.
     * @param cameraState The camera render state.
     */
    @Override
    public void submit(AttenderRenderState state, PoseStack poseStack, SubmitNodeCollector collector,
            CameraRenderState cameraState) {
        poseStack.pushPose();
        
        // Adjust scale and shadow radius based on whether the entity is a baby.
        if (state.isBaby) {
            poseStack.scale(0.5f, 0.5f, 0.5f);
            this.shadowRadius = 0.25f;
        } else {
            this.shadowRadius = 0.5f;
        }

        // Apply rotation based on the entity's current orientation.
        poseStack.translate(0.0, 0.5, 0.0);
        poseStack.rotate(Axis.YP.rotationDegrees(-state.yRot));
        poseStack.rotate(Axis.XP.rotationDegrees(state.xRot));
        poseStack.translate(-0.5, -0.5, -0.5);

        // Determine flash states: normal swell flash or baby spawning flash.
        boolean normalFlash = state.swellTicks > 0 && ((state.swellTicks / 3) % 2 == 0);
        boolean fastBabyFlash = state.isSpawningBabies && (((int) state.ageInTicks) % 2 == 0);
        boolean flashWhite = normalFlash || fastBabyFlash;

        if (state.isSpawningBabies) {
            // Apply a small random offset when spawning babies for visual effect.
            poseStack.translate(state.randx * 0.1f, state.randy * 0.1f, state.randz * 0.1f);
        }

        // Calculate the overlay texture: white for flashes, and based on hurt status.
        int overlay = OverlayTexture.pack(
                OverlayTexture.u(flashWhite ? 1.0f : 0.0f),
                OverlayTexture.v(state.isHurt));

        // Submit the main entity model (TNT representation).
        state.tntModel.submit(
                poseStack,
                collector,
                state.lightCoords,
                overlay,
                state.outlineColor);

        // If the entity is saddled, render the saddle model on top.
        if (state.isSaddled) {

            poseStack.pushPose();
            // Position and scale the saddle relative to the entity's center.
            poseStack.translate(0.0f, 1.0f, 0.0);
            poseStack.scale(1.0f, -1.0f, 1.0f);

            // Submit the saddle model using a cutout render type.
            collector.submitModelPart(
                    this.saddlePart,
                    poseStack,
                    RenderTypes.entityCutout(SADDLE_TEXTURE),
                    state.lightCoords,
                    OverlayTexture.NO_OVERLAY,
                    null,
                    -1,
                    state.outlineColor);
            poseStack.popPose();
        }

        poseStack.popPose();
        // Submit the base entity rendering logic.
        super.submit(state, poseStack, collector, cameraState);
    }

    /**
     * Inner class representing the specific render state data required for AttenderMob rendering.
     */
    public static class AttenderRenderState extends EntityRenderState {
        // Model state for the main body.
        public final BlockModelRenderState tntModel = new BlockModelRenderState();

        // Status flags.
        public boolean isSaddled;
        public boolean isBaby;
        public int swellTicks;
        public boolean isDyingBrick;
        public boolean isHurt;

        // Rotation values.
        public float xRot;
        public float yRot;

        // Spawning and age data.
        public boolean isSpawningBabies;
        public int ageInTicks;

        // Random offsets for spawning effects.
        public float randx, randy, randz;
    }
}
