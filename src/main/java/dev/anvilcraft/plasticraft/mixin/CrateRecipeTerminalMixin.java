package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.anvilcraft.plasticraft.molding.product.storage.CrateTerminals;
import dev.dubhe.anvilcraft.rpc.StorageServerStub;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.UUID;

/** 配方分页按目标单独读取。槽内终端只提供物品来源，不能用它的副本创建可写的合成会话。 */
@Mixin(value = {StorageServerStub.class, StorageServerStub.TerminalRecipeAccessValidator.class}, remap = false)
abstract class CrateRecipeTerminalMixin {
    @WrapOperation(
        method = "*",
        at = @At(value = "INVOKE", target = "Ldev/dubhe/anvilcraft/api/TerminalSessions;"
            + "findTerminal(Lnet/minecraft/server/level/ServerPlayer;Ljava/util/UUID;)Lnet/minecraft/world/item/ItemStack;")
    )
    private static ItemStack plasticraft$findLinked(ServerPlayer player, UUID target, Operation<ItemStack> original) {
        var terminal = original.call(player, target);
        return terminal.isEmpty() && target != null && player.isAlive() && !player.isSpectator()
            ? CrateTerminals.findLinked(player, target) : terminal;
    }
}
