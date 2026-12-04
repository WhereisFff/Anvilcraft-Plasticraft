package dev.anvilcraft.plasticraft.client.renderer.molding;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;

/** 打印件写入世界深度，透明投影按最近表面着色。 */
public final class MoldingProjectionRenderTypes {
    private static final RenderType OPAQUE = RenderType.create("anvilcraftplasticraft:printed_opaque",
        DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, RenderType.BIG_BUFFER_SIZE, false, false,
        RenderType.CompositeState.builder()
            .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionColorShader))
            .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
            .setCullState(RenderStateShard.NO_CULL)
            .createCompositeState(false));
    private static final RenderType VOLUME_DEPTH = createDepthType("anvilcraftplasticraft:molding_projection_depth", RenderStateShard.CULL);
    private static final RenderType PLANE_DEPTH = createDepthType("anvilcraftplasticraft:molding_projection_plane_depth",
        RenderStateShard.NO_CULL);
    private static final RenderType VOLUME_COLOR = createColorType(
        "anvilcraftplasticraft:molding_projection_color",
        RenderStateShard.CULL
    );
    private static final RenderType PLANE_COLOR = createColorType(
        "anvilcraftplasticraft:molding_projection_plane_color",
        RenderStateShard.NO_CULL
    );

    private MoldingProjectionRenderTypes() {
    }

    public static RenderType opaque() {
        return OPAQUE;
    }

    public static RenderType depth(boolean volume) {
        return volume ? VOLUME_DEPTH : PLANE_DEPTH;
    }

    public static RenderType color(boolean volume) {
        return volume ? VOLUME_COLOR : PLANE_COLOR;
    }

    /** 深度预通道必须在半透明上色之前提交,内部面才会被外轮廓挡住。 */
    public static void endDepth(MultiBufferSource buffers) {
        end(buffers, VOLUME_DEPTH, PLANE_DEPTH);
    }

    public static void endColor(MultiBufferSource buffers) {
        end(buffers, VOLUME_COLOR, PLANE_COLOR);
    }

    private static void end(MultiBufferSource buffers, RenderType first, RenderType second) {
        if (!(buffers instanceof MultiBufferSource.BufferSource source)) {
            return;
        }
        source.endBatch(first);
        source.endBatch(second);
    }

    private static RenderType createColorType(String name, RenderStateShard.CullStateShard cull) {
        return RenderType.create(
            name,
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS,
            RenderType.BIG_BUFFER_SIZE,
            false,
            false,
            RenderType.CompositeState.builder()
                .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionColorShader))
                .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                .setOutputState(RenderStateShard.ITEM_ENTITY_TARGET)
                .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                .setCullState(cull)
                .createCompositeState(false)
        );
    }

    private static RenderType createDepthType(String name, RenderStateShard.CullStateShard cull) {
        return RenderType.create(name, DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS,
            RenderType.BIG_BUFFER_SIZE, false, false, RenderType.CompositeState.builder()
                .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionColorShader))
                .setOutputState(RenderStateShard.ITEM_ENTITY_TARGET)
                .setWriteMaskState(RenderStateShard.DEPTH_WRITE)
                .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                .setCullState(cull)
                .createCompositeState(false));
    }
}
