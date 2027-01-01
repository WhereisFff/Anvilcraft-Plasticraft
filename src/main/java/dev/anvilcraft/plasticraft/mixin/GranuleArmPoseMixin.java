package dev.anvilcraft.plasticraft.mixin;

import dev.anvilcraft.plasticraft.client.renderer.GranuleInHand;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidModel.class)
abstract class GranuleArmPoseMixin {
    @Shadow
    protected abstract ModelPart getArm(HumanoidArm arm);

    @Shadow
    public HumanoidModel.ArmPose leftArmPose;

    @Shadow
    public HumanoidModel.ArmPose rightArmPose;

    // 保留原版攻击、下蹲与游泳对持物姿态的后续修正。
    @Inject(
        method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/HumanoidModel;"
            + "setupAttackAnimation(Lnet/minecraft/world/entity/LivingEntity;F)V")
    )
    private void plasticraft$holdBead(LivingEntity entity, float swing, float amount, float age, float yaw, float pitch, CallbackInfo ci) {
        // 原版用全零参数初始化第一人称手臂，掌心朝向由手持渲染单独控制。
        if (age != 0 && entity instanceof AbstractClientPlayer avatar) {
            GranuleInHand.poseArm(avatar, HumanoidArm.RIGHT, this.getArm(HumanoidArm.RIGHT), this.leftArmPose.isTwoHanded());
            GranuleInHand.poseArm(avatar, HumanoidArm.LEFT, this.getArm(HumanoidArm.LEFT), this.rightArmPose.isTwoHanded());
        }
    }
}
