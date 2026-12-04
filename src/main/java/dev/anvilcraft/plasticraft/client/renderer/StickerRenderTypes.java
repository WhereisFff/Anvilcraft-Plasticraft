package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public enum StickerRenderTypes {
    FRONT(-4), BACK(-1);

    private static ShaderInstance shader;

    public static void registerShader(RegisterShadersEvent event) {
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), AnvilcraftPlasticraft.of("sticker_translucent"),
                DefaultVertexFormat.NEW_ENTITY), loaded -> shader = loaded);
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to load sticker shader", exception);
        }
    }

    private RenderStateShard.ShaderStateShard shader(boolean opaque) {
        float cutoff = !opaque ? 0.5F / 255 : this == FRONT ? 254.5F / 255 : 0.1F;
        return new RenderStateShard.ShaderStateShard(() -> {
            var current = Objects.requireNonNull(shader);
            current.safeGetUniform("AlphaCutoff").set(cutoff);
            return current;
        });
    }

    private final float depthBias;
    private final RenderStateShard.LayeringStateShard layering;

    StickerRenderTypes(float depthBias) {
        this.depthBias = depthBias;
        this.layering = new RenderStateShard.LayeringStateShard("sticker_" + name(), () -> {
            RenderSystem.polygonOffset(0.0F, depthBias);
            RenderSystem.enablePolygonOffset();
        }, () -> {
            RenderSystem.polygonOffset(0.0F, 0.0F);
            RenderSystem.disablePolygonOffset();
        });
    }

    float depthBias() {
        return depthBias;
    }

    private static final Set<RenderType> DEFERRED = new HashSet<>();
    private static final Set<RenderType> SUBSTRATES = new HashSet<>();

    private record Page(ResourceLocation texture, boolean opaque, boolean ordered) {
    }

    private final Map<Page, RenderType> pages = new HashMap<>();

    RenderType type(ResourceLocation texture, boolean opaque, boolean ordered) {
        return pages.computeIfAbsent(new Page(texture, opaque, ordered), key -> {
            var state = RenderType.CompositeState.builder()
                .setShaderState(shader(opaque))
                .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false))
                .setLightmapState(RenderStateShard.LIGHTMAP)
                .setOverlayState(RenderStateShard.OVERLAY)
                .setCullState(RenderStateShard.CULL)
                .setLayeringState(layering)
                .setWriteMaskState(ordered ? RenderStateShard.COLOR_WRITE : RenderStateShard.COLOR_DEPTH_WRITE);
            if (!opaque || ordered) {
                state.setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setOutputState(RenderStateShard.ITEM_ENTITY_TARGET);
            }
            var type = RenderType.create("plasticraft_sticker_" + name(), DefaultVertexFormat.NEW_ENTITY,
                VertexFormat.Mode.QUADS, 1536, false, !opaque && !ordered, state.createCompositeState(true));
            if (ordered) {
                DEFERRED.add(type);
            }
            if (this == BACK) {
                SUBSTRATES.add(type);
            }
            return type;
        });
    }

    static boolean isDeferred(RenderType type) {
        return DEFERRED.contains(type);
    }

    static int coplanarOrder(RenderType type) {
        return SUBSTRATES.contains(type) ? -1 : DEFERRED.contains(type) ? 1 : 0;
    }

    static void clear() {
        for (var side : values()) {
            side.pages.clear();
        }
        StickerRenderTarget.clear();
        DEFERRED.clear();
        SUBSTRATES.clear();
    }
}
