package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.plasticraft.entity.AbstractPlasticEntity;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 远距离同步直接定位后，旧位置的承载预测和剩余插值都已失效。 */
@Mixin(ClientPacketListener.class)
abstract class PlasticPositionSyncMixin {
    @Inject(
        method = "handleEntityPositionSync",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;snapTo(Lnet/minecraft/world/phys/Vec3;FF)V",
            shift = At.Shift.AFTER)
    )
    private void plasticraft$resetAfterSync(CallbackInfo ci, @Local Entity entity) {
        if (entity instanceof AbstractPlasticEntity) {
            entity.getInterpolation().cancel();
        }
    }

    @Inject(method = "setValuesFromPositionPacket", at = @At("RETURN"))
    private static void plasticraft$resetAfterTeleport(CallbackInfoReturnable<Boolean> cir, @Local(argsOnly = true) Entity entity) {
        if (!cir.getReturnValueZ() && entity instanceof AbstractPlasticEntity) {
            entity.getInterpolation().cancel();
        }
    }
}
