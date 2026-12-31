package dev.anvilcraft.plasticraft.client.renderer;

import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.client.event.ButtonWheels;
import dev.anvilcraft.plasticraft.mixin.WheelScreenAccessor;
import dev.dubhe.anvilcraft.client.event.HammerEffectRenderEventListener;
import dev.dubhe.anvilcraft.client.init.ModRenderTypes;
import dev.dubhe.anvilcraft.integration.iris.IrisState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.RandomSource;
import net.minecraft.util.context.ContextKey;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;

import java.util.ArrayList;
import java.util.List;

/** 挂载按钮自行渲染模型预览，在聚焦目标处单独绘制铁砧锤的世界坐标轴。 */
@EventBusSubscriber(modid = AnvilcraftPlasticraft.MOD_ID, value = Dist.CLIENT)
public record HammerWheelAxes(BlockPos pos, List<BlockStateModelPart> parts) {
    private static final ContextKey<HammerWheelAxes> AXES = new ContextKey<>(AnvilcraftPlasticraft.of("hammer_wheel_axes"));

    @SubscribeEvent
    public static void extract(ExtractLevelRenderStateEvent event) {
        var client = Minecraft.getInstance();
        if (IrisState.isRenderingShadows() || !(client.gui.screen() instanceof WheelScreenAccessor wheel)) {
            return;
        }
        var model = wheel.plasticraft$model();
        var pos = model.focusTarget();
        if (pos == null || model.focusSelection() == null || !ButtonWheels.isHammerWheelModel(model)) {
            return;
        }
        var axes = client.getModelManager().getStandaloneModel(HammerEffectRenderEventListener.MODEL);
        if (axes != null) {
            var level = event.getLevel();
            List<BlockStateModelPart> parts = new ArrayList<>();
            axes.collectParts(level, pos, level.getBlockState(pos), RandomSource.create(42), parts);
            event.getRenderState().setRenderData(AXES, new HammerWheelAxes(pos, parts));
        }
    }

    @SubscribeEvent
    public static void submit(SubmitCustomGeometryEvent event) {
        var frame = event.getLevelRenderState();
        var axes = frame.getRenderData(AXES);
        if (axes == null) {
            return;
        }
        var camera = frame.cameraRenderState.pos;
        var pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(axes.pos.getX() - camera.x, axes.pos.getY() - camera.y, axes.pos.getZ() - camera.z);
        event.getSubmitNodeCollector().submitBlockModel(pose, ModRenderTypes.TRANSLUCENT_COLORED_OVERLAY,
            axes.parts, BlockModelRenderState.EMPTY_TINTS, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
        pose.popPose();
    }
}
