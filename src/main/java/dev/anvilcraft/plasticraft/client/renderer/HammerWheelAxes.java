package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.client.event.ButtonWheels;
import dev.anvilcraft.plasticraft.client.renderer.entity.PlasticEntityRenderTransforms;
import dev.anvilcraft.plasticraft.entity.AbstractPlasticEntity;
import dev.anvilcraft.plasticraft.mixin.WheelScreenAccessor;
import dev.dubhe.anvilcraft.client.event.HammerEffectRenderEventListener;
import dev.dubhe.anvilcraft.client.init.ModRenderTypes;
import dev.dubhe.anvilcraft.integration.iris.IrisState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** 在方向轮盘的聚焦目标处绘制世界坐标轴。 */
@EventBusSubscriber(modid = AnvilcraftPlasticraft.MOD_ID, value = Dist.CLIENT)
public final class HammerWheelAxes {
    private HammerWheelAxes() {
    }

    @SubscribeEvent
    public static void renderMountedAxes(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || IrisState.isRenderingShadows()) {
            return;
        }
        var client = Minecraft.getInstance();
        if (client.level == null || !(client.screen instanceof WheelScreenAccessor wheel)) {
            return;
        }
        var model = wheel.plasticraft$model();
        var pos = model.focusTarget();
        if (pos == null || model.focusSelection() == null || !ButtonWheels.isHammerWheelModel(model)) {
            return;
        }
        var camera = event.getCamera().getPosition();
        var pose = event.getPoseStack();
        pose.pushPose();
        try {
            pose.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
            var buffers = client.renderBuffers().bufferSource();
            render(client.level.getBlockState(pos), client.getBlockRenderer(), pose, buffers);
            buffers.endBatch(ModRenderTypes.TRANSLUCENT_COLORED_OVERLAY);
        } finally {
            pose.popPose();
        }
    }

    public static void render(
        AbstractPlasticEntity entity,
        BlockRenderDispatcher dispatcher,
        PoseStack pose,
        MultiBufferSource buffers
    ) {
        BlockState state = PlasticEntityRenderTransforms.canonicalize(entity.getDisplayState());
        render(state, dispatcher, pose, buffers);
    }

    private static void render(BlockState state, BlockRenderDispatcher dispatcher, PoseStack pose, MultiBufferSource buffers) {
        VertexConsumer consumer = buffers.getBuffer(ModRenderTypes.TRANSLUCENT_COLORED_OVERLAY);
        BakedModel axis = Minecraft.getInstance().getModelManager().getModel(HammerEffectRenderEventListener.MODEL);
        dispatcher.getModelRenderer().renderModel(
            pose.last(),
            consumer,
            state,
            axis,
            1.0F,
            1.0F,
            1.0F,
            LightTexture.FULL_BRIGHT,
            OverlayTexture.NO_OVERLAY
        );
    }
}
