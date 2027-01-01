package dev.anvilcraft.plasticraft.mixin;

import dev.anvilcraft.plasticraft.client.renderer.GranuleInHand;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidModel.class)
abstract class GranuleArmPoseMixin {
    @Shadow
    public abstract ModelPart getArm(HumanoidArm arm);

    // 保留原版攻击、下蹲与游泳对持物姿态的后续修正。
    @Inject(
        method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/HumanoidModel;"
            + "setupAttackAnimation(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V")
    )
    private void plasticraft$holdBead(HumanoidRenderState state, CallbackInfo ci) {
        if (state instanceof AvatarRenderState avatar) {
            GranuleInHand.poseArm(avatar, HumanoidArm.RIGHT, this.getArm(HumanoidArm.RIGHT));
            GranuleInHand.poseArm(avatar, HumanoidArm.LEFT, this.getArm(HumanoidArm.LEFT));
        }
    }
}
