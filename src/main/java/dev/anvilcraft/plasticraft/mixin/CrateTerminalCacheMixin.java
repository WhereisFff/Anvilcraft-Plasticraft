package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.anvilcraft.plasticraft.molding.product.storage.CrateTerminals;
import dev.dubhe.anvilcraft.client.rpc.TerminalJeiStorageCache;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;
import java.util.UUID;

@Mixin(value = TerminalJeiStorageCache.class, remap = false)
abstract class CrateTerminalCacheMixin {
    @WrapOperation(
        method = "boundStorages",
        at = @At(value = "INVOKE", target = "Ldev/dubhe/anvilcraft/item/TerminalItem;"
            + "getAll(Lnet/minecraft/world/entity/player/Player;)Ljava/util/List;")
    )
    private static List<ItemStack> plasticraft$terminals(Player player, Operation<List<ItemStack>> original) {
        return CrateTerminals.withInstalled(player, original.call(player));
    }

    @ModifyReturnValue(method = "boundStorages", at = @At("RETURN"))
    private static List<UUID> plasticraft$targets(List<UUID> original, Player player) {
        return CrateTerminals.targets(player, original);
    }
}
