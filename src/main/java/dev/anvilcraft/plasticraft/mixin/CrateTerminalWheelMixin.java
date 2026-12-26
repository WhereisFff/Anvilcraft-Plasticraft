package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.anvilcraft.plasticraft.molding.product.storage.InventoryCrateAccess;
import dev.dubhe.anvilcraft.client.event.WheelLifecycleEventListener;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = {WheelLifecycleEventListener.class}, remap = false)
abstract class CrateTerminalWheelMixin {
    @ModifyReturnValue(method = {"isTerminal", "isBoundTerminal"}, at = @At("RETURN"))
    private static boolean plasticraft$terminal(boolean original, ItemStack stack) {
        return original || InventoryCrateAccess.isCrate(stack);
    }
}
