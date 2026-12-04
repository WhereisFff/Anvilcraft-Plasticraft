package dev.anvilcraft.plasticraft.client.renderer.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.anvilcraft.plasticraft.client.event.PlasticHammerInteractionHandler;
import dev.anvilcraft.plasticraft.client.renderer.ClearPlasticRenderTypes;
import dev.anvilcraft.plasticraft.client.renderer.HammerWheelAxes;
import dev.anvilcraft.plasticraft.entity.ResinAnvilEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.Vec3;

/** 持久化弹性树脂砧实体的渲染器。 */
public class ResinAnvilRenderer extends EntityRenderer<ResinAnvilEntity> {
    private final BlockRenderDispatcher dispatcher;

    public ResinAnvilRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
        this.dispatcher = context.getBlockRenderDispatcher();
    }

    @Override
    public void render(
        ResinAnvilEntity entity,
        float yaw,
        float partialTick,
        PoseStack pose,
        MultiBufferSource buffers,
        int packedLight
    ) {
        var preview = PlasticHammerInteractionHandler.getPreview(entity);
        if (preview != null) {
            pose.pushPose();
            PlasticEntityRenderTransforms.applyPreview(pose, entity, preview.orientation());
            scaleModel(pose, entity);
            PlasticEntityRenderHelper.renderHammerPreviewModel(
                entity,
                this.dispatcher,
                pose,
                buffers,
                preview.valid()
            );
            pose.popPose();
            pose.pushPose();
            PlasticEntityRenderTransforms.applyWorldAlignedPreview(pose, entity);
            HammerWheelAxes.render(entity, this.dispatcher, pose, buffers);
            pose.popPose();
            super.render(entity, yaw, partialTick, pose, buffers, packedLight);
            return;
        }
        boolean deferred = ClearPlasticRenderTypes.isDeferredPassActive();
        if (!deferred && !entity.stickers().isEmpty() && entity.level().getEntity(entity.getId()) == entity) {
            super.render(entity, yaw, partialTick, pose, buffers, packedLight);
            return;
        }
        pose.pushPose();
        PlasticEntityRenderTransforms.apply(pose, entity, partialTick);
        scaleModel(pose, entity);
        PlasticEntityRenderHelper.renderBlock(entity, this.dispatcher, pose, buffers, packedLight);
        pose.popPose();
        if (!deferred) {
            super.render(entity, yaw, partialTick, pose, buffers, packedLight);
        }
    }

    private static void scaleModel(PoseStack pose, ResinAnvilEntity entity) {
        Vec3 pivot = entity.plasticraft$getGeometry().rotationPivot();
        pose.translate(pivot.x, pivot.y, pivot.z);
        pose.scale(ResinAnvilEntity.MODEL_SCALE, ResinAnvilEntity.MODEL_SCALE, ResinAnvilEntity.MODEL_SCALE);
        pose.translate(-pivot.x, -pivot.y, -pivot.z);
    }

    @Override
    public ResourceLocation getTextureLocation(ResinAnvilEntity entity) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}
