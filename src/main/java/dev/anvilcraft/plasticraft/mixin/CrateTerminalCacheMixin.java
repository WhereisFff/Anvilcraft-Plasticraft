package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.anvilcraft.plasticraft.molding.product.storage.CrateTerminals;
import dev.dubhe.anvilcraft.client.rpc.TerminalJeiStorageCache;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;
import java.util.UUID;

@Mixin(value = TerminalJeiStorageCache.class, remap = false)
abstract class CrateTerminalCacheMixin {
    @ModifyReturnValue(method = "boundStorages", at = @At("RETURN"))
    private static List<UUID> plasticraft$targets(List<UUID> original, Player player) {
        return CrateTerminals.targets(player, original);
    }
}
