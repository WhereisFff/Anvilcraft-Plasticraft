package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.neoforged.neoforge.client.model.pipeline.VertexConsumerWrapper;
import net.neoforged.neoforge.fluids.FluidStack;

/** 统一判定容器内流体是否应作为不透明内容写入深度。 */
public final class FluidRenderOpacity {
    private FluidRenderOpacity() {
    }

    public static boolean isOpaque(FluidStack fluid) {
        // 第三方流体的视觉透明度由其客户端注册的区块渲染层定义，不能从流体名称或某个模组扩展推断。
        return ItemBlockRenderTypes.getRenderLayer(fluid.getFluid().defaultFluidState()) != RenderType.translucent();
    }

    /** 流体绘制器只写方块顶点属性，实体图集渲染层还需要无覆层坐标。 */
    public static VertexConsumer vertices(MultiBufferSource buffers, FluidStack fluid) {
        return vertices(buffers, isOpaque(fluid) ? Sheets.cutoutBlockSheet() : Sheets.translucentCullBlockSheet());
    }

    public static VertexConsumer vertices(MultiBufferSource buffers, RenderType type) {
        if (type.format() != DefaultVertexFormat.NEW_ENTITY) {
            return buffers.getBuffer(type);
        }
        return new VertexConsumerWrapper(buffers.getBuffer(type)) {
            @Override
            public VertexConsumer addVertex(float x, float y, float z) {
                this.parent.addVertex(x, y, z).setOverlay(OverlayTexture.NO_OVERLAY);
                return this;
            }
        };
    }
}
