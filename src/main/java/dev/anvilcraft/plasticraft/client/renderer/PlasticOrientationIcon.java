package dev.anvilcraft.plasticraft.client.renderer;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.anvilcraft.plasticraft.client.renderer.entity.PlasticEntityRenderHelper;
import dev.anvilcraft.plasticraft.client.renderer.entity.PlasticEntityRenderTransforms;
import dev.anvilcraft.plasticraft.entity.AbstractPlasticEntity;
import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import dev.anvilcraft.plasticraft.init.PlasticraftDataComponents;
import dev.anvilcraft.plasticraft.item.AbstractPlasticEntityItem;
import dev.dubhe.anvilcraft.client.support.RenderSupport;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** 轮盘与物品栏使用同一取景方式，保持制品局部轴与放置后的世界方向一致。 */
public final class PlasticOrientationIcon {
    private static final Cache<ItemStack, Preview> PREVIEWS = CacheBuilder.newBuilder().weakKeys().build();

    private PlasticOrientationIcon() {
    }

    public static void clearItemPreviews() {
        PREVIEWS.invalidateAll();
    }

    private static @Nullable AbstractPlasticEntity forStack(ItemStack stack) {
        var level = Minecraft.getInstance().level;
        if (level == null || stack.isEmpty() || !(stack.getItem() instanceof AbstractPlasticEntityItem<?> item)) {
            return null;
        }
        var orientation = stack.get(PlasticraftDataComponents.PLACEMENT_ORIENTATION.get());
        if (orientation == null) {
            return null;
        }
        var components = stack.getComponentsPatch();
        var preview = PREVIEWS.getIfPresent(stack);
        if (preview != null && preview.entity().level() == level && preview.components().equals(components)) {
            return preview.entity();
        }
        var entity = item.createOrientationPreview(level, stack, orientation);
        if (entity != null) {
            PREVIEWS.put(stack, new Preview(components, entity));
        }
        return entity;
    }

    public static boolean renderItem(ItemStack stack, PoseStack pose, MultiBufferSource buffers, int light) {
        var entity = forStack(stack);
        if (entity == null) {
            return false;
        }
        render(pose, entity, entity.getOrientation(), buffers, light);
        return true;
    }

    public static void renderWheel(PoseStack pose, int size, AbstractPlasticEntity entity, PlasticEntityOrientation orientation) {
        if (size < 2) {
            return;
        }
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        pose.pushPose();
        pose.scale(size, -size, size);
        RenderSystem.setupGui3DDiffuseLighting(RenderSupport.L1, RenderSupport.L2);
        render(pose, entity, orientation, buffers, LightTexture.FULL_BLOCK);
        buffers.endBatch();
        pose.popPose();
    }

    private static void render(PoseStack pose, AbstractPlasticEntity entity, PlasticEntityOrientation orientation,
                               MultiBufferSource buffers, int light) {
        pose.pushPose();
        fit(pose, entity, orientation);
        PlasticEntityRenderHelper.renderModel(entity, Minecraft.getInstance().getBlockRenderer(), pose, buffers, light);
        pose.popPose();
    }

    private static void fit(PoseStack pose, AbstractPlasticEntity entity, PlasticEntityOrientation orientation) {
        var geometry = entity.plasticraft$getGeometry();
        var bounds = geometry.oriented(orientation).bounds();
        var view = new PoseStack();
        var camera = Minecraft.getInstance().getCameraEntity();
        if (camera != null) {
            view.mulPose(Axis.XP.rotationDegrees(camera.getXRot()));
            view.mulPose(Axis.YP.rotationDegrees(camera.getYRot() + 180));
        }
        var rotation = view.last().pose();
        double width = Math.abs(rotation.m00()) * bounds.getXsize() + Math.abs(rotation.m10()) * bounds.getYsize()
            + Math.abs(rotation.m20()) * bounds.getZsize();
        double height = Math.abs(rotation.m01()) * bounds.getXsize() + Math.abs(rotation.m11()) * bounds.getYsize()
            + Math.abs(rotation.m21()) * bounds.getZsize();
        float scale = (float) (0.7f / Math.max(1, Math.max(width, height)));
        pose.scale(scale, scale, scale);
        pose.mulPose(rotation);
        var offset = geometry.entityOrigin().subtract(bounds.getCenter());
        pose.translate(offset.x, offset.y, offset.z);
        PlasticEntityRenderTransforms.apply(pose, entity, orientation);
    }

    private record Preview(DataComponentPatch components, AbstractPlasticEntity entity) {
    }
}
