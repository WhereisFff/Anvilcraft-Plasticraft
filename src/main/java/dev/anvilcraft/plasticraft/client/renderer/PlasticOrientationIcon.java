package dev.anvilcraft.plasticraft.client.renderer;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.anvilcraft.plasticraft.client.renderer.entity.PlasticEntityRenderHelper;
import dev.anvilcraft.plasticraft.client.renderer.entity.PlasticEntityRenderTransforms;
import dev.anvilcraft.plasticraft.entity.AbstractPlasticEntity;
import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import dev.anvilcraft.plasticraft.init.PlasticraftDataComponents;
import dev.anvilcraft.plasticraft.item.AbstractPlasticEntityItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/** 轮盘与物品栏使用同一取景方式，保持制品局部轴与放置后的世界方向一致。 */
public final class PlasticOrientationIcon implements SpecialModelRenderer<AbstractPlasticEntity> {
    private static final PlasticOrientationIcon INSTANCE = new PlasticOrientationIcon();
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

    public static boolean setupItemModel(ItemStackRenderState output, ItemStack stack) {
        var entity = INSTANCE.extractArgument(stack);
        if (entity == null) {
            return false;
        }
        var layer = output.newLayer();
        layer.setupSpecialModel(INSTANCE, entity);
        layer.setUsesBlockLight(true);
        output.appendModelIdentityElement(INSTANCE);
        output.appendModelIdentityElement(stack.getItem());
        output.appendModelIdentityElement(stack.getComponentsPatch());
        output.setAnimated();
        return true;
    }

    @Override
    public void submit(@Nullable AbstractPlasticEntity entity, PoseStack parent, SubmitNodeCollector collector,
                       int light, int overlay, boolean foil, int outlineColor) {
        if (entity == null) {
            return;
        }
        var pose = new PoseStack();
        // 原版物品层会减去半格，轮盘的取景原点需要先移到物品模型中心。
        pose.translate(0.5f, 0.5f, 0.5f);
        fit(pose, entity, entity.getOrientation());
        var geometry = PlasticRenderGeometry.forItem(collector);
        PlasticEntityRenderHelper.renderModel(entity, pose, geometry, light);
        geometry.submit(parent, collector, Minecraft.getInstance().gameRenderer.gameRenderState().levelRenderState.cameraRenderState);
    }

    @Override
    public void getExtents(Consumer<Vector3fc> output) {
        output.accept(new Vector3f());
        output.accept(new Vector3f(1));
    }

    @Override
    public @Nullable AbstractPlasticEntity extractArgument(ItemStack stack) {
        return forStack(stack);
    }

    public static void renderWheel(GuiGraphicsExtractor graphics, int size, AbstractPlasticEntity entity, PlasticEntityOrientation orientation) {
        if (size < 2) {
            return;
        }
        var pose = new PoseStack();
        pose.scale(1, -1, -1);
        fit(pose, entity, orientation);
        var geometry = new PlasticRenderGeometry();
        PlasticEntityRenderHelper.renderModel(entity, pose, geometry, LightCoordsUtil.pack(15, 0));
        graphics.nextStratum();
        PlasticGeometryPicture.add(graphics, geometry, -size / 2, -size / 2, size, size, size);
    }

    private static void fit(PoseStack pose, AbstractPlasticEntity entity, PlasticEntityOrientation orientation) {
        var geometry = entity.plasticraft$getGeometry();
        var bounds = geometry.oriented(orientation).bounds();
        var view = new PoseStack();
        var camera = Minecraft.getInstance().getCameraEntity();
        if (camera != null) {
            view.rotate(Axis.XP.rotationDegrees(camera.getXRot()));
            view.rotate(Axis.YP.rotationDegrees(camera.getYRot() + 180));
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
