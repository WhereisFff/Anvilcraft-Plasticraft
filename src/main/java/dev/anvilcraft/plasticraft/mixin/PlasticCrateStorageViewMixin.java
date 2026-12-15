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
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;

@Mixin(value = StorageServerStub.class, remap = false)
abstract class PlasticCrateStorageViewMixin {
    @WrapOperation(
        method = {
            "moveInventoryStackToStorage", "moveSameToStorage", "deposit", "quickMoveUndo",
            "craftingPickupAll", "canSupplyRound", "transferFromInventory"
        },
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Inventory;getItem(I)Lnet/minecraft/world/item/ItemStack;")
    )
    private static ItemStack plasticraft$transferableStack(Inventory inventory, int index, Operation<ItemStack> original) {
        ItemStack stack = original.call(inventory, index);
        return stack.isEmpty() || InventoryCrateAccess.mayTransfer(inventory, index) ? stack : ItemStack.EMPTY;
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
        method = "moveStorageStackToInventory",
        at = @At(value = "INVOKE", target = "Ldev/dubhe/anvilcraft/rpc/StorageServerStub;"
            + "getInventorySpace(Lnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/item/ItemStack;)I")
    )
    private static int plasticraft$inventorySpace(Inventory inventory, ItemStack stack, Operation<Integer> original) {
        return InventoryCrateAccess.hasHostLimits(inventory)
            ? InventoryCrateAccess.receive(inventory, stack, true) : original.call(inventory, stack);
    }

    @WrapOperation(
        method = "moveStorageStackToInventory",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Inventory;add(Lnet/minecraft/world/item/ItemStack;)Z")
    )
    private static boolean plasticraft$receiveItems(Inventory inventory, ItemStack stack, Operation<Boolean> original) {
        if (!InventoryCrateAccess.hasHostLimits(inventory)) {
            return original.call(inventory, stack);
        }
        InventoryCrateAccess.receive(inventory, stack, false);
        return stack.isEmpty();
    }

    @WrapOperation(
        method = "undo",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;addItem(Lnet/minecraft/world/item/ItemStack;)Z")
    )
    private static boolean plasticraft$returnItems(ServerPlayer player, ItemStack stack, Operation<Boolean> original) {
        if (!InventoryCrateAccess.hasHostLimits(player.getInventory())) {
            return original.call(player, stack);
        }
        InventoryCrateAccess.receive(player.getInventory(), stack, false);
        return stack.isEmpty();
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
            target = "Lnet/minecraft/world/level/Level;getBlockEntity(Lnet/minecraft/core/BlockPos;)"
                + "Lnet/minecraft/world/level/block/entity/BlockEntity;", remap = true)
    )
    private static @Nullable BlockEntity plasticraft$crateSource(Level level, BlockPos pos, @Local ServerPlayer player) {
        long source = pos.asLong();
        if (MoldedPlasticCrateAccess.isSource(source)) {
            return MoldedPlasticCrateAccess.resolve(player, source);
        }
        return level.getBlockEntity(pos);
    }
}
