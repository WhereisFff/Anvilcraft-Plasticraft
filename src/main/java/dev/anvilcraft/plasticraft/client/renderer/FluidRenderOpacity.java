package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.neoforged.neoforge.client.model.pipeline.VertexConsumerWrapper;
import net.neoforged.neoforge.fluids.FluidStack;

/** 统一判定容器内流体是否应作为不透明内容写入深度。 */
public final class FluidRenderOpacity {
    private FluidRenderOpacity() {
    }

    public static boolean isOpaque(FluidStack fluid) {
        // 第三方流体的视觉透明度由其客户端注册的区块渲染层定义，不能从流体名称或某个模组扩展推断。
        return !model(fluid).layer().translucent();
    }

    /** 液体与容器玻璃共用透明批次，以便按面排序，并保留实体着色器的方向光。 */
    public static RenderType renderType(FluidStack fluid) {
        return isOpaque(fluid) ? RenderTypes.entityCutoutCull(TextureAtlas.LOCATION_BLOCKS)
            : RenderTypes.entityTranslucentCull(TextureAtlas.LOCATION_BLOCKS);
    }

    /** 离屏视口直接写实体顶点，须补齐流体绘制器省略的覆层坐标。世界几何缓存已提供相同默认值。 */
    public static VertexConsumer vertices(PlasticVertexSource buffers, RenderType type) {
        VertexConsumer vertices = buffers.getBuffer(type);
        if (buffers instanceof PlasticRenderGeometry || !type.format().contains(DefaultVertexFormat.UV1_SEMANTIC_NAME)) {
            return vertices;
        }
        return new VertexConsumerWrapper(vertices) {
            @Override
            public VertexConsumer addVertex(float x, float y, float z) {
                this.parent.addVertex(x, y, z).setOverlay(OverlayTexture.NO_OVERLAY);
                return this;
            }
        };
    }

    public static FluidModel model(FluidStack fluid) {
        return Minecraft.getInstance().getModelManager().getFluidStateModelSet().get(fluid.getFluid().defaultFluidState());
    }

    public static int tint(FluidStack fluid) {
        var source = model(fluid).fluidTintSource();
        return source == null ? -1 : source.colorAsStack(fluid);
    }
}
