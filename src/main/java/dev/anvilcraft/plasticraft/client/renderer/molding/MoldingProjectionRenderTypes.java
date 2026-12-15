package dev.anvilcraft.plasticraft.client.renderer.molding;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.client.renderer.PlasticRenderGeometry;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.DebugPrimitiveRenderPipelineVariant;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import org.jspecify.annotations.Nullable;

/** 实体只绘制外表面，零厚度面允许从两侧观察。透明投影与舱玻璃一起合成。 */
public final class MoldingProjectionRenderTypes {
    private static final Identifier VOLUME_ID = AnvilcraftPlasticraft.of("projection_volume");
    private static final RenderPipeline OPAQUE_PIPELINE = RenderPipelines.debugPrimitive(
        new RenderPipelines.DebugPrimitiveParameters(DebugPrimitiveRenderPipelineVariant.QUADS, null)).toBuilder()
        .withLocation(AnvilcraftPlasticraft.of("pipeline/printed_opaque"))
        .withColorTargetState(ColorTargetState.DEFAULT).withDepthStencilState(DepthStencilState.DEFAULT).build();
    private static final RenderType OPAQUE = RenderType.create("anvilcraftplasticraft:printed_opaque",
        RenderSetup.nonOitBuilder(OPAQUE_PIPELINE).createRenderSetup());
    private static final RenderType VOLUME = RenderType.create("anvilcraftplasticraft:projection_volume",
        RenderSetup.builder(MoldingProjectionRenderTypes::volumePipeline).sortOnUpload().createRenderSetup());

    private MoldingProjectionRenderTypes() {
    }

    private static RenderPipeline volumePipeline(@Nullable OitStage stage) {
        var base = RenderPipelines.debugPrimitive(
            new RenderPipelines.DebugPrimitiveParameters(DebugPrimitiveRenderPipelineVariant.QUADS, stage));
        return RenderPipelines.dynamicPipeline(stage, VOLUME_ID, pass -> base.toBuilder().withCull(true)
            .withLocation(AnvilcraftPlasticraft.of(base.getLocation().getPath() + "_volume")).build());
    }

    public static void register(RegisterRenderPipelinesEvent event) {
        event.registerStaticPipeline(OPAQUE_PIPELINE, RenderPassLayouts.COLOR_DEPTH);
        event.registerDynamicPipelines((registrar, context) -> registrar.registerOit(MoldingProjectionRenderTypes::volumePipeline));
    }

    public static VertexConsumer opaque(PlasticRenderGeometry geometry) {
        return geometry.getBuffer(OPAQUE);
    }

    public static VertexConsumer color(PlasticRenderGeometry geometry, boolean volume) {
        return geometry.getBuffer(volume ? VOLUME : RenderTypes.debugQuads(), -1);
    }
}
