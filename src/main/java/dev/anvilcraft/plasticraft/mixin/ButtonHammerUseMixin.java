package dev.anvilcraft.plasticraft.mixin;

import dev.anvilcraft.plasticraft.button.ButtonCaps;
import dev.dubhe.anvilcraft.block.entity.BigRedButtonBlockEntity;
import dev.dubhe.anvilcraft.client.event.ClientBlockEventListener;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ClientBlockEventListener.class, remap = false)
abstract class ButtonHammerUseMixin {
    @Inject(method = "anvilHammerUse", at = @At("HEAD"), cancellable = true)
    private static void plasticraft$allowMount(PlayerInteractEvent.RightClickBlock event, CallbackInfo ci) {
        if (!event.getEntity().isShiftKeyDown()
            && event.getLevel().getBlockEntity(event.getPos()) instanceof BigRedButtonBlockEntity button
            && ButtonCaps.isBare(button.components())) {
            ci.cancel();
        }
    }
}
