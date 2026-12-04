package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.item.ItemDisplayContext;
import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.GL30;

import java.util.IdentityHashMap;
import java.util.Map;

public enum StickerRenderTarget {
    CURRENT(RenderStateShard.MAIN_TARGET),
    WORLD(RenderStateShard.TRANSLUCENT_TARGET),
    ITEM(RenderStateShard.ITEM_ENTITY_TARGET);

    private final RenderStateShard.OutputStateShard output;
    private final Map<RenderType, RenderType> types = new IdentityHashMap<>();
    private final Map<RenderType, RenderType> orderedTypes = new IdentityHashMap<>();

    StickerRenderTarget(RenderStateShard.OutputStateShard output) {
        this.output = output;
    }

    public static StickerRenderTarget forItem(ItemDisplayContext context) {
        return context == ItemDisplayContext.GUI || context == ItemDisplayContext.NONE || context.firstPerson() ? CURRENT : ITEM;
    }

    RenderType route(RenderType source, boolean ordered) {
        return (ordered ? orderedTypes : types).computeIfAbsent(source, type -> {
            var state = new State(this, type);
            return new Layer(type, state, ordered);
        });
    }

    static void clear() {
        for (var target : values()) {
            target.types.clear();
            target.orderedTypes.clear();
        }
    }

    static final class Layer extends RenderType {
        private final State state;

        private Layer(RenderType type, State state, boolean ordered) {
            super("plasticraft_sticker_" + state.target.name(), type.format(), type.mode(), type.bufferSize(),
                type.affectsCrumbling(), !ordered && type.sortOnUpload(), state::setup, state::clear);
            this.state = state;
        }

        StickerRenderTarget target() {
            return state.target;
        }
    }

    private static final class State {
        private final StickerRenderTarget target;
        private final RenderType source;
        private final RenderStateShard @Nullable [] shards;
        private int drawFramebuffer;
        private int readFramebuffer;

        private State(StickerRenderTarget target, RenderType source) {
            this.target = target;
            this.source = source;
            if (source instanceof RenderType.CompositeRenderType composite) {
                shards = composite.state().states.stream().map(shard ->
                    shard instanceof RenderStateShard.OutputStateShard ? target.output : shard).toArray(RenderStateShard[]::new);
            } else {
                shards = null;
            }
        }

        private void setup() {
            if (shards != null) {
                for (var shard : shards) {
                    shard.setupRenderState();
                }
                return;
            }
            if (target == CURRENT) {
                drawFramebuffer = GlStateManager.getBoundFramebuffer();
                readFramebuffer = GlStateManager._getInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
            }
            source.setupRenderState();
            if (target == CURRENT) {
                restore();
            } else {
                target.output.setupRenderState();
            }
        }

        private void clear() {
            if (shards != null) {
                for (var shard : shards) {
                    shard.clearRenderState();
                }
                return;
            }
            source.clearRenderState();
            if (target == CURRENT) {
                restore();
            } else {
                target.output.clearRenderState();
            }
        }

        private void restore() {
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawFramebuffer);
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFramebuffer);
        }
    }
}
