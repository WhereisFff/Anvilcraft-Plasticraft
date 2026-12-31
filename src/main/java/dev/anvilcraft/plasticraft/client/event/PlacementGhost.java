package dev.anvilcraft.plasticraft.client.event;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.anvilcraft.lib.v2.rendering.foundation.FeatureGeometryCapture;
import dev.anvilcraft.lib.v2.rendering.projection.ProjectionScene;
import dev.anvilcraft.plasticraft.client.event.PlasticraftPlacementPreviewRenderer.Cell;
import dev.anvilcraft.plasticraft.client.renderer.PlasticRenderGeometry;
import dev.anvilcraft.plasticraft.entity.AbstractPlasticEntity;
import dev.dubhe.anvilcraft.client.init.ModRenderTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.block.FluidRenderer;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.EntityRenderPipelineVariant;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.rendertype.TextureTransform;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.model.pipeline.VertexConsumerWrapper;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** 把机器、实体和内部组件提取为局部网格，放置预览随世界透明物体一起参与深度测试和混色。 */
final class PlacementGhost {
    private PlacementGhost() {
    }

    static PlasticRenderGeometry extract(
        ProjectionScene scene, List<Cell> cells, @Nullable AbstractPlasticEntity entity,
        BlockPos origin, CameraRenderState camera, int alpha
    ) {
        var client = Minecraft.getInstance();
        var geometry = new PlasticRenderGeometry();
        var nodes = new SubmitNodeStorage();
        // 采集阶段保留背面，观察方向由缓存网格的每次提交决定。
        nodes.setUseImprovedTransparency(true);
        var pose = new PoseStack();
        if (!cells.isEmpty()) {
            var blocks = new ModelBlockRenderer(true, true, client.getBlockColors());
            var fluids = new FluidRenderer(client.getModelManager().getFluidStateModelSet());
            var vertices = new GhostVertices(geometry.getBuffer(ModRenderTypes.PLACEMENT_GHOST), alpha);
            for (var cell : cells) {
                BlockPos local = cell.pos().subtract(origin);
                var state = cell.state();
                blocks.tesselateBlock((x, y, z, quad, instance) -> {
                    pose.pushPose();
                    pose.translate(x, y, z);
                    vertices.putBakedQuad(pose.last(), quad, instance);
                    pose.popPose();
                }, local.getX(), local.getY(), local.getZ(), scene, local, state,
                    client.getModelManager().getBlockStateModelSet().get(state), state.getSeed(local));
                if (!state.getFluidState().isEmpty()) {
                    fluids.tesselate(scene.shifted(local), BlockPos.ZERO, (layer, x, y, z, quad, color, brightness, light) -> {
                        var normal = quad.direction().getUnitVec3f();
                        for (int i = 0; i < 4; i++) {
                            var point = quad.position(i);
                            long uv = quad.packedUV(i);
                            vertices.addVertex(local.getX() + x + point.x(), local.getY() + y + point.y(),
                                local.getZ() + z + point.z(), ARGB.scaleRGB(color, brightness),
                                UVPair.unpackU(uv), UVPair.unpackV(uv), OverlayTexture.NO_OVERLAY, light,
                                normal.x(), normal.y(), normal.z());
                        }
                    }, state, state.getFluidState());
                }
                var component = scene.getBlockEntity(local);
                if (component != null) {
                    submitComponent(component, pose, nodes, camera);
                }
            }
        }
        if (entity != null) {
            var dispatcher = client.getEntityRenderDispatcher();
            var state = dispatcher.extractEntity(entity, 0);
            state.lightCoords = LightCoordsUtil.FULL_BRIGHT;
            Vec3 local = entity.position().subtract(Vec3.atLowerCornerOf(origin));
            dispatcher.submit(state, camera, local.x, local.y, local.z, pose, nodes);
        }
        if (!nodes.getSubmitsPerOrder().isEmpty()) {
            // 嵌套物品和方块实体由原版展开，在准备阶段统一采集，避免给虚影单独写入主深度。
            try (var capture = new FeatureGeometryCapture(type -> new GhostVertices(geometry.getBuffer(translucent(type)), alpha));
                 var frame = client.gameRenderer.featureRenderDispatcher().prepareFrame(nodes)) {
                return geometry;
            }
        }
        return geometry;
    }

    private static <T extends BlockEntity, S extends BlockEntityRenderState> void submitComponent(
        T component, PoseStack pose, SubmitNodeStorage nodes, CameraRenderState camera
    ) {
        BlockEntityRenderer<T, S> renderer = Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(component);
        if (renderer == null) {
            return;
        }
        S state = renderer.createRenderState();
        renderer.extractRenderState(component, state, 0, Vec3.ZERO, null);
        state.lightCoords = LightCoordsUtil.FULL_BRIGHT;
        pose.pushPose();
        pose.translate(Vec3.atLowerCornerOf(component.getBlockPos()));
        renderer.submit(state, pose, nodes, camera);
        pose.popPose();
    }

    static RenderType translucent(RenderType type) {
        if (type.hasBlending() && !type.forceSolidModelPhase()
            && type.state.pipelineProvider.apply(OitStage.DEPTH_BOUNDS) != null) {
            return type;
        }
        if (type.format() == DefaultVertexFormat.BLOCK) {
            return ModRenderTypes.PLACEMENT_GHOST;
        }
        var texture = type.state.textures.get("Sampler0");
        if (texture == null) {
            return RenderTypes.debugQuads();
        }
        if (type.nonOitPipeline == RenderPipelines.GLINT) {
            // 原版独立闪光只在实体通道有效，虚影用带纹理变换的加色管线参与透明合成。
            return RenderType.create("anvilcraftplasticraft:placement_glint",
                RenderSetup.builder(stage -> RenderPipelines.entity(
                        new RenderPipelines.EntityParameters(EntityRenderPipelineVariant.ENERGY_SWIRL, stage)))
                    .withTexture("Sampler0", texture.location()).setTextureTransform(TextureTransform.ENTITY_GLINT_TEXTURING)
                    .createRenderSetup());
        }
        if (type.format() == DefaultVertexFormat.ENTITY_GLINT_SPECIAL) {
            return RenderTypes.itemTranslucentGlintSpecial(texture.location());
        }
        if (type.state.textures.containsKey("GlintSampler")) {
            return RenderTypes.itemTranslucentGlint(texture.location());
        }
        return type.nonOitPipeline.isCull() ? RenderTypes.entityTranslucentCull(texture.location())
            : RenderTypes.entityTranslucent(texture.location());
    }

    private static final class GhostVertices extends VertexConsumerWrapper {
        private final int alpha;

        private GhostVertices(VertexConsumer target, int alpha) {
            super(target);
            this.alpha = alpha;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            this.parent.addVertex(x, y, z).setColor(ARGB.color(this.alpha, -1));
            return this;
        }

        @Override
        public VertexConsumer setColor(int packedColor) {
            return super.setColor(ARGB.color(ARGB.alpha(packedColor) * this.alpha / 255, packedColor));
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            return super.setColor(red, green, blue, alpha * this.alpha / 255);
        }
    }
}
