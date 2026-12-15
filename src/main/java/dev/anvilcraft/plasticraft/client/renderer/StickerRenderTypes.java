package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** 颜料和底材使用不同的深度偏移，同一图集页和混色方式共用材质。 */
enum StickerRenderTypes {
    // 反向深度缓冲中较大的偏移更靠近镜头，正面颜料必须位于底纸之前。
    FRONT("sticker_ink", 4, 254.5f / 255),
    BACK("sticker_back", 1, 0.1f);

    private static final Set<RenderType> DEFERRED = new HashSet<>();
    private static final Set<RenderType> SUBSTRATES = new HashSet<>();
    private final Identifier name;
    private final float bias;
    private final RenderPipeline solid;
    private final Map<Identifier, RenderType> solidPages = new HashMap<>();
    private final Map<Identifier, RenderType> translucentPages = new HashMap<>();
    private final Map<Identifier, RenderType> orderedPages = new HashMap<>();

    StickerRenderTypes(String name, float bias, float solidCutoff) {
        this.name = AnvilcraftPlasticraft.of(name);
        this.bias = bias;
        this.solid = base(solidCutoff)
            .withLocation(AnvilcraftPlasticraft.of("pipeline/" + name + "_solid"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER1).withBindGroupLayout(BindGroupLayouts.SAMPLER2)
            .withShaderDefine("PER_FACE_LIGHTING")
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, true, 0, bias))
            .withColorTargetState(ColorTargetState.DEFAULT).build();
    }

    private static RenderPipeline.Builder base(float cutoff) {
        return RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
            .withVertexShader("core/entity").withFragmentShader("core/entity")
            .withBindGroupLayout(BindGroupLayouts.LIGHTING).withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withShaderDefine("ALPHA_CUTOUT", cutoff);
    }

    private RenderPipeline pipeline(@Nullable OitStage stage) {
        return RenderPipelines.dynamicPipeline(stage, this.name, pass -> {
            // 三个子通道必须使用相同的深度偏移和透明度阈值，避免细笔画只参与部分通道。
            var pipeline = RenderPipelines.finishDynamicPipeline(
                base(0.5f / 255), this.name, true, pass,
                normal -> normal.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT)),
                null, null,
                color -> color.withBindGroupLayout(BindGroupLayouts.SAMPLER1).withBindGroupLayout(BindGroupLayouts.SAMPLER2),
                null
            );
            return pipeline.toBuilder()
                .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false, 0, this.bias)).build();
        });
    }

    RenderType type(Identifier texture, boolean opaque, boolean ordered) {
        if (opaque) {
            return solidPages.computeIfAbsent(texture, page -> create(page, true, false));
        }
        if (!ordered) {
            return translucentPages.computeIfAbsent(texture, page -> create(page, false, true));
        }
        return orderedPages.computeIfAbsent(texture, page -> {
            var type = create(page, false, false);
            DEFERRED.add(type);
            if (this == BACK) {
                SUBSTRATES.add(type);
            }
            return type;
        });
    }

    private RenderType create(Identifier page, boolean opaque, boolean sort) {
        var setup = opaque ? RenderSetup.nonOitBuilder(solid) : RenderSetup.builder(this::pipeline);
        if (sort) {
            setup.sortOnUpload();
        }
        return RenderType.create(name + "/" + page, setup.withTexture("Sampler0", page)
            .useLightmap().useOverlay().createRenderSetup());
    }

    static boolean isDeferred(RenderType type) {
        return DEFERRED.contains(type);
    }

    static int coplanarOrder(RenderType type) {
        return SUBSTRATES.contains(type) ? -1 : DEFERRED.contains(type) ? 1 : 0;
    }

    static void clear() {
        for (var side : values()) {
            side.solidPages.clear();
            side.translucentPages.clear();
            side.orderedPages.clear();
        }
        DEFERRED.clear();
        SUBSTRATES.clear();
    }

    static void register(RegisterRenderPipelinesEvent event) {
        for (var side : values()) {
            event.registerStaticPipeline(side.solid, RenderPassLayouts.COLOR_DEPTH);
            event.registerDynamicPipelines((registrar, context) -> registrar.registerOit(side::pipeline));
        }
    }
}
