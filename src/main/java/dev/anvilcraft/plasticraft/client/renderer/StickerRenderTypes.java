package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.OutputTarget;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** 颜料和底材使用不同的深度偏移，同一图集页和混色方式共用材质。 */
enum StickerRenderTypes {
    // 混合图案共用一个正面，预绘只让完全不透明的颜料纹素写入深度。
    FRONT("sticker_ink", -4, 254.5f / 255),
    BACK("sticker_back", -1, 0.1f);

    private static final Set<RenderType> DEFERRED = new HashSet<>();
    private static final Set<RenderType> SUBSTRATES = new HashSet<>();
    private final RenderPipeline solid;
    private final RenderPipeline translucent;
    private final RenderPipeline deferred;
    private final Map<Identifier, RenderType> solidPages = new HashMap<>();
    private final Map<Identifier, RenderType> translucentPages = new HashMap<>();
    private final Map<Identifier, RenderType> deferredPages = new HashMap<>();
    private final Map<Identifier, RenderType> deferredWorldPages = new HashMap<>();

    StickerRenderTypes(String name, float units, float solidCutoff) {
        solid = pipeline(name, units, true, false, solidCutoff);
        translucent = pipeline(name + "_translucent", units, true, true, 0.5f / 255);
        deferred = pipeline(name + "_deferred", units, false, true, 0.5f / 255);
    }

    private static RenderPipeline pipeline(String name, float bias, boolean writeDepth, boolean blended, float cutoff) {
        var pipeline = RenderPipeline.builder(RenderPipelines.ENTITY_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath(AnvilcraftPlasticraft.MOD_ID, "pipeline/" + name))
            .withSampler("Sampler1").withCull(true).withShaderDefine("ALPHA_CUTOUT", cutoff)
            .withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, writeDepth, 0, bias));
        if (blended) {
            pipeline.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT));
        } else {
            pipeline.withShaderDefine("PER_FACE_LIGHTING");
        }
        return pipeline.build();
    }

    RenderType type(Identifier texture, boolean opaque, boolean ordered) {
        if (ordered) {
            boolean world = ClearPlasticRenderTypes.isDeferredPassActive();
            return (world ? deferredWorldPages : deferredPages).computeIfAbsent(texture, page -> {
                var type = create(deferred, page, world ? ClearPlasticRenderTypes.WORLD_TARGET : OutputTarget.ITEM_ENTITY_TARGET, false);
                DEFERRED.add(type);
                if (this == BACK) {
                    SUBSTRATES.add(type);
                }
                return type;
            });
        }
        return opaque ? solidPages.computeIfAbsent(texture, page -> create(solid, page, OutputTarget.MAIN_TARGET, false))
            : translucentPages.computeIfAbsent(texture, page -> create(translucent, page, OutputTarget.ITEM_ENTITY_TARGET, true));
    }

    private static RenderType create(RenderPipeline pipeline, Identifier page, OutputTarget target, boolean sort) {
        var setup = RenderSetup.builder(pipeline).withTexture("Sampler0", page).useLightmap().useOverlay().setOutputTarget(target);
        if (sort) {
            setup.sortOnUpload();
        }
        return RenderType.create(pipeline.getLocation() + "/" + page, setup.createRenderSetup());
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
            side.deferredPages.clear();
            side.deferredWorldPages.clear();
        }
        DEFERRED.clear();
        SUBSTRATES.clear();
    }

    static void register(RegisterRenderPipelinesEvent event) {
        for (var side : values()) {
            event.registerPipeline(side.solid);
            event.registerPipeline(side.translucent);
            event.registerPipeline(side.deferred);
        }
    }
}
