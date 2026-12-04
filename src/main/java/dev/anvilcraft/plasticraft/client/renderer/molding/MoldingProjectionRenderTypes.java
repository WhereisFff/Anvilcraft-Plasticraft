package dev.anvilcraft.plasticraft.client.renderer.molding;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.client.renderer.PlasticRenderGeometry;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.OutputTarget;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** 不透明打印件参与世界深度测试，透明打印件和编辑投影只给最近的表面上色。 */
public final class MoldingProjectionRenderTypes {
    private static final List<RenderPipeline> PIPELINES = new ArrayList<>();
    private static final RenderPipeline OPAQUE_PIPELINE = RenderPipelines.DEBUG_QUADS.toBuilder()
        .withLocation(AnvilcraftPlasticraft.of("pipeline/printed_opaque"))
        .withColorTargetState(ColorTargetState.DEFAULT)
        .withDepthStencilState(DepthStencilState.DEFAULT)
        .build();
    private static final RenderType OPAQUE = RenderType.create("anvilcraftplasticraft:printed_opaque",
        RenderSetup.builder(OPAQUE_PIPELINE).createRenderSetup());
    private static final RenderType VOLUME_DEPTH = projection("volume_depth", true, true);
    private static final RenderType PLANE_DEPTH = projection("plane_depth", false, true);
    private static final RenderType VOLUME_COLOR = projection("volume_color", true, false);
    private static final RenderType PLANE_COLOR = projection("plane_color", false, false);

    private static RenderType projection(String name, boolean cull, boolean depthOnly) {
        // 两遍都进入半透明阶段，才能在原版复制主深度之后共用玻璃的颜色与深度附件。
        ColorTargetState target = new ColorTargetState(Optional.of(BlendFunction.TRANSLUCENT),
            depthOnly ? ColorTargetState.WRITE_NONE : ColorTargetState.WRITE_ALL);
        RenderPipeline pipeline = RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
            .withLocation(AnvilcraftPlasticraft.of("pipeline/projection_" + name))
            .withVertexFormat(DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS)
            .withCull(cull).withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, depthOnly))
            .withColorTargetState(target).build();
        PIPELINES.add(pipeline);
        return RenderType.create("anvilcraftplasticraft:projection_" + name,
            RenderSetup.builder(pipeline).setOutputTarget(OutputTarget.ITEM_ENTITY_TARGET).createRenderSetup());
    }

    public static void register(RegisterRenderPipelinesEvent event) {
        event.registerPipeline(OPAQUE_PIPELINE);
        PIPELINES.forEach(event::registerPipeline);
    }

    private MoldingProjectionRenderTypes() {
    }

    public static VertexConsumer opaque(PlasticRenderGeometry geometry) {
        return geometry.getBuffer(OPAQUE);
    }

    /** 先在透明目标留下外表面深度，再混合颜色，最后由原版绘制默认顺序的舱玻璃。 */
    public static VertexConsumer depth(PlasticRenderGeometry geometry, boolean volume) {
        return geometry.getBuffer(volume ? VOLUME_DEPTH : PLANE_DEPTH, -2);
    }

    public static VertexConsumer color(PlasticRenderGeometry geometry, boolean volume) {
        return geometry.getBuffer(volume ? VOLUME_COLOR : PLANE_COLOR, -1);
    }
}
