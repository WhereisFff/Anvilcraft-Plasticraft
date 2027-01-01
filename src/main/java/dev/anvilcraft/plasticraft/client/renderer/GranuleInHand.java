package dev.anvilcraft.plasticraft.client.renderer;

import com.google.common.collect.MapMaker;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.item.UniversalPlasticGranuleItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.ClientAvatarEntity;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.PlayerModelType;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.renderstate.AvatarRenderStateModifier;
import net.neoforged.neoforge.client.renderstate.RegisterRenderStateModifiersEvent;

import java.util.Map;

/** 以手掌为原点，让第一人称和旁观者看到同一段滚动，左右臂分别记录惯性。 */
public final class GranuleInHand extends AvatarRenderStateModifier {
    private static final ContextKey<GranuleRoll.Frame> LEFT = new ContextKey<>(AnvilcraftPlasticraft.of("left_bead"));
    private static final ContextKey<GranuleRoll.Frame> RIGHT = new ContextKey<>(AnvilcraftPlasticraft.of("right_bead"));
    private final Map<Avatar, GranuleRoll> left = new MapMaker().weakKeys().makeMap();
    private final Map<Avatar, GranuleRoll> right = new MapMaker().weakKeys().makeMap();

    public static void register(RegisterRenderStateModifiersEvent event) {
        event.registerAvatarEntityModifier(new GranuleInHand());
    }

    @Override
    public <T extends Avatar & ClientAvatarEntity> void accept(T avatar, AvatarRenderState state) {
        extract(avatar, state, HumanoidArm.LEFT, this.left, LEFT);
        extract(avatar, state, HumanoidArm.RIGHT, this.right, RIGHT);
    }

    private static void extract(Avatar avatar, AvatarRenderState state, HumanoidArm arm,
                                Map<Avatar, GranuleRoll> rolls, ContextKey<GranuleRoll.Frame> key) {
        if (!(state.getUseItemStackForArm(arm).getItem() instanceof UniversalPlasticGranuleItem)) {
            rolls.remove(avatar);
            return;
        }
        var roll = rolls.computeIfAbsent(avatar, ignored -> new GranuleRoll(state.ageInTicks));
        boolean rolling = state.isUsingItem && state.useItemHand.asArm(state.mainArm) == arm;
        state.setRenderData(key, roll.sample(state.ageInTicks, rolling));
    }

    private static GranuleRoll.Frame frame(AvatarRenderState state, HumanoidArm arm) {
        var frame = state.getRenderData(arm == HumanoidArm.RIGHT ? RIGHT : LEFT);
        return frame == null ? GranuleRoll.Frame.STILL : frame;
    }

    public static void renderHand(RenderHandEvent event) {
        if (!(event.getItemStack().getItem() instanceof UniversalPlasticGranuleItem)) {
            return;
        }
        var player = event.getPlayerState();
        var state = player.avatarRenderState;
        var held = player.firstPersonHandsAndItems;
        if (state == null || held.isScoping) {
            return;
        }
        event.setCanceled(true);
        HumanoidArm arm = event.getHand().asArm(state.mainArm);
        int side = arm == HumanoidArm.RIGHT ? 1 : -1;
        var roll = frame(state, arm);
        var pose = event.getPoseStack();
        pose.pushPose();
        float swing = (float) Math.sin(Math.sqrt(event.getSwingProgress()) * Math.PI);
        float lift = Minecraft.getInstance().options.bobView().get() ? roll.amount() : 0;
        pose.translate(side * (0.32f - 0.075f * lift - 0.12f * swing),
            -0.265f - 0.56f * event.getEquipProgress() + 0.05f * lift + 0.06f * swing, -0.66f - 0.13f * swing);
        pose.rotateDegrees(Axis.YP, side * (28f + 8f * lift));
        pose.rotateDegrees(Axis.XP, 14f + 4f * roll.along() * lift);
        pose.rotateDegrees(Axis.ZP, side * (-5f - 8f * roll.across() * lift));
        if (!state.isInvisible) {
            submitPalm(event, state, arm, side);
        }
        var item = event.getHand() == InteractionHand.MAIN_HAND ? held.mainHandRenderState : held.offHandRenderState;
        submitGranules(state, arm, pose,
            () -> item.submit(pose, event.getSubmitNodeCollector(), event.getPackedLight(), OverlayTexture.NO_OVERLAY, 0));
        pose.popPose();
    }

    private static void submitPalm(RenderHandEvent event, AvatarRenderState state, HumanoidArm arm, int side) {
        AvatarRenderer<?> renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(state);
        var pose = event.getPoseStack();
        var collector = event.getSubmitNodeCollector();
        var skin = state.skin.body().texturePath();
        boolean sleeve = hasSleeve(state, arm);
        float center = state.skin.model() == PlayerModelType.SLIM ? 0.5f : 1f;
        pose.pushPose();
        // 原版手臂以肩部为枢轴，绘制时还会加上外撇角；抵消它才能使掌面贴住珠子。
        pose.rotateDegrees(Axis.XP, -90);
        pose.translate(side * center / 16, -8f / 16, -2f / 16);
        pose.rotate(Axis.ZP, -side * 0.1f);
        pose.translate(side * 5f / 16, -2f / 16, 0);
        int light = event.getPackedLight();
        if (!ClientHooks.renderSpecificFirstPersonArm(pose, collector, light, skin, sleeve, event.getPlayerState(),
            arm, renderer.getModel().getArm(arm))) {
            if (arm == HumanoidArm.RIGHT) {
                renderer.submitRightHand(pose, collector, light, skin, sleeve);
            } else {
                renderer.submitLeftHand(pose, collector, light, skin, sleeve);
            }
        }
        pose.popPose();
    }

    public static void poseArm(AvatarRenderState state, HumanoidArm arm, ModelPart part) {
        if (!(state.getUseItemStackForArm(arm).getItem() instanceof UniversalPlasticGranuleItem)
            || state.getArmPose(arm.getOpposite()).affectsOffhandPose()
                && !(state.isUsingItem && state.useItemHand.asArm(state.mainArm) == arm)) {
            return;
        }
        var roll = frame(state, arm);
        int side = arm == HumanoidArm.RIGHT ? 1 : -1;
        part.xRot = -1.32f - 0.22f * roll.amount() + 0.06f * roll.along();
        part.yRot = -side * (0.21f + 0.1f * roll.amount());
        part.zRot = side * 0.09f * roll.across();
    }

    public static void submitThirdPerson(AvatarRenderState state, HumanoidArm arm, PoseStack pose, Runnable submit) {
        // 第三人称握点在手臂末端，沿手臂退回两像素即为掌心。
        pose.translate(0, 0, 2f / 16);
        submitGranules(state, arm, pose, submit);
    }

    private static boolean hasSleeve(AvatarRenderState state, HumanoidArm arm) {
        return arm == HumanoidArm.RIGHT ? state.showRightSleeve : state.showLeftSleeve;
    }

    private static void submitGranules(AvatarRenderState state, HumanoidArm arm, PoseStack pose, Runnable submit) {
        var roll = frame(state, arm);
        var motion = arm == HumanoidArm.RIGHT ? roll : new GranuleRoll.Frame(-roll.angle(), roll.amount());
        // 皮肤的袖层比手臂表面高四分之一像素。
        pose.translate(0.009f * motion.across(), hasSleeve(state, arm) ? 0.25f / 16 : 0, 0.011f * motion.along());
        ScopedValue.where(GranuleRoll.HAND, motion).run(submit);
    }
}
