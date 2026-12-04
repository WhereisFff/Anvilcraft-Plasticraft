package dev.anvilcraft.plasticraft.client.button;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.anvilcraft.plasticraft.client.renderer.ClearPlasticEntityRenderer;
import dev.anvilcraft.plasticraft.client.renderer.EntityStickerRenderer;
import dev.anvilcraft.plasticraft.client.renderer.StickerGeometry;
import dev.anvilcraft.plasticraft.client.renderer.StickerRenderTarget;
import dev.anvilcraft.plasticraft.entity.collision.PlasticEntityGeometry;
import dev.anvilcraft.plasticraft.init.PlasticraftDataComponents;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** 安装物缓存原始裁片，每次绘制时从当前资源图集取得表面。 */
record MountedStickers(List<EntitySticker> sheets, @Nullable PlasticEntityGeometry shape, boolean transparent) {
    static @Nullable MountedStickers from(ItemStack stack, @Nullable MoldedPlasticData data, boolean transparent) {
        List<EntitySticker> sheets = stack.getOrDefault(PlasticraftDataComponents.ENTITY_STICKERS.get(), List.of());
        return sheets.isEmpty() ? null : new MountedStickers(sheets, transparent || data == null ? null : data.geometry(), transparent);
    }

    private EntityStickerRenderer.Surface surface() {
        return EntityStickerRenderer.surface(this.sheets, this.shape, this.transparent);
    }

    @Nullable AABB bounds() {
        return this.surface().bounds();
    }

    void render(PoseStack pose, MultiBufferSource buffers, int light, int overlay,
                boolean orthographic, StickerRenderTarget target, Body body) {
        var surface = this.surface();
        if (!this.transparent) {
            body.render(pose, buffers);
            surface.render(pose, buffers, null, light, overlay);
            return;
        }
        if (target == StickerRenderTarget.WORLD && ClearPlasticEntityRenderer.collectingMounted()
            && !(buffers instanceof StickerGeometry)) {
            var depth = new StickerGeometry();
            var shells = new StickerGeometry();
            surface.renderDepth(pose, depth, light, overlay);
            body.render(pose, shells);
            surface.renderShell(pose, shells, light, overlay, true);
            ClearPlasticEntityRenderer.collectMounted(depth, shells);
            return;
        }
        var sorted = new StickerGeometry();
        var local = new PoseStack();
        body.render(local, sorted);
        if (target == StickerRenderTarget.WORLD) {
            surface.renderDepth(pose, buffers, light, overlay);
        }
        surface.renderShell(local, sorted, light, overlay, target == StickerRenderTarget.WORLD);
        sorted.draw(pose, buffers, orthographic, target);
    }

    @FunctionalInterface
    interface Body {
        void render(PoseStack pose, MultiBufferSource buffers);
    }
}
