package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.anvilcraft.plasticraft.molding.product.storage.InventoryCrateAccess;
import dev.anvilcraft.plasticraft.molding.product.storage.MoldedPlasticCrateAccess;
import dev.dubhe.anvilcraft.block.container.storage.CrateBlock;
import dev.dubhe.anvilcraft.block.entity.storage.CrateBlockEntity;
import dev.dubhe.anvilcraft.rpc.StorageServerStub;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;
import java.util.UUID;

@Mixin(value = StorageServerStub.class, remap = false)
abstract class PlasticCrateStorageViewMixin {
    @WrapOperation(
        method = {"takeStorageItem", "applyInteraction", "throwStorageStack", "craftingPutCraftingSlot", "craftingPutStonecutterInput"},
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/InventoryMenu;getCarried()Lnet/minecraft/world/item/ItemStack;")
    )
    private static ItemStack plasticraft$getCursor(InventoryMenu menu, Operation<ItemStack> original) {
        var current = InventoryCrateAccess.cursorMenu(menu);
        return current == menu ? original.call(menu) : current.getCarried();
    }

    @WrapOperation(
        method = {"applyInteraction", "craftingPutCraftingSlot", "craftingPutStonecutterInput"},
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/InventoryMenu;"
            + "setCarried(Lnet/minecraft/world/item/ItemStack;)V")
    )
    private static void plasticraft$setCursor(InventoryMenu menu, ItemStack stack, Operation<Void> original) {
        var current = InventoryCrateAccess.cursorMenu(menu);
        if (current == menu) {
            original.call(menu, stack);
        } else {
            current.setCarried(stack);
        }
    }

    @WrapOperation(
        method = {"applyInteraction", "craftingPutCraftingSlot", "craftingPutStonecutterInput", "take", "deposit", "undo"},
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/InventoryMenu;broadcastChanges()V")
    )
    private static void plasticraft$syncCursor(InventoryMenu menu, Operation<Void> original) {
        var current = InventoryCrateAccess.cursorMenu(menu);
        if (current == menu) {
            original.call(menu);
        } else {
            current.broadcastChanges();
        }
    }

    @Redirect(
        method = "getView(Lnet/minecraft/core/HolderLookup$Provider;Ljava/util/UUID;JZ)"
            + "Ldev/dubhe/anvilcraft/rpc/StorageServerStub$StorageView;",
        at = @At(value = "INVOKE",
            target = "Ldev/dubhe/anvilcraft/block/container/storage/CrateBlock;getNearbyCrates"
                + "(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Ljava/util/List;")
    )
    private static List<CrateBlockEntity> plasticraft$nearbyCrates(
        Level level, BlockPos pos, HolderLookup.Provider registries, UUID playerId, long source, boolean crafting
    ) {
        if (MoldedPlasticCrateAccess.isSource(source) && level instanceof ServerLevel serverLevel) {
            ServerPlayer player = serverLevel.getServer().getPlayerList().getPlayer(playerId);
            return player == null ? List.of() : MoldedPlasticCrateAccess.nearby(player, source);
        }
        return CrateBlock.getNearbyCrates(level, pos);
    }

    @Redirect(
        method = "getView(Lnet/minecraft/core/HolderLookup$Provider;Ljava/util/UUID;JZ)"
            + "Ldev/dubhe/anvilcraft/rpc/StorageServerStub$StorageView;",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;getBlockEntity(Lnet/minecraft/core/BlockPos;)"
                + "Lnet/minecraft/world/level/block/entity/BlockEntity;", remap = true)
    )
    private static @Nullable BlockEntity plasticraft$crateSource(
        ServerLevel level, BlockPos pos, HolderLookup.Provider registries, UUID playerId, long source, boolean crafting
    ) {
        if (MoldedPlasticCrateAccess.isSource(source)) {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(playerId);
            return player == null ? null : MoldedPlasticCrateAccess.resolve(player, source);
        }
        return level.getBlockEntity(pos);
    }
}
