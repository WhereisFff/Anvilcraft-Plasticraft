package dev.anvilcraft.plasticraft.inventory;

import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.item.UniversalPlasticBlockItem;
import dev.anvilcraft.plasticraft.molding.product.ChuteContents;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import dev.anvilcraft.plasticraft.molding.product.storage.InventoryCrateAccess;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;
import dev.anvilcraft.plasticraft.network.InventoryAnvilAction;
import dev.anvilcraft.plasticraft.network.InventoryAnvilState;
import dev.anvilcraft.plasticraft.network.InventoryChuteAction;
import dev.anvilcraft.plasticraft.network.InventoryChuteState;
import dev.anvilcraft.plasticraft.network.InventoryTrayEdit;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** 背包浮窗绑定到实际菜单和来源槽位，铁砧输入在窗口存续期间由服务端独立保管。 */
@EventBusSubscriber(modid = AnvilcraftPlasticraft.MOD_ID)
public final class InventoryWindowSession {
    private static final Map<UUID, InventoryWindowSession> SESSIONS = new HashMap<>();
    private static long nextId;

    private final long id = ++nextId;
    private final ServerPlayer player;
    private final ResourceKey<Level> dimension;
    private final AbstractContainerMenu host;
    private final Slot slot;
    private final @Nullable HardenedResinAnvilMenu anvil;
    private final @Nullable PlasticChuteMenu chute;
    private ItemStack expected;

    private InventoryWindowSession(ServerPlayer player, Slot slot, boolean anvil) {
        this.player = player;
        this.dimension = player.level().dimension();
        this.host = player.containerMenu;
        this.slot = slot;
        this.expected = slot.getItem().copy();
        this.chute = MoldedPlasticData.get(this.expected).filter(data -> MoldingProductTypes.isChute(data.finalType())).isPresent()
            ? PlasticChuteMenu.inInventory(player.getInventory(), this.expected) : null;
        this.anvil = anvil ? HardenedResinAnvilMenu.inInventory(player.getInventory()) : null;
    }

    public static boolean canOpen(ItemStack stack) {
        if (!(stack.getItem() instanceof UniversalPlasticBlockItem)) {
            return false;
        }
        var data = MoldedPlasticData.get(stack).orElse(null);
        return data != null && (MoldingProductTypes.isCrate(data.finalType()) || MoldingProductTypes.isAnvil(data.finalType())
            || MoldingProductTypes.isChute(data.finalType())
            || MoldingProductTypes.isTray(data.finalType()) && data.contents().trayComponents().stream()
                .anyMatch(placement -> InventoryTrayEdit.supports(placement.component())));
    }

    public static boolean canOpen(Player player, Slot slot) {
        if (!slot.isActive() || !slot.mayPickup(player) || !canOpen(slot.getItem())) {
            return false;
        }
        if (InventoryCrateAccess.isCrate(slot.getItem())) {
            // 结果预览等只读槽不能用来生成仓储或分离堆叠。
            return slot.mayPlace(slot.getItem());
        }
        int index = slot.getSlotIndex();
        return slot.container == player.getInventory() && (index < Inventory.INVENTORY_SIZE || index == Inventory.SLOT_OFFHAND);
    }

    private static @Nullable Slot findSlot(ServerPlayer player, int menuId, int index) {
        var menu = player.containerMenu;
        if (player.isSpectator() || !player.isAlive() || menu.containerId != menuId || !menu.stillValid(player)
            || index < 0 || index >= menu.slots.size()) {
            return null;
        }
        Slot slot = menu.getSlot(index);
        return canOpen(player, slot) ? slot : null;
    }

    public static ItemStack insert(ServerPlayer player, int menuId, int index, ItemStack expected) {
        Slot slot = findSlot(player, menuId, index);
        var menu = player.containerMenu;
        boolean creative = player.hasInfiniteMaterials() && menu == player.inventoryMenu;
        ItemStack carried = creative ? expected : menu.getCarried();
        if (slot == null || !InventoryCrateAccess.isCrate(slot.getItem()) || !ItemStack.matches(carried, expected)
            || carried.isEmpty() || carried.getCount() > carried.getMaxStackSize()
            || !carried.isItemEnabled(player.level().enabledFeatures())) {
            return carried;
        }
        ItemStack remaining = InventoryCrateAccess.insert(player, slot, carried);
        if (!creative) {
            menu.setCarried(remaining);
        }
        menu.broadcastChanges();
        return remaining;
    }

    public static long open(ServerPlayer player, int menuId, int index) {
        Slot slot = findSlot(player, menuId, index);
        if (slot == null) {
            return 0;
        }
        var data = MoldedPlasticData.get(slot.getItem()).orElseThrow();
        if (MoldingProductTypes.isTray(data.finalType()) && slot.getItem().getCount() != 1) {
            return 0;
        }
        release(player);
        InventoryCrateAccess.revoke(player);
        if (MoldingProductTypes.isCrate(data.finalType())) {
            return InventoryCrateAccess.open(player, slot);
        }
        if (MoldingProductTypes.isChute(data.finalType()) && slot.getItem().getCount() > 1) {
            int free = player.getInventory().getFreeSlot();
            if (free < 0 || !ChuteContents.get(slot.getItem()).equals(ChuteContents.EMPTY)) {
                player.sendSystemMessage(Component.translatable("message.anvilcraftplasticraft.chute_needs_slot"));
                return 0;
            }
            ItemStack remainder = slot.getItem().copyWithCount(slot.getItem().getCount() - 1);
            slot.set(slot.getItem().copyWithCount(1));
            player.getInventory().setItem(free, remainder);
            player.containerMenu.broadcastChanges();
        }
        var session = new InventoryWindowSession(player, slot, MoldingProductTypes.isAnvil(data.finalType()));
        SESSIONS.put(player.getUUID(), session);
        return session.id;
    }

    private boolean valid() {
        return this.host == this.player.containerMenu && this.player.isAlive() && !this.player.isSpectator()
            && this.dimension.equals(this.player.level().dimension()) && this.host.stillValid(this.player)
            && this.slot.index >= 0 && this.slot.index < this.host.slots.size() && this.host.getSlot(this.slot.index) == this.slot
            && this.slot.isActive() && this.slot.mayPickup(this.player) && ItemStack.matches(this.slot.getItem(), this.expected);
    }

    private static @Nullable InventoryWindowSession resolve(ServerPlayer player, long id) {
        var session = SESSIONS.get(player.getUUID());
        if (session == null || session.player != player || session.id != id) {
            return null;
        }
        if (!session.valid()) {
            release(player);
            return null;
        }
        return session;
    }

    public static boolean editTray(ServerPlayer player, InventoryTrayEdit edit) {
        var session = resolve(player, edit.source());
        if (session == null || session.anvil != null || session.chute != null) {
            return false;
        }
        ItemStack stack = session.slot.getItem();
        var data = MoldedPlasticData.get(stack).orElseThrow();
        var replacement = edit.apply(player, data);
        if (replacement == null) {
            return false;
        }
        if (replacement != data) {
            MoldedPlasticData.set(stack, replacement);
            session.expected = stack.copy();
            session.slot.setChanged();
            session.host.broadcastChanges();
        }
        return true;
    }

    public static InventoryChuteState useChute(ServerPlayer player, InventoryChuteAction action) {
        var session = resolve(player, action.source());
        if (session == null || session.chute == null || !action.valid(session.slot.getContainerSlot())) {
            return InventoryChuteState.invalid(action.source());
        }
        var menu = session.chute;
        boolean creative = player.hasInfiniteMaterials() && session.host == player.inventoryMenu && action.creative();
        ItemStack cursor = creative ? action.cursor().copy() : session.host.getCarried();
        if (creative && (!cursor.isItemEnabled(player.level().enabledFeatures()) || cursor.getCount() > cursor.getMaxStackSize())) {
            return InventoryChuteState.invalid(action.source());
        }
        if (action.slot() == -1) {
            if (!menu.clickMenuButton(player, action.button())) {
                return InventoryChuteState.invalid(action.source());
            }
        } else {
            int slot = PlasticChuteMenu.FIRST_SLOT + action.slot();
            if (action.input() != ContainerInput.QUICK_CRAFT && action.slot() >= ChuteContents.SLOTS) {
                int index = action.slot() - ChuteContents.SLOTS;
                int parent = session.host.findSlot(player.getInventory(), index).orElse(-1);
                if (parent < 0 || !session.host.getSlot(parent).isActive() || !session.host.getSlot(parent).mayPickup(player)) {
                    return InventoryChuteState.invalid(action.source());
                }
                slot = menu.findSlot(player.getInventory(), index).orElseThrow();
            }
            menu.setCarried(cursor);
            try {
                if (action.input() == ContainerInput.QUICK_CRAFT) {
                    if (!AbstractContainerMenu.isValidQuickcraftType(action.button(), player)) {
                        return InventoryChuteState.invalid(action.source());
                    }
                    menu.clicked(-999, AbstractContainerMenu.getQuickcraftMask(0, action.button()), action.input(), player);
                    for (int i = 0; i < ChuteContents.SLOTS; i++) {
                        if ((action.slot() & (1 << i)) != 0) {
                            menu.clicked(PlasticChuteMenu.FIRST_SLOT + i, AbstractContainerMenu.getQuickcraftMask(1, action.button()),
                                action.input(), player);
                        }
                    }
                    menu.clicked(-999, AbstractContainerMenu.getQuickcraftMask(2, action.button()), action.input(), player);
                } else {
                    menu.clicked(slot, action.button(), action.input(), player);
                }
                cursor = menu.getCarried();
                if (!creative) {
                    session.host.setCarried(cursor);
                }
            } finally {
                menu.setCarried(ItemStack.EMPTY);
            }
        }
        var contents = menu.items().snapshot();
        ItemStack updated = session.expected.copy();
        contents.applyTo(updated);
        session.slot.set(updated);
        session.expected = updated.copy();
        session.host.broadcastChanges();
        return new InventoryChuteState(session.id, Optional.of(contents), cursor.copy());
    }

    public static @Nullable InventoryAnvilState useAnvil(ServerPlayer player, InventoryAnvilAction action) {
        var session = resolve(player, action.source());
        if (session == null || session.anvil == null || !action.valid(session.slot.getContainerSlot())) {
            return null;
        }
        HardenedResinAnvilMenu menu = session.anvil;
        boolean virtualCursor = player.hasInfiniteMaterials() && session.host == player.inventoryMenu && action.creative();
        ItemStack cursor = session.host.getCarried();
        if (action.renaming()) {
            menu.setItemName(action.name());
        } else {
            int slot = action.slot();
            if (slot > AnvilMenu.RESULT_SLOT) {
                int index = action.inventorySlot();
                int hostSlot = session.host.findSlot(player.getInventory(), index).orElse(-1);
                if (hostSlot < 0 || !session.host.getSlot(hostSlot).isActive() || !session.host.getSlot(hostSlot).mayPickup(player)) {
                    return null;
                }
                slot = menu.findSlot(player.getInventory(), index).orElseThrow();
            }
            if (virtualCursor) {
                if (!action.cursor().isItemEnabled(player.level().enabledFeatures())
                    || action.cursor().getCount() > action.cursor().getMaxStackSize()) {
                    return null;
                }
                cursor = action.cursor().copy();
            }
            ItemStack left = menu.getSlot(0).getItem().copy();
            menu.setCarried(cursor);
            try {
                if (slot != AnvilMenu.RESULT_SLOT || action.input() != ContainerInput.QUICK_MOVE || menu.canStoreResult()) {
                    menu.clicked(slot, action.button(), action.input(), player);
                }
                cursor = menu.getCarried();
                if (!virtualCursor) {
                    session.host.setCarried(cursor);
                }
            } finally {
                // 关闭副菜单时只归还砧上两件输入，不能重复归还原菜单的鼠标物品。
                menu.setCarried(ItemStack.EMPTY);
            }
            if (!ItemStack.isSameItemSameComponents(left, menu.getSlot(0).getItem())) {
                menu.resetName();
            }
            session.host.broadcastChanges();
        }
        return InventoryAnvilState.of(action, menu, cursor, player);
    }

    public static void close(ServerPlayer player, long id) {
        if (id < 0) {
            InventoryCrateAccess.close(player, id);
            return;
        }
        var session = SESSIONS.get(player.getUUID());
        if (session != null && session.id == id && session.player == player) {
            release(player);
        }
    }

    private static void release(ServerPlayer player) {
        var session = SESSIONS.remove(player.getUUID());
        if (session != null && session.anvil != null) {
            session.anvil.returnInputs();
            session.anvil.removed(session.player);
            if (!session.player.hasDisconnected()) {
                session.player.containerMenu.broadcastChanges();
            }
        }
    }

    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post event) {
        if (!SESSIONS.isEmpty() && event.getEntity() instanceof ServerPlayer player) {
            var session = SESSIONS.get(player.getUUID());
            if (session != null && !session.valid()) {
                release(player);
            }
        }
    }

    @SubscribeEvent
    public static void closeMenu(PlayerContainerEvent.Close event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            release(player);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            release(player);
        }
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            release(player);
        }
    }

    @SubscribeEvent
    public static void stopping(ServerStoppingEvent event) {
        for (var session : List.copyOf(SESSIONS.values())) {
            release(session.player);
        }
    }
}
