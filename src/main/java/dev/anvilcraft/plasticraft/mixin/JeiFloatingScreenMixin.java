package dev.anvilcraft.plasticraft.mixin;

import dev.anvilcraft.plasticraft.client.gui.floating.FloatingScreens;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 容器会为每个子界面发布前景事件，JEI 的全屏物品列表只应由原界面绘制一次。 */
@Pseudo
@Mixin(targets = "mezz.jei.gui.events.GuiEventHandler", remap = false)
abstract class JeiFloatingScreenMixin {
    @Inject(method = "drawForScreenForeground", at = @At("HEAD"), cancellable = true)
    private void plasticraft$skipChild(Screen screen, GuiGraphicsExtractor graphics, int x, int y, CallbackInfo callback) {
        if (FloatingScreens.contains(screen)) {
            callback.cancel();
        }
    }
}
