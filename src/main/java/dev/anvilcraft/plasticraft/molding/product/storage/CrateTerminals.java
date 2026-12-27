package dev.anvilcraft.plasticraft.molding.product.storage;

import dev.anvilcraft.lib.v2.util.InventoryUtil;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import dev.dubhe.anvilcraft.inventory.PocketInventory;
import dev.dubhe.anvilcraft.saved.storage.BaseStorage;
import dev.dubhe.anvilcraft.saved.storage.Storages;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;

/** 只从玩家实际携带的物品解析终端。外部菜单的板条箱由浮窗单独授权。 */
public final class CrateTerminals {
    private CrateTerminals() {
    }

    public static @Nullable UUID id(ItemStack stack) {
        UUID id = crateId(stack);
        return id != null && MoldedPlasticData.get(stack).orElseThrow().contents().hasTerminal() ? id : null;
    }

    public static @Nullable UUID crateId(ItemStack stack) {
        if (stack.getCount() != 1 || !InventoryCrateAccess.isCrate(stack)) {
            return null;
        }
        return MoldedPlasticData.get(stack).orElseThrow().storageId().orElse(null);
    }

    public static boolean isStorage(UUID id) {
        return Storages.get().get(id, MoldedPlasticCrateStorage.class).isPresent();
    }

    public static ItemStack find(Player player, UUID target) {
        if (target == null || player.isSpectator() || !player.isAlive()) {
            return ItemStack.EMPTY;
        }
        ItemStack cursor = player.containerMenu.getCarried();
        if (target.equals(id(cursor))) {
            return cursor;
        }
        for (ItemStack stack : carriedItems(player)) {
            if (target.equals(id(stack))) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    public static @Nullable MoldedPlasticCrateStorage storage(ItemStack stack) {
        UUID id = crateId(stack);
        if (id == null) {
            return null;
        }
        var storage = Storages.get().get(id, MoldedPlasticCrateStorage.class).orElse(null);
        if (storage != null) {
            storage.getItems().setDispose(false);
        }
        return storage;
    }

    public static List<UUID> targets(Player player, List<UUID> terminals) {
        var result = new LinkedHashSet<UUID>();
        for (ItemStack stack : carriedItems(player)) {
            UUID id = id(stack);
            if (id != null) {
                result.add(id);
            }
        }
        result.addAll(terminals);
        return List.copyOf(result);
    }

    public static List<BaseStorage<?>> sources(Player player, List<BaseStorage<?>> terminals) {
        var result = new LinkedHashMap<UUID, BaseStorage<?>>();
        for (ItemStack stack : carriedItems(player)) {
            if (id(stack) == null) {
                continue;
            }
            var storage = storage(stack);
            if (storage != null) {
                result.putIfAbsent(storage.getId(), storage);
            }
        }
        for (var storage : terminals) {
            result.putIfAbsent(storage.getId(), storage);
        }
        return List.copyOf(result.values());
    }

    public static ItemStack terminal(ItemStack stack) {
        return MoldedPlasticData.get(stack).map(data -> data.contents().terminal()).orElse(ItemStack.EMPTY);
    }

    /** 只在本体收集材料时加入终端副本，合成网格仍保存在板条箱的仓储中。 */
    public static List<ItemStack> withInstalled(Player player, List<ItemStack> terminals) {
        var result = new ArrayList<>(terminals);
        for (ItemStack stack : carriedItems(player)) {
            if (id(stack) != null) {
                result.add(terminal(stack));
            }
        }
        return result;
    }

    public static List<ItemStack> carriedItems(Player player) {
        var stacks = PocketInventory.carriedItems(player);
        stacks.addAll(InventoryUtil.getCompatItems(player));
        return stacks;
    }
}
