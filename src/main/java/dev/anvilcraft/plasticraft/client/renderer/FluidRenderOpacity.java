package dev.anvilcraft.plasticraft.client.renderer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.neoforged.neoforge.fluids.FluidStack;

/** 统一判定容器内流体是否应作为不透明内容写入深度。 */
public final class FluidRenderOpacity {
    private FluidRenderOpacity() {
    }

    public static boolean isOpaque(FluidStack fluid) {
        // 第三方流体的视觉透明度由其客户端注册的区块渲染层定义，不能从流体名称或某个模组扩展推断。
        return !model(fluid).layer().translucent();
    }

    /** 流体顶点只提供位置、颜色、纹理与光照，使用对应移动方块渲染层以匹配 BLOCK 顶点格式。 */
    public static RenderType renderType(FluidStack fluid) {
        return switch (model(fluid).layer()) {
            case SOLID -> RenderTypes.solidMovingBlock();
            case CUTOUT -> RenderTypes.cutoutMovingBlock();
            case TRANSLUCENT -> RenderTypes.translucentMovingBlock();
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
