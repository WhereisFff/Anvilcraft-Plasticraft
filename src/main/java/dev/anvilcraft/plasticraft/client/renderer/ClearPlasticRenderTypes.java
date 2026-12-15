package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.BlockRenderPipelineVariant;
import net.minecraft.client.renderer.pipeline.variant.EntityRenderPipelineVariant;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import org.jspecify.annotations.Nullable;

import java.util.function.Function;

/** 透明塑料和内容物共用世界透明通道，普通混合时壳体不写深度。 */
public final class ClearPlasticRenderTypes {
    private static boolean deferredPass;
    private static Vec3 deferredCamera = Vec3.ZERO;
    private static float deferredPartialTick;

    private static final DepthStencilState READ_ONLY = new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false);
    // 原版半透明方块会裁掉低于 10% 的焰尖。普通混合和 OIT 各阶段使用相同的低阈值。
    private static final BlockRenderPipelineVariant FLAME_VARIANT = new BlockRenderPipelineVariant(
        "anvilcraftplasticraft_blue_flame", BlockRenderPipelineVariant.TRANSLUCENT.nonOitColorTargetState(), true, true, 0.01f
    );
    private static final RenderPipeline SORTED_FLAME = RenderPipelines.block(
        new RenderPipelines.BlockParameters(FLAME_VARIANT, null)).toBuilder()
        .withLocation(AnvilcraftPlasticraft.of("pipeline/blue_flame")).withDepthStencilState(READ_ONLY).build();
    private static final RenderType BLUE_FLAME = RenderType.create("anvilcraftplasticraft:blue_flame",
        RenderSetup.builder(ClearPlasticRenderTypes::blueFlamePipeline)
            .withTexture("Sampler0", TextureAtlas.LOCATION_BLOCKS).useLightmap().sortOnUpload().createRenderSetup());
    private static final RenderPipeline BLOCK_SHELL = RenderPipelines.block(
        new RenderPipelines.BlockParameters(BlockRenderPipelineVariant.TRANSLUCENT, null)).toBuilder()
        .withLocation(AnvilcraftPlasticraft.of("pipeline/clear_block")).withDepthStencilState(READ_ONLY).build();
    private static final RenderPipeline MOLDED_SHELL = entityPipeline(null).toBuilder()
        .withLocation(AnvilcraftPlasticraft.of("pipeline/clear_molded")).withDepthStencilState(READ_ONLY).build();
    // 流体的内外侧共用模型法线，背面翻转照明会在熔岩界面留下亮点。
    private static final RenderPipeline OPAQUE_FLUID = RenderPipelines.entity(
        new RenderPipelines.EntityParameters(EntityRenderPipelineVariant.CUTOUT_CULL,
            null)).toBuilder().withLocation(AnvilcraftPlasticraft.of("pipeline/opaque_molded_fluid"))
        .withCull(false).build();
    static final RenderType OPAQUE_MOLDED_FLUID = RenderType.create("anvilcraftplasticraft:opaque_molded_fluid",
        RenderSetup.nonOitBuilder(OPAQUE_FLUID).withTexture("Sampler0", TextureAtlas.LOCATION_BLOCKS)
            .useLightmap().useOverlay().createRenderSetup());
    private static final RenderType BLOCK = RenderType.create("anvilcraftplasticraft:clear_block",
        RenderSetup.builder(stage -> stage == null ? BLOCK_SHELL
                : RenderPipelines.block(new RenderPipelines.BlockParameters(BlockRenderPipelineVariant.TRANSLUCENT, stage)))
            .withTexture("Sampler0", TextureAtlas.LOCATION_BLOCKS).useLightmap().sortOnUpload().createRenderSetup());
    private static final Function<Identifier, RenderType> MOLDED = Util.memoize(texture ->
        RenderType.create("anvilcraftplasticraft:clear_molded",
            RenderSetup.builder(stage -> stage == null ? MOLDED_SHELL : entityPipeline(stage))
                .withTexture("Sampler0", texture).useLightmap().useOverlay().sortOnUpload().createRenderSetup()));

    private static RenderPipeline entityPipeline(@Nullable OitStage stage) {
        return RenderPipelines.entity(new RenderPipelines.EntityParameters(EntityRenderPipelineVariant.TRANSLUCENT_CULL, stage));
    }

    private static RenderPipeline blueFlamePipeline(@Nullable OitStage stage) {
        return stage == null ? SORTED_FLAME : RenderPipelines.block(new RenderPipelines.BlockParameters(FLAME_VARIANT, stage));
    }

    public static void register(RegisterRenderPipelinesEvent event) {
        event.registerDynamicPipelines((registrar, context) -> registrar.registerOit(ClearPlasticRenderTypes::blueFlamePipeline));
        event.registerStaticPipeline(BLOCK_SHELL, RenderPassLayouts.COLOR_DEPTH);
        event.registerStaticPipeline(MOLDED_SHELL, RenderPassLayouts.COLOR_DEPTH);
        event.registerStaticPipeline(OPAQUE_FLUID, RenderPassLayouts.COLOR_DEPTH);
        StickerRenderTypes.register(event);
    }

    private ClearPlasticRenderTypes() {
    }

    public static RenderType block() {
        return BLOCK;
    }

    static RenderType blueFlame() {
        return BLUE_FLAME;
    }

    public static RenderType molded(Identifier texture) {
        return MOLDED.apply(texture);
    }

    public static boolean isDeferredPassActive() {
        return deferredPass;
    }

    public static Vec3 deferredCamera() {
        return deferredCamera;
    }

    public static float deferredPartialTick() {
        return deferredPartialTick;
    }

    public static void beginDeferredPass(Vec3 camera, float partialTick) {
        deferredPass = true;
        deferredCamera = camera;
        deferredPartialTick = partialTick;
    }

    public static void endDeferredPass() {
        deferredPass = false;
    }
}
