package dev.anvilcraft.plasticraft.mixin;

import dev.anvilcraft.plasticraft.client.gui.floating.FloatingScreens;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
abstract class FloatingScreenMixin {
    @Inject(method = "renderTransparentBackground", at = @At("HEAD"), cancellable = true)
    private void plasticraft$skipDimming(CallbackInfo callback) {
        if (FloatingScreens.contains((Screen) (Object) this)) {
            callback.cancel();
        }
    }

    // 子界面自带的关闭按钮也只移除此窗口，不能弹出原界面。
    @Inject(method = "onClose", at = @At("HEAD"), cancellable = true)
    private void plasticraft$closeWindow(CallbackInfo callback) {
        var screen = (Screen) (Object) this;
        if (FloatingScreens.contains(screen)) {
            FloatingScreens.close(screen);
            callback.cancel();
        }
    }
}
