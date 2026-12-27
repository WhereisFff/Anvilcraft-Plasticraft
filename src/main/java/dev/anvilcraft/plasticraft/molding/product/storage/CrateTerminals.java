package dev.anvilcraft.plasticraft.molding.product.storage;

import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import dev.dubhe.anvilcraft.api.TerminalSessions;
import dev.dubhe.anvilcraft.item.TerminalItem;
import dev.dubhe.anvilcraft.saved.storage.BaseStorage;
import dev.dubhe.anvilcraft.saved.storage.Storages;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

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

    public static ItemStack find(Player player, UUID target) {
        for (ItemStack stack : TerminalItem.carriedItems(player)) {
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
        var links = new LinkedHashSet<UUID>();
        for (ItemStack stack : TerminalItem.carriedItems(player)) {
            UUID id = id(stack);
            if (id != null) {
                result.add(id);
                var installed = terminal(stack);
                if (installed.getItem() instanceof TerminalItem item) {
                    var target = item.targetId(player, installed);
                    if (target != null) {
                        links.add(target);
                    }
                }
            }
        }
        result.addAll(terminals);
        result.addAll(links);
        return List.copyOf(result);
    }

    public static ItemStack terminal(ItemStack stack) {
        return MoldedPlasticData.get(stack).map(data -> data.contents().terminal()).orElse(ItemStack.EMPTY);
    }

    public static @Nullable BaseStorage<?> linked(ServerPlayer player, ItemStack terminal) {
        return terminal.isEmpty() ? null : TerminalSessions.targetStorage(player, terminal, true);
    }

    public static List<BaseStorage<?>> sources(ServerPlayer player, List<BaseStorage<?>> terminals) {
        var result = new LinkedHashMap<UUID, BaseStorage<?>>();
        var links = new LinkedHashMap<UUID, BaseStorage<?>>();
        for (ItemStack stack : TerminalItem.carriedItems(player)) {
            if (id(stack) == null) {
                continue;
            }
            var storage = storage(stack);
            if (storage != null && result.putIfAbsent(storage.getId(), storage) == null) {
                var linked = linked(player, terminal(stack));
                if (linked != null) {
                    links.putIfAbsent(linked.getId(), linked);
                }
            }
        }
        for (var storage : terminals) {
            result.putIfAbsent(storage.getId(), storage);
        }
        links.forEach(result::putIfAbsent);
        return List.copyOf(result.values());
    }

    public static ItemStack findLinked(ServerPlayer player, UUID target) {
        for (ItemStack stack : TerminalItem.carriedItems(player)) {
            if (id(stack) != null) {
                var installed = terminal(stack);
                if (installed.getItem() instanceof TerminalItem item && target.equals(item.targetId(player, installed))) {
                    return installed;
                }
            }
        }
        return ItemStack.EMPTY;
    }
}
