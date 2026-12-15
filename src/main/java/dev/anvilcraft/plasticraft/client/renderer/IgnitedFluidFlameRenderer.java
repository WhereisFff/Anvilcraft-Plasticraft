package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;

/** 将交叉火焰模型的底边对齐可燃流体表面。 */
public final class IgnitedFluidFlameRenderer {
    public static final PlasticBlockModel ORDINARY_FLAME_MODEL = new PlasticBlockModel(
        Identifier.fromNamespaceAndPath("anvilcraft", "block/fire_cauldron_fire4")
    );
    public static final PlasticBlockModel BLUE_FLAME_MODEL = new PlasticBlockModel(
        AnvilcraftPlasticraft.of("block/blue_fire")
    );
    public static final PlasticBlockModel LARGE_BLUE_FLAME_MODEL = new PlasticBlockModel(
        AnvilcraftPlasticraft.of("block/large_cauldron_blue_fire")
    );
    private static final float MODEL_SURFACE_Y = 15f / 16f - 0.001f;
    private static final float BLUE_FLAME_SCALE = 1.1f;

    private IgnitedFluidFlameRenderer() {
    }

    public static void renderOrdinary(
        PoseStack poseStack,
        PlasticVertexSource buffers,
        float surfaceY,
        float scale,
        int packedOverlay
    ) {
        render(poseStack, buffers, 0.5f, surfaceY, 0.5f, scale, packedOverlay, ORDINARY_FLAME_MODEL);
    }

    public static void renderBlue(
        PoseStack poseStack,
        PlasticVertexSource buffers,
        float surfaceY,
        float scale,
        int packedOverlay
    ) {
        render(poseStack, buffers, 0.5f, surfaceY, 0.5f, scale * BLUE_FLAME_SCALE, packedOverlay, BLUE_FLAME_MODEL);
    }

    /** 大锅的多股蓝焰按内腔中心定位，宽度受短边限制。 */
    public static void renderLargeBlue(
        PoseStack poseStack,
        PlasticVertexSource buffers,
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
        PlasticVertexSource buffers,
        float centerX,
        float surfaceY,
        float centerZ,
        float scale,
        int packedOverlay,
        PlasticBlockModel modelLocation
    ) {
        BlockStateModel model = modelLocation.baked();
        RenderType layer = modelLocation == ORDINARY_FLAME_MODEL
            ? RenderTypes.entityCutoutCull(TextureAtlas.LOCATION_BLOCKS)
            : ClearPlasticRenderTypes.blueFlame();
        poseStack.pushPose();
        poseStack.translate(centerX - scale * 0.5f, surfaceY - MODEL_SURFACE_Y * scale, centerZ - scale * 0.5f);
        poseStack.scale(scale, scale, scale);
        PlasticBlockModel.render(
            poseStack.last(),
            buffers.getBuffer(layer),
            model,
            1.0F,
            1.0F,
            1.0F,
            LightCoordsUtil.FULL_BRIGHT,
            packedOverlay
        );
        poseStack.popPose();
    }
}
