package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.anvilcraft.plasticraft.molding.product.storage.CrateMaterials;
import dev.anvilcraft.plasticraft.molding.product.storage.CrateTerminals;
import dev.anvilcraft.plasticraft.molding.product.storage.InventoryCrateAccess;
import dev.anvilcraft.plasticraft.molding.product.storage.MoldedPlasticCrateAccess;
import dev.anvilcraft.plasticraft.molding.product.storage.MoldedPlasticCrateStorage;
import dev.dubhe.anvilcraft.api.itemhandler.unlimited.UnlimitedItemStacksResourceHandler;
import dev.dubhe.anvilcraft.block.container.storage.CrateBlock;
import dev.dubhe.anvilcraft.block.entity.storage.CrateBlockEntity;
import dev.dubhe.anvilcraft.block.entity.storage.StorageBlockEntity;
import dev.dubhe.anvilcraft.init.item.ModItems;
import dev.dubhe.anvilcraft.item.TerminalItem;
import dev.dubhe.anvilcraft.rpc.StorageServerStub;
import dev.dubhe.anvilcraft.saved.storage.BaseStorage;
import dev.dubhe.anvilcraft.saved.storage.CraftingStorage;
import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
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
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Mixin(value = StorageServerStub.class, remap = false)
abstract class PlasticCrateStorageViewMixin {
    @WrapOperation(
        method = {
            "moveInventoryStackToStorage", "moveSameToStorage", "deposit", "quickMoveUndo",
            "craftingPickupAll", "canSupplyRound", "transferFromInventory", "transferMaterialExact",
            "hasEnoughMaterial", "extractAndPlaceRound", "countInMainInventory"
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

    @Shadow
    private static native List<BaseStorage<?>> terminalStorages(ServerPlayer player, UUID target);

    @Shadow
    private static native Optional<UUID> findOrGrantFrontmostShulkerContainer(ServerPlayer player);

    @WrapOperation(
        method = {"boundStorages", "holdsItem", "buildingMaterialSources", "buildingFluidSources", "ownsBoundTerminal"},
        at = @At(value = "INVOKE", target = "Ldev/dubhe/anvilcraft/item/TerminalItem;"
            + "getAll(Lnet/minecraft/world/entity/player/Player;)Ljava/util/List;")
    )
    private static List<ItemStack> plasticraft$terminals(Player player, Operation<List<ItemStack>> original) {
        return CrateTerminals.withInstalled(player, original.call(player));
    }

    @WrapOperation(
        method = "undo",
        at = @At(value = "INVOKE", target = "Ldev/dubhe/anvilcraft/rpc/StorageServerStub;"
            + "countInStorage(Ldev/dubhe/anvilcraft/rpc/StorageServerStub$StorageView;Lnet/minecraft/world/item/ItemStack;I)I")
    )
    private static int plasticraft$undo(@Coerce Object view, ItemStack stack, int amount, Operation<Integer> original) {
        ((CrateMaterials) view).plasticraft$materials(List.of(), false);
        return original.call(view, stack, amount);
    }

    @ModifyReturnValue(method = "boundStorages", at = @At("RETURN"))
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
            var terminal = MoldedPlasticCrateAccess.terminal(player, source);
            var target = StorageServerStub.terminalTargetId(player, terminal);
            if (terminal.is(ModItems.SHULKER_TERMINAL)) {
                findOrGrantFrontmostShulkerContainer(player);
            }
            var linked = target == null ? null : terminalStorages(player, target).stream().findFirst().orElse(null);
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

    @Inject(method = "transferMaterialExact", at = @At("HEAD"))
    private static void plasticraft$exactSource(
        @Coerce Object target, Inventory inventory, ItemStack wanted, ItemStack current, int count,
        CallbackInfoReturnable<Integer> callback, @Share("source") LocalRef<CrateMaterials.Target> source
    ) {
        source.set((CrateMaterials.Target) target);
    }

    @Inject(method = "extractAndPlaceRound", at = @At("HEAD"))
    private static void plasticraft$roundSource(
        @Coerce Object target, CraftingStorage current, boolean stonecutter, List<ItemStack> inputs, IntList counts,
        @Coerce Object destination, ItemStack result, ItemStack cursor, CallbackInfoReturnable<?> callback,
        @Share("source") LocalRef<CrateMaterials.Target> source
    ) {
        source.set((CrateMaterials.Target) target);
    }

    @Inject(method = "transferMaterial", at = @At("HEAD"))
    private static void plasticraft$refillSource(
        @Coerce Object target, Inventory inventory, ItemStack wanted, int count,
        CallbackInfoReturnable<Integer> callback, @Share("source") LocalRef<CrateMaterials.Target> source
    ) {
        source.set((CrateMaterials.Target) target);
    }

    // 只让背包承担当前箱无法供应的部分，实际取料及回滚由本体合成流程完成。
    @Unique
    private static int plasticraft$deficit(CrateMaterials.Target source, ItemStack wanted, int needed) {
        MoldedPlasticCrateStorage current = source.plasticraft$current();
        if (current == null) {
            return needed;
        }
        var items = current.getItems();
        int index = items.findSlot(wanted);
        return index < 0 ? needed : (int) Math.max(0, needed - items.getAmountAsLong(index));
    }

    // 第一次比较限制合成槽的堆叠上限，第二次才决定从背包扣除多少。
    @WrapOperation(method = "transferMaterialExact", at = @At(value = "INVOKE", target = "Ljava/lang/Math;min(II)I", ordinal = 1))
    private static int plasticraft$exactLimit(
        int available, int needed, Operation<Integer> original, @Local(argsOnly = true, ordinal = 0) ItemStack wanted,
        @Share("source") LocalRef<CrateMaterials.Target> source
    ) {
        return original.call(available, plasticraft$deficit(source.get(), wanted, needed));
    }

    @WrapOperation(method = "extractAndPlaceRound", at = @At(value = "INVOKE", target = "Ljava/lang/Math;min(II)I", ordinal = 0))
    private static int plasticraft$roundLimit(
        int available, int needed, Operation<Integer> original, @Local(ordinal = 2) ItemStack wanted,
        @Share("source") LocalRef<CrateMaterials.Target> source
    ) {
        return original.call(available, plasticraft$deficit(source.get(), wanted, needed));
    }

    @WrapOperation(
        method = "transferMaterial",
        at = @At(value = "INVOKE", target = "Ldev/dubhe/anvilcraft/rpc/StorageServerStub;transferFromInventory"
            + "(Lnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/item/ItemStack;I)I")
    )
    private static int plasticraft$refillLimit(
        Inventory inventory, ItemStack wanted, int count, Operation<Integer> original,
        @Share("source") LocalRef<CrateMaterials.Target> source
    ) {
        return original.call(inventory, wanted, plasticraft$deficit(source.get(), wanted, count));
    }

    @Shadow
    private static native ServerPlayer getServerPlayer(UUID playerId);

    @ModifyReturnValue(method = "ownsBoundTerminal", at = @At("RETURN"))
    private static boolean plasticraft$owns(boolean original, ServerPlayer player, UUID id) {
        return original || CrateTerminals.storage(CrateTerminals.find(player, id)) != null;
    }

    @Inject(method = "terminalStorages", at = @At("HEAD"), cancellable = true)
    private static void plasticraft$resolve(
        ServerPlayer player, UUID id, CallbackInfoReturnable<List<BaseStorage<?>>> callback
    ) {
        if (CrateTerminals.isStorage(id) || !CrateTerminals.find(player, id).isEmpty()) {
            var storage = CrateTerminals.storage(CrateTerminals.find(player, id));
            callback.setReturnValue(storage == null ? List.of() : List.of(storage));
        }
    }

    @Inject(method = "openRemote", at = @At("HEAD"), cancellable = true)
    private static void plasticraft$preview(UUID playerId, UUID id, CallbackInfoReturnable<Long> callback) {
        ServerPlayer player = getServerPlayer(playerId);
        if (CrateTerminals.isStorage(id) || !CrateTerminals.find(player, id).isEmpty()) {
            callback.setReturnValue(InventoryCrateAccess.preview(player, id));
            return;
        }
        // 本体独立会话会把合成网格写回手持终端。只携带槽内终端时，网格必须由板条箱保存。
        if (id.equals(StorageServerStub.terminalTargetId(player, player.containerMenu.getCarried()))
            || TerminalItem.getAll(player).stream().anyMatch(stack -> id.equals(StorageServerStub.terminalTargetId(player, stack)))) {
            return;
        }
        for (ItemStack stack : CrateTerminals.carriedItems(player)) {
            UUID crate = CrateTerminals.id(stack);
            if (crate != null && id.equals(StorageServerStub.terminalTargetId(player, CrateTerminals.terminal(stack)))) {
                callback.setReturnValue(InventoryCrateAccess.preview(player, crate));
                return;
            }
        }
    }

    @ModifyReturnValue(method = "buildingMaterialSources", at = @At("RETURN"))
    private static List<UnlimitedItemStacksResourceHandler> plasticraft$building(
        List<UnlimitedItemStacksResourceHandler> original, ServerPlayer player
    ) {
        List<UnlimitedItemStacksResourceHandler> result = new ArrayList<>();
        for (var storage : CrateTerminals.sources(player, List.of())) {
            result.add(storage.getAvailableItems());
        }
        result.addAll(original);
        return result;
    }
}
