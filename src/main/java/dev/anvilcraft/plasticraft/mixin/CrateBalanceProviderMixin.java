package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.anvilcraft.plasticraft.molding.product.storage.CrateTerminals;
import dev.anvilcraft.plasticraft.molding.product.storage.InventoryCrateAccess;
import dev.dubhe.anvilcraft.event.PlayerBalanceHandler;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = PlayerBalanceHandler.class, remap = false)
abstract class CrateBalanceProviderMixin {
    @ModifyReturnValue(method = "findTerminal", at = @At("RETURN"))
    private static ItemStack plasticraft$pocket(ItemStack original, Player player) {
        if (!original.isEmpty()) {
            return original;
        }
        for (ItemStack stack : CrateTerminals.carriedItems(player)) {
            if (InventoryCrateAccess.isCrate(stack)) {
                return stack;
            }
        }
        return original;
    }
}
