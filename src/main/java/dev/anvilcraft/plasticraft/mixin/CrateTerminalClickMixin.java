package dev.anvilcraft.plasticraft.mixin;

import dev.anvilcraft.plasticraft.molding.product.storage.InventoryCrateAccess;
import dev.dubhe.anvilcraft.client.event.ClientEventListener;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ClientEventListener.class, remap = false)
abstract class CrateTerminalClickMixin {
    // 即使刚按 Esc 收起预览，右键也应继续交给板条箱浮窗。
    @Inject(method = "onScreenMousePressedTerminal", at = @At("HEAD"), cancellable = true)
    private static void plasticraft$open(ScreenEvent.MouseButtonPressed.Pre event, CallbackInfo callback) {
        if (event.getButton() == 1 && event.getScreen() instanceof AbstractContainerScreen<?> screen) {
            var slot = ((InventoryWindowSlotAccessor) screen).plasticraft$slotAt(event.getMouseX(), event.getMouseY());
            if (slot != null && InventoryCrateAccess.isCrate(slot.getItem())) {
                callback.cancel();
            }
        }
    }
}
