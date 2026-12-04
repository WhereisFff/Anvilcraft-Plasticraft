package dev.anvilcraft.plasticraft.client.renderer.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.anvilcraft.plasticraft.client.event.PlasticHammerInteractionHandler;
import dev.anvilcraft.plasticraft.client.renderer.ClearPlasticRenderTypes;
import dev.anvilcraft.plasticraft.client.renderer.EntityStickerRenderer;
import dev.anvilcraft.plasticraft.client.renderer.PlasticRenderGeometry;
import dev.anvilcraft.plasticraft.entity.ResinAnvilEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.phys.Vec3;

/** 持久化弹性树脂砧实体的渲染器。 */
public class ResinAnvilRenderer extends PlasticEntityRenderer<ResinAnvilEntity> {
    public ResinAnvilRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void extractGeometry(
        ResinAnvilEntity entity,
        float partialTick,
        PoseStack pose,
        PlasticRenderGeometry buffers,
        int packedLight
    ) {
        var preview = PlasticHammerInteractionHandler.getPreview(entity);
        if (preview != null) {
            pose.pushPose();
            PlasticEntityRenderTransforms.applyPreview(pose, entity, preview.orientation());
            scaleModel(pose, entity);
            PlasticEntityRenderHelper.renderHammerPreviewModel(
                entity,
                pose,
                buffers,
                preview.valid()
            );
            pose.popPose();
            pose.pushPose();
            PlasticEntityRenderTransforms.applyWorldAlignedPreview(pose, entity);
            PlasticEntityRenderHelper.renderHammerAxis(entity, pose, buffers);
            pose.popPose();
            return;
        }
        if (!entity.stickers().isEmpty() && !ClearPlasticRenderTypes.isDeferredPassActive()
            && entity.level().getEntity(entity.getId()) == entity) {
            return;
        }
        pose.pushPose();
        PlasticEntityRenderTransforms.apply(pose, entity, partialTick);
        scaleModel(pose, entity);
        PlasticEntityRenderHelper.renderBlock(entity, pose, buffers, packedLight);
        pose.popPose();
    }

    public void extractStickerDepth(ResinAnvilEntity entity, float partialTick, PoseStack pose, PlasticRenderGeometry buffers, int light) {
        pose.pushPose();
        PlasticEntityRenderTransforms.apply(pose, entity, partialTick);
        scaleModel(pose, entity);
        EntityStickerRenderer.render(entity.stickers(), pose, buffers, light, OverlayTexture.NO_OVERLAY,
            EntityStickerRenderer.Pass.OPAQUE_DEPTH);
        pose.popPose();
    }

    private static void scaleModel(PoseStack pose, ResinAnvilEntity entity) {
        Vec3 pivot = entity.plasticraft$getGeometry().rotationPivot();
        pose.translate(pivot.x, pivot.y, pivot.z);
        pose.scale(ResinAnvilEntity.MODEL_SCALE, ResinAnvilEntity.MODEL_SCALE, ResinAnvilEntity.MODEL_SCALE);
        pose.translate(-pivot.x, -pivot.y, -pivot.z);
    }

}
