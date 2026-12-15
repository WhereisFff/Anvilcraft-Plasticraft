package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.anvilcraft.plasticraft.client.gui.floating.FloatingScreens;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(MouseHandler.class)
abstract class FloatingMouseMixin {
    // NeoForge 的拖动事件在 mouseMoved 之后触发，须在此处阻止下层界面先处理移动。
    @WrapOperation(
        method = "handleAccumulatedMovement",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;mouseMoved(DD)V")
    )
    private void plasticraft$move(Screen screen, double x, double y, Operation<Void> original) {
        if (!FloatingScreens.mouseMoved(screen, x, y)) {
            original.call(screen, x, y);
        }
    }
}
