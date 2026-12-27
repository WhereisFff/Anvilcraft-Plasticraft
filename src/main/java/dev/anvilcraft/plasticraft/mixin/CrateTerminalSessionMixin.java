package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.anvilcraft.plasticraft.molding.product.storage.CrateTerminals;
import dev.dubhe.anvilcraft.api.TerminalSessions;
import dev.dubhe.anvilcraft.saved.storage.BaseStorage;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.UUID;

@Mixin(value = TerminalSessions.class, remap = false)
abstract class CrateTerminalSessionMixin {
    @ModifyReturnValue(method = "findTerminal", at = @At("RETURN"))
    private static ItemStack plasticraft$find(ItemStack original, ServerPlayer player, UUID target) {
        if (target == null || !original.isEmpty() || player.isSpectator() || !player.isAlive()) {
            return original;
        }
        ItemStack cursor = player.containerMenu.getCarried();
        ItemStack crate = target.equals(CrateTerminals.id(cursor)) ? cursor : CrateTerminals.find(player, target);
        return CrateTerminals.storage(crate) == null ? ItemStack.EMPTY : crate;
    }

    @ModifyReturnValue(method = "targetStorage", at = @At("RETURN"))
    private static @Nullable BaseStorage<?> plasticraft$storage(@Nullable BaseStorage<?> original, ServerPlayer player, ItemStack stack) {
        return original == null && CrateTerminals.id(stack) != null ? CrateTerminals.storage(stack) : original;
    }
}
