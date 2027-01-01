package dev.anvilcraft.plasticraft.client.renderer;

import com.google.common.collect.MapMaker;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.anvilcraft.plasticraft.item.UniversalPlasticGranuleItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RenderHandEvent;

import java.util.Map;

/** 以手掌为原点，让第一人称和旁观者看到同一段滚动，左右臂分别记录惯性。 */
public final class GranuleInHand {
    private static final Map<AbstractClientPlayer, GranuleRoll> LEFT = new MapMaker().weakKeys().makeMap();
    private static final Map<AbstractClientPlayer, GranuleRoll> RIGHT = new MapMaker().weakKeys().makeMap();

    private GranuleInHand() {
    }

    private static GranuleRoll.Frame frame(AbstractClientPlayer player, HumanoidArm arm) {
        var rolls = arm == HumanoidArm.RIGHT ? RIGHT : LEFT;
        var hand = player.getMainArm() == arm ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        if (!(player.getItemInHand(hand).getItem() instanceof UniversalPlasticGranuleItem)) {
            rolls.remove(player);
            return GranuleRoll.Frame.STILL;
        }
        float time = player.tickCount + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
        var roll = rolls.computeIfAbsent(player, ignored -> new GranuleRoll(time));
        return roll.sample(time, player.isUsingItem() && player.getUsedItemHand() == hand);
    }

    public static void renderHand(RenderHandEvent event) {
        if (!(event.getItemStack().getItem() instanceof UniversalPlasticGranuleItem)) {
            return;
        }
        var player = Minecraft.getInstance().player;
        if (player == null || player.isScoping()) {
            return;
        }
        event.setCanceled(true);
        HumanoidArm arm = event.getHand() == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        int side = arm == HumanoidArm.RIGHT ? 1 : -1;
        var roll = frame(player, arm);
        var pose = event.getPoseStack();
        pose.pushPose();
        float swing = (float) Math.sin(Math.sqrt(event.getSwingProgress()) * Math.PI);
        float lift = Minecraft.getInstance().options.bobView().get() ? roll.amount() : 0;
        pose.translate(side * (0.32f - 0.075f * lift - 0.12f * swing),
            -0.265f - 0.56f * event.getEquipProgress() + 0.05f * lift + 0.06f * swing, -0.66f - 0.13f * swing);
        pose.mulPose(Axis.YP.rotationDegrees(side * (28f + 8f * lift)));
        pose.mulPose(Axis.XP.rotationDegrees(14f + 4f * roll.along() * lift));
        pose.mulPose(Axis.ZP.rotationDegrees(side * (-5f - 8f * roll.across() * lift)));
        if (!player.isInvisible()) {
            renderPalm(event, player, arm, side);
        }
        renderGranules(player, event.getItemStack(), arm, pose, event.getMultiBufferSource(), event.getPackedLight(), roll);
        pose.popPose();
    }

    private static void renderPalm(RenderHandEvent event, AbstractClientPlayer player, HumanoidArm arm, int side) {
        if (!(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player) instanceof PlayerRenderer renderer)) {
            return;
        }
        var pose = event.getPoseStack();
        var buffers = event.getMultiBufferSource();
        float center = player.getSkin().model() == PlayerSkin.Model.SLIM ? 0.5f : 1f;
        pose.pushPose();
        // 原版手臂以肩部为枢轴，绘制时还会加上外撇角，抵消它才能使掌面贴住珠子。
        pose.mulPose(Axis.XP.rotationDegrees(-90));
        pose.translate(side * center / 16, -8f / 16, -2f / 16);
        pose.mulPose(Axis.ZP.rotation(-side * 0.1f));
        pose.translate(side * 5f / 16, -2f / 16, 0);
        if (arm == HumanoidArm.RIGHT) {
            renderer.renderRightHand(pose, buffers, event.getPackedLight(), player);
        } else {
            renderer.renderLeftHand(pose, buffers, event.getPackedLight(), player);
        }
        pose.popPose();
    }

    public static void poseArm(AbstractClientPlayer player, HumanoidArm arm, ModelPart part, boolean oppositeTwoHanded) {
        var roll = frame(player, arm);
        var hand = player.getMainArm() == arm ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        if (!(player.getItemInHand(hand).getItem() instanceof UniversalPlasticGranuleItem)
            || oppositeTwoHanded && !(player.isUsingItem() && player.getUsedItemHand() == hand)) {
            return;
        }
        int side = arm == HumanoidArm.RIGHT ? 1 : -1;
        part.xRot = -1.32f - 0.22f * roll.amount() + 0.06f * roll.along();
        part.yRot = -side * (0.21f + 0.1f * roll.amount());
        part.zRot = side * 0.09f * roll.across();
    }

    public static void renderThirdPerson(LivingEntity entity, ItemStack stack, HumanoidArm arm,
                                         PoseStack pose, MultiBufferSource buffers, int light) {
        if (entity instanceof AbstractClientPlayer player) {
            // 第三人称握点在手臂末端，沿手臂退回两像素即为掌心。
            pose.translate(0, 0, 2f / 16);
            renderGranules(player, stack, arm, pose, buffers, light, frame(player, arm));
        } else {
            GranuleRenderer.render(stack, pose, buffers, light, GranuleRoll.Frame.STILL);
        }
    }

    private static void renderGranules(AbstractClientPlayer player, ItemStack stack, HumanoidArm arm,
                                       PoseStack pose, MultiBufferSource buffers, int light, GranuleRoll.Frame roll) {
        boolean right = arm == HumanoidArm.RIGHT;
        var motion = right ? roll : new GranuleRoll.Frame(-roll.angle(), roll.amount());
        boolean sleeve = player.isModelPartShown(right ? PlayerModelPart.RIGHT_SLEEVE : PlayerModelPart.LEFT_SLEEVE);
        // 皮肤的袖层比手臂表面高四分之一像素。
        pose.translate(0.009f * motion.across(), sleeve ? 0.25f / 16 : 0, 0.011f * motion.along());
        GranuleRenderer.render(stack, pose, buffers, light, motion);
    }
}
