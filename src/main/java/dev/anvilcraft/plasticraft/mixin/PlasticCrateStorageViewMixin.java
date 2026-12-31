package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.plasticraft.molding.product.storage.CrateMaterials;
import dev.anvilcraft.plasticraft.molding.product.storage.CrateTerminals;
import dev.anvilcraft.plasticraft.molding.product.storage.InventoryCrateAccess;
import dev.anvilcraft.plasticraft.molding.product.storage.MoldedPlasticCrateAccess;
import dev.dubhe.anvilcraft.api.TerminalSessions;
import dev.dubhe.anvilcraft.block.container.storage.CrateBlock;
import dev.dubhe.anvilcraft.block.entity.storage.CrateBlockEntity;
import dev.dubhe.anvilcraft.block.entity.storage.StorageBlockEntity;
import dev.dubhe.anvilcraft.rpc.StorageServerStub;
import dev.dubhe.anvilcraft.saved.storage.BaseStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.PlayerInventoryWrapper;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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

    @Shadow
    private long version;
    @Shadow
    private long orderVersion;
    @Shadow
    @Final
    private Map<?, ?> orders;
    @Unique
    private @Nullable BaseStorage<?> plasticraft$linked;
    @Unique
    private Set<UUID> plasticraft$dependencies = Set.of();

    @Shadow
    private static native StorageServerStub get(UUID playerId, UUID storageId);

    @Shadow
    private static native List<BaseStorage<?>> boundStorages(ServerPlayer player);

    // 撤销只能取回原存入目标里的物品，不能从后来连接的仓储补足差额。
    @WrapOperation(
        method = "undo",
        at = @At(value = "INVOKE", target = "Ldev/dubhe/anvilcraft/rpc/StorageServerStub$StorageView;"
            + "extractByResource(Lnet/neoforged/neoforge/transfer/item/ItemResource;I"
            + "Lnet/neoforged/neoforge/transfer/transaction/Transaction;)I")
    )
    private static int plasticraft$undo(
        @Coerce Object view, ItemResource resource, int amount, Transaction transaction, Operation<Integer> original
    ) {
        ((CrateMaterials) view).plasticraft$materials(List.of(), false);
        return original.call(view, resource, amount, transaction);
    }

    @ModifyReturnValue(method = {"boundStorages", "buildingStorages"}, at = @At("RETURN"))
    private static List<BaseStorage<?>> plasticraft$carried(List<BaseStorage<?>> original, ServerPlayer player) {
        return CrateTerminals.sources(player, original);
    }

    @Inject(
        method = "getView(Lnet/minecraft/core/HolderLookup$Provider;Ljava/util/UUID;JZ)"
            + "Ldev/dubhe/anvilcraft/rpc/StorageServerStub$StorageView;",
        at = @At("RETURN")
    )
    private static void plasticraft$materials(
        HolderLookup.Provider registries, UUID id, long source, boolean crafting, CallbackInfoReturnable<?> callback,
        @Local ServerPlayer player
    ) {
        CrateMaterials view = (CrateMaterials) callback.getReturnValue();
        UUID primary = view.plasticraft$primaryId();
        var stub = (PlasticCrateStorageViewMixin) (Object) get(id, primary);
        if (view.plasticraft$current() != null) {
            ItemStack terminal = MoldedPlasticCrateAccess.isSource(source)
                ? MoldedPlasticCrateAccess.terminal(player, source) : CrateTerminals.terminal(TerminalSessions.terminal(player, source));
            var linked = CrateTerminals.linked(player, terminal);
            if (stub.plasticraft$linked != linked) {
                stub.plasticraft$linked = linked;
                stub.orderVersion = ++stub.version;
                stub.orders.clear();
            }
        }
        // 链接仓储只参与展示和取料，容量、存入目标与合成网格继续由本箱决定。
        if (crafting) {
            var sources = new ArrayList<>(boundStorages(player));
            if (stub.plasticraft$linked != null) {
                sources.add(stub.plasticraft$linked);
            }
            view.plasticraft$materials(sources, true);
            Set<UUID> dependencies = new HashSet<>();
            for (var storage : sources) {
                if (!primary.equals(storage.getId())) {
                    dependencies.add(storage.getId());
                }
            }
            if (!stub.plasticraft$dependencies.equals(dependencies)) {
                stub.plasticraft$dependencies = dependencies;
                stub.version++;
            }
        } else {
            view.plasticraft$materials(stub.plasticraft$linked == null ? List.of() : List.of(stub.plasticraft$linked), false);
        }
    }

    @Inject(method = "extractCraftingMaterial", at = @At("HEAD"), cancellable = true)
    private static void plasticraft$useCurrentFirst(
        @Coerce Object target, ItemResource resource, Transaction transaction, CallbackInfoReturnable<Boolean> callback
    ) {
        var current = ((CrateMaterials.Target) target).plasticraft$current();
        if (current != null && current.getItems().extract(resource, 1, transaction) == 1) {
            callback.setReturnValue(true);
        }
    }

    // 浮窗预览也会生成终端会话。塑料箱的合成网格始终存在箱内，不写入物品的终端组件。
    @WrapOperation(
        method = "resolveCraftingTarget",
        at = @At(value = "INVOKE", target = "Ldev/dubhe/anvilcraft/api/TerminalSessions;"
            + "terminal(Lnet/minecraft/server/level/ServerPlayer;J)Lnet/minecraft/world/item/ItemStack;")
    )
    private static @Nullable ItemStack plasticraft$craftingGrid(ServerPlayer player, long token, Operation<ItemStack> original) {
        ItemStack stack = original.call(player, token);
        return InventoryCrateAccess.isCrate(stack) ? null : stack;
    }

    // 其他仓库变动只使合成预览失效，不能让本箱的物品列表重新排序。
    @WrapOperation(
        method = "onContentsChanged",
        at = @At(value = "FIELD", target = "Ldev/dubhe/anvilcraft/rpc/StorageServerStub;viewedStorages:Ljava/util/List;")
    )
    private static List<BaseStorage<?>> plasticraft$invalidateMaterials(
        StorageServerStub owner, Operation<List<BaseStorage<?>>> original, @Local(argsOnly = true) UUID changed
    ) {
        var stub = (PlasticCrateStorageViewMixin) (Object) owner;
        if (stub.plasticraft$linked != null && stub.plasticraft$linked.getId().equals(changed)) {
            return List.of(stub.plasticraft$linked);
        }
        if (stub.plasticraft$dependencies.contains(changed)) {
            stub.version++;
        }
        return original.call(owner);
    }
}
