package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.plasticraft.client.gui.floating.FloatingScreens;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractContainerScreen.class)
abstract class FloatingContainerMixin {
    @ModifyExpressionValue(
        method = "getHoveredSlot",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/MouseHandler;getScaledXPos(Lcom/mojang/blaze3d/platform/Window;)D")
    )
    private double plasticraft$mouseX(double x) {
        return FloatingScreens.localX((AbstractContainerScreen<?>) (Object) this, x);
    }

    @ModifyExpressionValue(
        method = "getHoveredSlot",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/MouseHandler;getScaledYPos(Lcom/mojang/blaze3d/platform/Window;)D")
    )
    private double plasticraft$mouseY(double y) {
        return FloatingScreens.localY((AbstractContainerScreen<?>) (Object) this, y);
    }

    // 原版即使没有命中控件或槽位也返回 true，嵌入时保留这片区域用于拖动。
    @Inject(
        method = "mouseClicked",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;hasClickedOutside(DD)Z"),
        cancellable = true
    )
    private void plasticraft$dragBackground(
        CallbackInfoReturnable<Boolean> callback, @Local @Nullable SlotWidget slot, @Local(ordinal = 1) boolean widgetClicked
    ) {
        if (!widgetClicked && slot == null && FloatingScreens.contains((AbstractContainerScreen<?>) (Object) this)) {
            callback.setReturnValue(false);
        }
    }

    @Inject(method = "extractCarriedItem", at = @At("HEAD"), cancellable = true)
    private void plasticraft$drawHostCursorOnly(CallbackInfo callback) {
        if (FloatingScreens.contains((AbstractContainerScreen<?>) (Object) this)) {
            callback.cancel();
        }
    }

    @Inject(method = "onClose", at = @At("HEAD"), cancellable = true)
    private void plasticraft$keepHostMenu(CallbackInfo callback) {
        var screen = (AbstractContainerScreen<?>) (Object) this;
        if (FloatingScreens.contains(screen)) {
            FloatingScreens.close(screen);
            callback.cancel();
        }
    }
}
