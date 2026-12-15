package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.model.data.ModelData;

/** 将交叉火焰模型的底边对齐可燃流体表面。 */
public final class IgnitedFluidFlameRenderer {
    private static final ModelResourceLocation ORDINARY_FLAME_MODEL = ModelResourceLocation.standalone(
        ResourceLocation.fromNamespaceAndPath("anvilcraft", "block/fire_cauldron_fire4")
    );
    public static final ModelResourceLocation BLUE_FLAME_MODEL = ModelResourceLocation.standalone(
        AnvilcraftPlasticraft.of("block/blue_fire")
    );
    public static final ModelResourceLocation LARGE_BLUE_FLAME_MODEL = ModelResourceLocation.standalone(
        AnvilcraftPlasticraft.of("block/large_cauldron_blue_fire")
    );
    // 两片蓝焰沿交线分开排序。只写颜色，避免透明区域遮住后绘的流体和锅壁。
    private static final RenderType BLUE_FLAME = RenderType.create(
        AnvilcraftPlasticraft.MOD_ID + ":blue_flame",
        DefaultVertexFormat.BLOCK,
        VertexFormat.Mode.QUADS,
        1536,
        false,
        true,
        RenderType.CompositeState.builder()
            .setShaderState(RenderStateShard.RENDERTYPE_TRANSLUCENT_SHADER)
            .setTextureState(RenderStateShard.BLOCK_SHEET)
            .setLightmapState(RenderStateShard.LIGHTMAP)
            .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
            .setWriteMaskState(RenderStateShard.COLOR_WRITE)
            .setOutputState(RenderStateShard.ITEM_ENTITY_TARGET)
            .createCompositeState(false)
    );
    private static final float MODEL_SURFACE_Y = 15f / 16f - 0.001f;
    private static final float BLUE_FLAME_SCALE = 1.1f;

    private IgnitedFluidFlameRenderer() {
    }

    public static void renderOrdinary(
        PoseStack poseStack,
        MultiBufferSource buffers,
        float surfaceY,
        float scale,
        int packedOverlay
    ) {
        render(poseStack, buffers, 0.5f, surfaceY, 0.5f, scale, packedOverlay, ORDINARY_FLAME_MODEL);
    }

    public static void renderBlue(
        PoseStack poseStack,
        MultiBufferSource buffers,
        float surfaceY,
        float scale,
        int packedOverlay
    ) {
        render(poseStack, buffers, 0.5f, surfaceY, 0.5f, scale * BLUE_FLAME_SCALE, packedOverlay, BLUE_FLAME_MODEL);
    }

    /** 大锅的多股蓝焰按内腔中心定位，宽度受短边限制。 */
    public static void renderLargeBlue(
        PoseStack poseStack,
        MultiBufferSource buffers,
        float surfaceY,
        float minX,
        float minZ,
        float maxX,
        float maxZ,
        int packedOverlay
    ) {
        // 本体交叉模型沿 X、Z 轴各占 14.4 像素，火焰高度上限沿用本体的 3 格。
        float scale = Math.min(3f, Math.min(maxX - minX, maxZ - minZ) / 0.9f);
        float centerX = (minX + maxX) * 0.5f;
        float centerZ = (minZ + maxZ) * 0.5f;
        render(poseStack, buffers, centerX, surfaceY, centerZ, scale, packedOverlay, LARGE_BLUE_FLAME_MODEL);
    }

    private static void render(
        PoseStack poseStack,
        MultiBufferSource buffers,
        float centerX,
        float surfaceY,
        float centerZ,
        float scale,
        int packedOverlay,
        ModelResourceLocation modelLocation
    ) {
        BlockRenderDispatcher dispatcher = Minecraft.getInstance().getBlockRenderer();
        BakedModel model = dispatcher.getBlockModelShaper().getModelManager().getModel(modelLocation);
        RenderType modelLayer = RenderType.cutout();
        RenderType bufferLayer = modelLayer;
        if (!ORDINARY_FLAME_MODEL.equals(modelLocation)) {
            modelLayer = RenderType.translucent();
            bufferLayer = ClearPlasticRenderTypes.isDeferredPassActive() ? ClearPlasticRenderTypes.block() : BLUE_FLAME;
        }
        poseStack.pushPose();
        poseStack.translate(centerX - scale * 0.5f, surfaceY - MODEL_SURFACE_Y * scale, centerZ - scale * 0.5f);
        poseStack.scale(scale, scale, scale);
        dispatcher.getModelRenderer().renderModel(
            poseStack.last(),
            buffers.getBuffer(bufferLayer),
            null,
            model,
            1.0F,
            1.0F,
            1.0F,
            LightTexture.FULL_BRIGHT,
            packedOverlay,
            ModelData.EMPTY,
            modelLayer
        );
        poseStack.popPose();
    }
}
