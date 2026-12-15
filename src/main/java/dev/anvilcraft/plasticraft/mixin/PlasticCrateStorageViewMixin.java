package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.plasticraft.molding.product.storage.InventoryCrateAccess;
import dev.anvilcraft.plasticraft.molding.product.storage.MoldedPlasticCrateAccess;
import dev.dubhe.anvilcraft.block.container.storage.CrateBlock;
import dev.dubhe.anvilcraft.block.entity.storage.CrateBlockEntity;
import dev.dubhe.anvilcraft.block.entity.storage.StorageBlockEntity;
import dev.dubhe.anvilcraft.rpc.StorageServerStub;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.PlayerInventoryWrapper;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;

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
        method = {"applyInteraction", "craftingPutCraftingSlot", "craftingPutStonecutterInput", "take", "deposit", "undo",
            "quickMoveToStorage", "quickMoveFromStorage", "moveSameToStorage"},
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

    @WrapOperation(
        method = {
            "moveInventoryStackToStorage(Lnet/minecraft/server/level/ServerPlayer;"
                + "Ldev/dubhe/anvilcraft/rpc/StorageServerStub$StorageView;IZLjava/util/Map;)I",
            "moveSameToStorage", "deposit", "collectCraftingInputs"
        },
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Inventory;getItem(I)Lnet/minecraft/world/item/ItemStack;")
    )
    private static ItemStack plasticraft$transferableStack(Inventory inventory, int index, Operation<ItemStack> original) {
        ItemStack stack = original.call(inventory, index);
        return stack.isEmpty() || InventoryCrateAccess.mayTransfer(inventory, index) ? stack : ItemStack.EMPTY;
    }

    @WrapOperation(
        method = "extractCraftingMaterial",
        at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/transfer/item/PlayerInventoryWrapper;"
            + "extract(ILnet/neoforged/neoforge/transfer/item/ItemResource;ILnet/neoforged/neoforge/transfer/transaction/TransactionContext;)I")
    )
    private static int plasticraft$craftingSource(
        PlayerInventoryWrapper wrapper, int slot, ItemResource item, int amount, TransactionContext transaction, Operation<Integer> original
    ) {
        var inventory = ((CrateInventoryAccessor) (Object) wrapper).plasticraft$inventory();
        return InventoryCrateAccess.mayTransfer(inventory, slot) ? original.call(wrapper, slot, item, amount, transaction) : 0;
    }

    @WrapOperation(
        method = "take",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Inventory;getMaxStackSize(Lnet/minecraft/world/item/ItemStack;)I")
    )
    private static int plasticraft$refillLimit(
        Inventory inventory, ItemStack stack, Operation<Integer> original, @Local(ordinal = 0) int slot
    ) {
        return InventoryCrateAccess.hasHostLimits(inventory)
            ? InventoryCrateAccess.insertionLimit(inventory, slot, stack) : original.call(inventory, stack);
    }

    @WrapOperation(
        method = {"moveStorageStackToInventory", "undo"},
        at = @At(value = "INVOKE", target = "Ldev/dubhe/anvilcraft/rpc/StorageServerStub;"
            + "getInventorySpace(Lnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/item/ItemStack;)I")
    )
    private static int plasticraft$inventorySpace(Inventory inventory, ItemStack stack, Operation<Integer> original) {
        return InventoryCrateAccess.hasHostLimits(inventory)
            ? InventoryCrateAccess.receive(inventory, stack, Integer.MAX_VALUE, null) : original.call(inventory, stack);
    }

    @WrapOperation(
        method = {"moveStorageStackToInventory", "undo"},
        at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/transfer/item/PlayerInventoryWrapper;"
            + "insert(Lnet/neoforged/neoforge/transfer/item/ItemResource;ILnet/neoforged/neoforge/transfer/transaction/TransactionContext;)I")
    )
    private static int plasticraft$receiveItems(
        PlayerInventoryWrapper wrapper, ItemResource item, int amount, TransactionContext transaction, Operation<Integer> original
    ) {
        var inventory = ((CrateInventoryAccessor) (Object) wrapper).plasticraft$inventory();
        return InventoryCrateAccess.hasHostLimits(inventory)
            ? InventoryCrateAccess.receive(inventory, item.toStack(), amount, transaction) : original.call(wrapper, item, amount, transaction);
    }

    @Redirect(
        method = "getView(Lnet/minecraft/core/HolderLookup$Provider;Ljava/util/UUID;JZ)"
            + "Ldev/dubhe/anvilcraft/rpc/StorageServerStub$StorageView;",
        at = @At(value = "INVOKE",
            target = "Ldev/dubhe/anvilcraft/block/container/storage/CrateBlock;getNearbyCrates"
                + "(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Ljava/util/List;")
    )
    private static List<CrateBlockEntity> plasticraft$nearbyCrates(
        Level level, BlockPos pos, @Local StorageBlockEntity storage
    ) {
        // 同一次 getView 已校验并解析过主仓储，直接沿用它，避免重新构造临时方块实体或查询虚拟坐标。
        if (MoldedPlasticCrateAccess.isSource(pos.asLong()) && storage instanceof CrateBlockEntity crate) {
            return MoldedPlasticCrateAccess.nearby(level, crate);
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
    private static @Nullable BlockEntity plasticraft$crateSource(ServerLevel level, BlockPos pos, @Local ServerPlayer player) {
        long source = pos.asLong();
        if (MoldedPlasticCrateAccess.isSource(source)) {
            return MoldedPlasticCrateAccess.resolve(player, source);
        }
        return level.getBlockEntity(pos);
    }
}
