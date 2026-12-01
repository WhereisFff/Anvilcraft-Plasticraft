package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.anvilcraft.lib.v2.wheel.api.WheelMenuModel;
import dev.anvilcraft.plasticraft.client.event.ButtonWheels;
import dev.anvilcraft.plasticraft.client.event.PlasticHammerInteractionHandler;
import dev.dubhe.anvilcraft.client.event.WheelLifecycleEventListener;
import dev.dubhe.anvilcraft.client.support.HammerPreviewState;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 塑料工艺的锤轮盘使用铁砧锤的界面缩放，世界预览由各自的目标渲染器绘制。 */
@Mixin(value = WheelLifecycleEventListener.class, remap = false)
abstract class HammerWheelModelMixin {
    @ModifyReturnValue(method = "isHammerWheelModel", at = @At("RETURN"))
    private static boolean plasticraft$includeHammerWheel(boolean original, WheelMenuModel model) {
        return original || plasticraft$ownsWheel(model);
    }

    @Inject(method = "hammerPreview", at = @At("HEAD"), cancellable = true)
    private static void plasticraft$useTargetPreview(WheelMenuModel model, CallbackInfoReturnable<@Nullable HammerPreviewState> cir) {
        if (plasticraft$ownsWheel(model)) {
            cir.setReturnValue(null);
        }
    }

    @Unique
    private static boolean plasticraft$ownsWheel(WheelMenuModel model) {
        return PlasticHammerInteractionHandler.isHammerWheelModel(model) || ButtonWheels.isHammerWheelModel(model);
    }
}
