package dev.anvilcraft.plasticraft.mixin;

import dev.anvilcraft.plasticraft.button.ButtonCaps;
import dev.anvilcraft.plasticraft.button.MountedButtonBlock;
import dev.anvilcraft.plasticraft.client.event.ButtonWheels;
import dev.dubhe.anvilcraft.block.entity.BigRedButtonBlockEntity;
import dev.dubhe.anvilcraft.client.event.BigRedButtonInputListener;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.client.event.InputEvent;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = BigRedButtonInputListener.class, remap = false)
abstract class ButtonInputMixin {
    @Inject(method = "targetedButton", at = @At("RETURN"), cancellable = true)
    private static void plasticraft$targetCap(Minecraft client, CallbackInfoReturnable<@Nullable BlockHitResult> cir) {
        var hit = cir.getReturnValue();
        if (hit == null || client.level == null || client.player == null
            || !(client.level.getBlockEntity(hit.getBlockPos()) instanceof BigRedButtonBlockEntity button)) {
            return;
        }
        if (ButtonCaps.isBare(button.components())) {
            cir.setReturnValue(null);
        }
    }

    @Inject(method = "onUse", at = @At("HEAD"), cancellable = true)
    private static void plasticraft$adjustMounted(InputEvent.InteractionKeyMappingTriggered event,
                                                  CallbackInfo ci) {
        var client = Minecraft.getInstance();
        if (!event.isUseItem() || client.level == null || client.player == null || client.gui.screen() != null
            || !client.isWindowActive() || !client.player.isAlive() || client.player.isSpectator() || client.player.isShiftKeyDown()
            || !(client.hitResult instanceof BlockHitResult hit)
            || !(client.level.getBlockEntity(hit.getBlockPos()) instanceof BigRedButtonBlockEntity button)) {
            return;
        }
        var mounted = MountedButtonBlock.get(button.components());
        if (mounted != null && mounted.canAdjustWithHammer(client.player)
            && ButtonCaps.isBaseHit(button.getBlockState(), client.level, hit)) {
            ButtonWheels.adjust(button, hit, mounted);
            event.setSwingHand(false);
            event.setCanceled(true);
            ci.cancel();
        }
    }
}
