package dev.anvilcraft.plasticraft.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import dev.anvilcraft.plasticraft.client.gui.screen.InventoryWindows;
import dev.dubhe.anvilcraft.client.event.TerminalKeyMappingEventListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = TerminalKeyMappingEventListener.class, remap = false)
abstract class CrateTerminalShortcutMixin {
    @Inject(method = "tryOpenTerminal", at = @At("TAIL"), cancellable = true)
    private static void plasticraft$open(InputConstants.Key key, CallbackInfoReturnable<Boolean> callback) {
        if (InventoryWindows.openTerminal()) {
            callback.setReturnValue(true);
        }
    }
}
