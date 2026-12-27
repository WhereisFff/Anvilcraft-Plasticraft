package dev.anvilcraft.plasticraft.molding.product.storage;

import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.init.PlasticraftDataComponents;
import dev.anvilcraft.plasticraft.item.UniversalPlasticBlockItem;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticItemHandler;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;
import dev.dubhe.anvilcraft.block.entity.storage.CrateBlockEntity;
import dev.dubhe.anvilcraft.init.block.ModBlockEntities;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import dev.dubhe.anvilcraft.item.TerminalItem;
import dev.dubhe.anvilcraft.rpc.StorageServerStub;
import dev.dubhe.anvilcraft.saved.storage.IStorageType;
import dev.dubhe.anvilcraft.saved.storage.Storages;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.jspecify.annotations.Nullable;

import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 背包板条箱只授权当前菜单里的指定物品，仓储请求不能借用附近的实体或方块。 */
@EventBusSubscriber(modid = AnvilcraftPlasticraft.MOD_ID)
public final class InventoryCrateAccess {
    private static final Map<InventoryMenu, Session> SESSIONS = new IdentityHashMap<>();

    private static final Map<InventoryMenu, LinkedHashMap<Long, UUID>> PREVIEWS = new IdentityHashMap<>();

    public static long preview(ServerPlayer player, UUID id) {
        if (CrateTerminals.storage(CrateTerminals.find(player, id)) == null) {
            return -1;
        }
        var previews = PREVIEWS.computeIfAbsent(player.inventoryMenu, ignored -> new LinkedHashMap<>());
        for (var entry : previews.entrySet()) {
            if (entry.getValue().equals(id)) {
                return entry.getKey();
            }
        }
        if (previews.size() >= 128) {
            previews.pollFirstEntry();
        }
        long source = MoldedPlasticCrateAccess.newSource();
        previews.put(source, id);
        return source;
    }

    private InventoryCrateAccess() {
    }

    public static boolean isCrate(ItemStack stack) {
        return stack.getItem() instanceof UniversalPlasticBlockItem
            && MoldedPlasticData.get(stack).filter(data -> MoldingProductTypes.isCrate(data.finalType())).isPresent();
    }

    private static @Nullable MoldedPlasticCrateStorage prepare(ServerPlayer player, Slot entry) {
        Inventory inventory = player.getInventory();
        if (!isCrate(entry.getItem())) {
            return null;
        }
        ItemStack stack = entry.getItem();
        var data = MoldedPlasticData.get(stack).orElseThrow();
        if (data.storageId().isPresent()) {
            return CrateTerminals.storage(stack);
        }
        // 空箱可堆叠，分配独立仓储前把余下的空箱放回背包，避免多个物品共用一个仓储。
        Slot free = null;
        ItemStack remainder = stack.copyWithCount(stack.getCount() - 1);
        if (!remainder.isEmpty()) {
            for (int index = 0; index < Inventory.INVENTORY_SIZE; index++) {
                if (!inventory.getItem(index).isEmpty()) {
                    continue;
                }
                if (insertionLimit(inventory, index, remainder) >= remainder.getCount()) {
                    free = player.containerMenu.getSlot(player.containerMenu.findSlot(inventory, index).orElseThrow());
                    break;
                }
            }
            if (free == null) {
                player.sendSystemMessage(Component.translatable("message.anvilcraftplasticraft.crate_needs_slot"));
                return null;
            }
        }
        ItemStack single = stack.copyWithCount(1);
        var items = new MoldedPlasticItemHandler(() -> MoldedPlasticData.get(single), value -> MoldedPlasticData.set(single, value));
        var storage = items.crateStorage(true).orElseThrow();
        // 物品处理器可能只返回副本，必须通过实际槽位写回独立仓储。
        if (!entry.mayPlace(single) || entry.getMaxStackSize(single) < 1) {
            Storages.get().remove(storage.getId());
            return null;
        }
        ItemStack original = stack.copy();
        entry.set(single);
        if (!ItemStack.matches(entry.getItem(), single)) {
            entry.set(original);
            Storages.get().remove(storage.getId());
            return null;
        }
        if (free != null) {
            free.set(remainder);
        }
        inventory.setChanged();
        return storage;
    }

    public static ItemStack insert(ServerPlayer player, Slot entry, ItemStack carried) {
        if (carried.getItem() instanceof TerminalItem || carried.has(PlasticraftDataComponents.MOLDED_PLASTIC.get())) {
            return carried;
        }
        var storage = prepare(player, entry);
        if (storage == null) {
            return carried;
        }
        ItemStack remaining = storage.getItems().insertItem(carried.copy(), false);
        refresh(entry);
        return remaining;
    }

    static ItemStack terminal(ServerPlayer player, long source) {
        Session session = SESSIONS.get(player.inventoryMenu);
        if (session != null && session.source == source) {
            return CrateTerminals.terminal(session.slot.getItem());
        }
        var previews = PREVIEWS.get(player.inventoryMenu);
        UUID id = previews == null ? null : previews.get(source);
        return id == null ? ItemStack.EMPTY : CrateTerminals.terminal(CrateTerminals.find(player, id));
    }

    /** 鼠标物品与终端槽必须都符合点击时的快照，避免连续点击或另一名玩家换装后取错物品。 */
    public static void swapTerminal(ServerPlayer player, long source, ItemStack expected, ItemStack installed) {
        Session session = SESSIONS.get(player.inventoryMenu);
        if (session == null || session.source != source || resolve(player, source) == null) {
            return;
        }
        var cursor = session.menu.getCarried();
        var original = session.slot.getItem().copy();
        var data = MoldedPlasticData.get(original).orElseThrow();
        var terminal = data.contents().terminal();
        if (!ItemStack.matches(cursor, expected) || !ItemStack.matches(terminal, installed)
            || !cursor.isEmpty() && (cursor.getCount() != 1 || !(cursor.getItem() instanceof TerminalItem))) {
            return;
        }
        var updated = original.copy();
        MoldedPlasticData.set(updated, data.withContents(data.contents().withTerminal(cursor)));
        if (!session.slot.mayPlace(updated) || session.slot.getMaxStackSize(updated) < 1) {
            return;
        }
        session.slot.set(updated);
        if (!ItemStack.matches(session.slot.getItem(), updated)) {
            session.slot.set(original);
            return;
        }
        session.menu.setCarried(terminal);
        session.menu.broadcastChanges();
    }

    private static void refresh(Slot slot) {
        ItemStack stack = slot.getItem().copy();
        new MoldedPlasticItemHandler(() -> MoldedPlasticData.get(stack), value -> MoldedPlasticData.set(stack, value)).refreshCrate();
        if (!ItemStack.matches(slot.getItem(), stack)) {
            slot.set(stack);
        }
    }

    public static long open(ServerPlayer player, Slot entry) {
        var storage = prepare(player, entry);
        if (storage == null) {
            return 0;
        }
        player.containerMenu.broadcastChanges();
        long source = MoldedPlasticCrateAccess.newSource();
        SESSIONS.put(player.inventoryMenu, new Session(source, player.level().dimension(), player.containerMenu, entry,
            new Source(player, storage)));
        return source;
    }

    public static void revoke(ServerPlayer player) {
        Session session = SESSIONS.remove(player.inventoryMenu);
        if (session != null && session.slot.container != player.getInventory() && session.valid(player)) {
            refresh(session.slot);
        }
    }

    /** 本体批量转移直接读取背包。浮窗还需服从原容器对已锁定或隐藏槽位的限制。 */
    public static boolean mayTransfer(Inventory inventory, int index) {
        if (SESSIONS.isEmpty()) {
            return true;
        }
        var player = inventory.player;
        Session session = SESSIONS.get(player.inventoryMenu);
        if (session == null || session.menu != player.containerMenu) {
            return true;
        }
        if (index < 0 || index >= Inventory.INVENTORY_SIZE
            || session.slot.container == inventory && index == session.slot.getContainerSlot()) {
            return false;
        }
        int id = session.menu.findSlot(inventory, index).orElse(-1);
        if (id < 0) {
            return false;
        }
        Slot slot = session.menu.getSlot(id);
        return slot.isActive() && slot.mayPickup(player);
    }

    /** 普通背包沿用本体插入顺序，额外的容器可能隐藏玩家槽或限制其容量。 */
    public static boolean hasHostLimits(Inventory inventory) {
        var player = inventory.player;
        if (player.containerMenu == player.inventoryMenu) {
            return false;
        }
        Session session = SESSIONS.get(player.inventoryMenu);
        return session != null && session.menu == player.containerMenu;
    }

    public static int insertionLimit(Inventory inventory, int index, ItemStack stack) {
        int id = inventory.player.containerMenu.findSlot(inventory, index).orElse(-1);
        if (id < 0) {
            return 0;
        }
        Slot target = inventory.player.containerMenu.getSlot(id);
        return target.isActive() && target.mayPlace(stack) ? target.getMaxStackSize(stack) : 0;
    }

    /** 容量估算与快捷取出共用同一组可用槽。实际转移优先合并堆叠，剩余物品留在传入的物品栈中。 */
    public static int receive(Inventory inventory, ItemStack stack, boolean simulate) {
        int initial = stack.getCount();
        int space = 0;
        for (int pass = 0; pass < (simulate ? 1 : 2); pass++) {
            for (var target : inventory.player.containerMenu.slots) {
                int index = target.getContainerSlot();
                if (target.container != inventory || index < 0 || index >= Inventory.INVENTORY_SIZE || !target.isActive()) {
                    continue;
                }
                ItemStack existing = target.getItem();
                if (!simulate && existing.isEmpty() != (pass == 1)) {
                    continue;
                }
                if ((!existing.isEmpty() && !ItemStack.isSameItemSameComponents(existing, stack)) || !target.mayPlace(stack)) {
                    continue;
                }
                int limit = target.getMaxStackSize(stack) - existing.getCount();
                if (limit > 0) {
                    if (simulate) {
                        space += limit;
                    } else {
                        target.safeInsert(stack, limit);
                        if (stack.isEmpty()) {
                            return initial;
                        }
                    }
                }
            }
        }
        return simulate ? space : initial - stack.getCount();
    }

    public static void close(ServerPlayer player, long source) {
        Session session = SESSIONS.get(player.inventoryMenu);
        if (session != null && session.source() == source) {
            revoke(player);
        }
    }

    public static void creativeCursor(ServerPlayer player, long source, ItemStack stack) {
        if (player.hasInfiniteMaterials() && player.containerMenu == player.inventoryMenu
            && stack.isItemEnabled(player.level().enabledFeatures()) && (stack.isEmpty() || stack.getCount() <= stack.getMaxStackSize())
            && resolve(player, source) != null) {
            player.inventoryMenu.setCarried(stack.copy());
        }
    }

    static @Nullable CrateBlockEntity resolve(ServerPlayer player, long source) {
        Session session = SESSIONS.get(player.inventoryMenu);
        if (session == null || session.source() != source) {
            var previews = PREVIEWS.get(player.inventoryMenu);
            UUID id = previews == null ? null : previews.get(source);
            var storage = id == null ? null : CrateTerminals.storage(CrateTerminals.find(player, id));
            return storage == null ? null : new Source(player, storage);
        }
        var view = session.view;
        if (!(view.storages.getStorages().get(view.getId()) instanceof MoldedPlasticCrateStorage storage) || !session.valid(player)) {
            SESSIONS.remove(player.inventoryMenu);
            return null;
        }
        if (session.slot.container != player.getInventory()) {
            refresh(session.slot);
        }
        // 校验、解析主仓储和搜索都会访问同一来源。只复用方块实体外壳，菜单与箱体身份仍逐次校验。
        if (view.storage != storage || !view.getBlockPos().equals(player.blockPosition())) {
            view = new Source(player, storage);
            SESSIONS.put(player.inventoryMenu, new Session(source, session.dimension, session.menu, session.slot, view));
        }
        return view;
    }

    /** 合成填充直接从玩家背包取材，不能把打开界面的箱体自身当作原料。 */
    public static boolean usesOpenCrate(ServerPlayer player, long source, Object[] args) {
        Session session = SESSIONS.get(player.inventoryMenu);
        if (session != null && session.source() == source) {
            return usesCrate(session.view.getId(), args);
        }
        var previews = PREVIEWS.get(player.inventoryMenu);
        UUID id = previews == null ? null : previews.get(source);
        return id != null && usesCrate(id, args);
    }

    public static boolean usesCrate(UUID id, Object[] args) {
        for (Object arg : args) {
            if (arg instanceof ItemStack stack && id.equals(CrateTerminals.crateId(stack))) {
                return true;
            }
            if (arg instanceof StorageServerStub.RecipeCraftRequest recipe
                && recipe.inputs().stream().anyMatch(stack -> id.equals(CrateTerminals.crateId(stack)))) {
                return true;
            }
            if (arg instanceof List<?> inputs && !inputs.isEmpty() && inputs.getFirst() instanceof ItemStack
                && inputs.stream().anyMatch(input -> input instanceof ItemStack stack && id.equals(CrateTerminals.crateId(stack)))) {
                return true;
            }
        }
        return false;
    }

    @SubscribeEvent
    public static void clonePlayer(PlayerEvent.Clone event) {
        PREVIEWS.remove(event.getOriginal().inventoryMenu);
        SESSIONS.remove(event.getOriginal().inventoryMenu);
    }

    @SubscribeEvent
    public static void menuClosed(PlayerContainerEvent.Close event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            revoke(player);
        }
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        PREVIEWS.remove(event.getEntity().inventoryMenu);
        SESSIONS.remove(event.getEntity().inventoryMenu);
    }

    @SubscribeEvent
    public static void stop(ServerStoppedEvent event) {
        PREVIEWS.clear();
        SESSIONS.clear();
    }

    private record Session(long source, ResourceKey<Level> dimension, AbstractContainerMenu menu, Slot slot, Source view) {
        private boolean valid(ServerPlayer player) {
            ItemStack stack = this.slot.getItem();
            return !player.isSpectator() && player.isAlive() && this.menu == player.containerMenu && this.menu.stillValid(player)
                && this.dimension.equals(player.level().dimension()) && this.slot.index >= 0 && this.slot.index < this.menu.slots.size()
                && this.menu.getSlot(this.slot.index) == this.slot && this.slot.isActive() && this.slot.mayPickup(player)
                && this.slot.mayPlace(stack) && stack.getCount() == 1 && this.matches(stack);
        }

        private boolean matches(ItemStack stack) {
            if (!(stack.getItem() instanceof UniversalPlasticBlockItem)) {
                return false;
            }
            var data = MoldedPlasticData.get(stack).orElse(null);
            return data != null && MoldingProductTypes.isCrate(data.finalType())
                && this.view.getId().equals(data.storageId().orElse(null));
        }
    }

    private static final class Source extends CrateBlockEntity {
        private final Storages storages = Storages.get();
        private final MoldedPlasticCrateStorage storage;

        private Source(ServerPlayer player, MoldedPlasticCrateStorage storage) {
            super(ModBlockEntities.CRATE.get(), player.blockPosition(), ModBlocks.CRATE.getDefaultState());
            this.storage = storage;
            this.setLevel(player.level());
        }

        @Override
        public Holder<IStorageType<?>> getStorageTypeHolder() {
            return this.storage.getTypeHolder();
        }

        @Override
        public IStorageType<?> getStorageType() {
            return this.getStorageTypeHolder().value();
        }

        @Override
        public void refreshDispose() {
            this.storage.getItems().setDispose(false);
        }

        @Override
        public UUID getId() {
            return this.storage.getId();
        }
    }
}
