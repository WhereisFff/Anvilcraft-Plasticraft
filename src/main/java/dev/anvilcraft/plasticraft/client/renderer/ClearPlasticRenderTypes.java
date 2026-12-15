package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.OutputTarget;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;

import java.util.function.Function;

/** 透明塑料在世界半透明阶段之后写入同一目标，并保留自身颜色进行 alpha 混合。 */
public final class ClearPlasticRenderTypes {
    private static boolean deferredPass;
    private static Vec3 deferredCamera = Vec3.ZERO;
    private static float deferredPartialTick;

    // 半透明地形与实体使用不同的深度附件，罐壁和水必须在地形阶段共享同一份深度。
    static final OutputTarget WORLD_TARGET = new OutputTarget(
        "plasticraft_translucent", () -> Minecraft.getInstance().levelRenderer.getTranslucentTarget()
    );
    private static final RenderPipeline BLOCK_SHELL = shell("clear_block", RenderPipelines.TRANSLUCENT_BLOCK);
    private static final RenderPipeline MOLDED_SHELL = shell("clear_molded", RenderPipelines.ENTITY_TRANSLUCENT_CULL);
    // 流体的内外侧共用模型法线，背面翻转照明会在熔岩界面留下亮点。
    private static final RenderPipeline OPAQUE_FLUID = RenderPipeline.builder(RenderPipelines.ENTITY_SNIPPET)
        .withLocation(AnvilcraftPlasticraft.of("pipeline/opaque_molded_fluid"))
        .withSampler("Sampler1").withShaderDefine("ALPHA_CUTOUT", 0.1f).withCull(false).build();
    static final RenderType OPAQUE_MOLDED_FLUID = RenderType.create("anvilcraftplasticraft:opaque_molded_fluid",
        RenderSetup.builder(OPAQUE_FLUID).withTexture("Sampler0", TextureAtlas.LOCATION_BLOCKS)
            .useLightmap().useOverlay().createRenderSetup());
    private static final RenderType BLOCK = type("clear_block", BLOCK_SHELL, TextureAtlas.LOCATION_BLOCKS, false, WORLD_TARGET);
    private static final RenderType BLUE_FLAME = type(
        "blue_flame", BLOCK_SHELL, TextureAtlas.LOCATION_BLOCKS, false, OutputTarget.ITEM_ENTITY_TARGET
    );
    private static final RenderType FLUID = type("clear_fluid", RenderPipelines.TRANSLUCENT_BLOCK, TextureAtlas.LOCATION_BLOCKS, false, WORLD_TARGET);
    private static final RenderType MOLDED_FLUID = type("molded_fluid", RenderPipelines.ENTITY_TRANSLUCENT_CULL, TextureAtlas.LOCATION_BLOCKS, true, WORLD_TARGET);
    private static final Function<Identifier, RenderType> MOLDED = Util.memoize(texture -> type("clear_molded", MOLDED_SHELL, texture, true, WORLD_TARGET));
    private static final Function<Identifier, RenderType> ITEM = Util.memoize(texture -> type(
        "clear_item", RenderPipelines.ENTITY_TRANSLUCENT_CULL, texture, true, OutputTarget.MAIN_TARGET
    ));
    static final RenderType ORDERED_ITEM_BLOCK = type(
        "clear_item_block", MOLDED_SHELL, TextureAtlas.LOCATION_BLOCKS, true, OutputTarget.ITEM_ENTITY_TARGET
    );

    private static RenderPipeline shell(String name, RenderPipeline base) {
        return base.toBuilder().withLocation(Identifier.fromNamespaceAndPath(AnvilcraftPlasticraft.MOD_ID, "pipeline/" + name))
            .withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, false)).build();
    }

    private static RenderType type(String name, RenderPipeline pipeline, Identifier texture, boolean overlay, OutputTarget target) {
        var setup = RenderSetup.builder(pipeline).withTexture("Sampler0", texture).useLightmap().sortOnUpload()
            .setOutputTarget(target);
        if (overlay) {
            setup.useOverlay();
        }
        return RenderType.create("anvilcraftplasticraft:" + name, setup.createRenderSetup());
    }

    public static void register(RegisterRenderPipelinesEvent event) {
        event.registerPipeline(BLOCK_SHELL);
        event.registerPipeline(MOLDED_SHELL);
        event.registerPipeline(OPAQUE_FLUID);
        StickerRenderTypes.register(event);
    }

    private ClearPlasticRenderTypes() {
    }

    public static RenderType block() {
        return BLOCK;
    }

    static RenderType blueFlame() {
        // 透明锅在地形之后单独绘制，火焰与锅壁必须读取同一份深度。
        return deferredPass ? BLOCK : BLUE_FLAME;
    }

    public static RenderType fluid() {
        return FLUID;
    }

    public static RenderType moldedFluid() {
        return MOLDED_FLUID;
    }

    public static RenderType molded(Identifier texture) {
        return MOLDED.apply(texture);
    }

    static RenderType item(Identifier texture) {
        return ITEM.apply(texture);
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
