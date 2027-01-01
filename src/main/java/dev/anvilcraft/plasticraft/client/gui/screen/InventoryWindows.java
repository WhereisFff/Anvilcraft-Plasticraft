package dev.anvilcraft.plasticraft.client.gui.screen;

import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.client.gui.floating.FloatingScreens;
import dev.anvilcraft.plasticraft.inventory.InventoryWindowSession;
import dev.anvilcraft.plasticraft.item.PlasticMeltColor;
import dev.anvilcraft.plasticraft.mixin.StorageScreenAccessor;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import dev.anvilcraft.plasticraft.molding.product.storage.CrateTerminals;
import dev.anvilcraft.plasticraft.molding.product.storage.InventoryCrateAccess;
import dev.anvilcraft.plasticraft.molding.product.storage.MoldedPlasticCrateAccess;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;
import dev.anvilcraft.plasticraft.network.InventoryCrateTerminal;
import dev.anvilcraft.plasticraft.network.InventoryWindowClose;
import dev.anvilcraft.plasticraft.network.InventoryWindowRequest;
import dev.dubhe.anvilcraft.item.TerminalItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jspecify.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;

/** 背包制品共用开窗请求和槽位定位，原菜单被替换时丢弃迟到的响应。 */
@EventBusSubscriber(modid = AnvilcraftPlasticraft.MOD_ID, value = Dist.CLIENT)
public final class InventoryWindows {
    private static int nextRequest;
    private static @Nullable Pending pending;
    private static int terminalRequest;
    private static @Nullable InventoryCrateScreen swapping;
    private static int shortcut;
    private static @Nullable Slot shortcutSlot;

    private InventoryWindows() {
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void request(ScreenEvent.MouseButtonPressed.Pre event) {
        boolean rightClick = event.getMouseButtonEvent().isRightMouse();
        if (!(event.getScreen() instanceof AbstractContainerScreen<?> parent) || !rightClick && pending == null) {
            return;
        }
        if (parent instanceof StorageScreenAccessor storage
            && (event.getMouseButtonEvent().hasShiftDown() || storage.plasticraft$bulkActionDown() || storage.plasticraft$interactionPending())) {
            return;
        }
        Slot slot = parent.getRawHoveredSlot();
        if (click(parent, slot, rightClick)) {
            FloatingScreens.consumePress(event.getButton());
            event.setCanceled(true);
        }
    }

    private static boolean click(AbstractContainerScreen<?> parent, @Nullable Slot slot, boolean rightClick) {
        var player = Minecraft.getInstance().player;
        if (player == null || player.isSpectator()) {
            return false;
        }
        ItemStack cursor = parent.getMenu().getCarried();
        if (slot == null || !InventoryWindowSession.canOpen(player, slot)
            || !cursor.isEmpty() && (cursor.getItem() instanceof TerminalItem || !InventoryCrateAccess.isCrate(slot.getItem())
                || MoldedPlasticData.get(cursor).isPresent())) {
            return false;
        }
        var menu = parent instanceof CreativeModeInventoryScreen ? player.inventoryMenu : player.containerMenu;
        int index = parent.getMenu() == menu ? slot.index : menu.findSlot(slot.container, slot.getSlotIndex()).orElse(-1);
        if (index < 0 || index >= menu.slots.size() || !ItemStack.matches(menu.getSlot(index).getItem(), slot.getItem())) {
            return false;
        }
        if (pending != null && pending.parent == parent && (pending.slot == slot || !pending.cursor.isEmpty())) {
            if (rightClick && pending.cursor.isEmpty()) {
                pending = null;
            }
        } else if (rightClick) {
            if (cursor.isEmpty()) {
                FloatingScreens.close(parent);
            }
            pending = new Pending(++nextRequest, parent, slot, slot.getItem().copy(), cursor.copy());
            send(menu.containerId, index, slot, cursor);
        } else {
            return false;
        }
        return true;
    }

    private static void send(int menu, int index, Slot slot, ItemStack cursor) {
        ClientPacketDistributor.sendToServer(new InventoryWindowRequest(nextRequest, menu, index,
            Optional.ofNullable(CrateTerminals.crateId(slot.getItem())), cursor));
    }

    @SubscribeEvent
    public static void disconnect(ClientPlayerNetworkEvent.LoggingOut event) {
        pending = null;
        swapping = null;
        shortcutSlot = null;
    }

    @SubscribeEvent
    public static void insertionHint(ScreenEvent.Render.Foreground event) {
        var client = Minecraft.getInstance();
        if (!(event.getScreen() instanceof AbstractContainerScreen<?> screen) || client.player == null || client.player.isSpectator()) {
            return;
        }
        ItemStack cursor = screen.getMenu().getCarried();
        if (cursor.isEmpty() || cursor.getItem() instanceof TerminalItem || MoldedPlasticData.get(cursor).isPresent()) {
            return;
        }
        for (Slot slot : screen.getMenu().slots) {
            if (InventoryCrateAccess.isCrate(slot.getItem()) && InventoryWindowSession.canOpen(client.player, slot)) {
                event.getGuiGraphics().text(client.font, "+", screen.getLeftPos() + slot.x + 10, screen.getTopPos() + slot.y + 1,
                    0xFFFFFFFF, true);
            }
        }
    }

    @SubscribeEvent
    public static void cancelRequest(ScreenEvent.Closing event) {
        if (pending != null && pending.parent == event.getScreen()) {
            pending = null;
        }
    }

    public static boolean openTerminal() {
        var client = Minecraft.getInstance();
        var player = client.player;
        if (player == null || player.isSpectator() || !player.containerMenu.getCarried().isEmpty()) {
            return false;
        }
        for (Slot slot : player.inventoryMenu.slots) {
            if (CrateTerminals.id(slot.getItem()) == null || !InventoryWindowSession.canOpen(player, slot)) {
                continue;
            }
            if (client.gui.screen() instanceof AbstractContainerScreen<?> screen) {
                for (Slot shown : screen.getMenu().slots) {
                    if (shown.container == slot.container && shown.getSlotIndex() == slot.getContainerSlot() && shown.isActive()) {
                        return click(screen, shown, true);
                    }
                }
            } else if (client.gui.screen() == null) {
                shortcutSlot = slot;
                shortcut = ++nextRequest;
                send(player.inventoryMenu.containerId, slot.index, slot, ItemStack.EMPTY);
                return true;
            }
        }
        return false;
    }

    static void swapTerminal(InventoryCrateScreen screen, long source, ItemStack cursor, ItemStack installed) {
        swapping = screen;
        terminalRequest = ++nextRequest;
        ClientPacketDistributor.sendToServer(new InventoryCrateTerminal(terminalRequest, source, cursor.copy(), installed));
    }

    static boolean swapping(InventoryCrateScreen screen) {
        return swapping == screen;
    }

    public static void accept(int request, long source, ItemStack remaining) {
        if (swapping != null && request == terminalRequest) {
            if (FloatingScreens.contains(swapping)) {
                swapping.finishSwap(remaining);
            }
            swapping = null;
            return;
        }
        if (shortcutSlot != null && request == shortcut) {
            ItemStack stack = shortcutSlot.getItem();
            shortcutSlot = null;
            var data = MoldedPlasticData.get(stack).orElse(null);
            if (source != 0 && Minecraft.getInstance().gui.screen() == null && data != null && CrateTerminals.id(stack) != null) {
                PlasticCrateScreen.open(BlockPos.of(source), stack.getHoverName(),
                    MoldedPlasticCrateAccess.panelMaterial(data), PlasticMeltColor.get(data.materialView()));
            } else {
                release(source);
            }
            return;
        }
        Pending opening = pending;
        if (opening == null || opening.request != request) {
            release(source);
            return;
        }
        pending = null;
        var client = Minecraft.getInstance();
        if (!opening.cursor.isEmpty()) {
            if (opening.parent instanceof CreativeModeInventoryScreen && client.gui.screen() == opening.parent
                && ItemStack.matches(opening.parent.getMenu().getCarried(), opening.cursor)) {
                opening.parent.getMenu().setCarried(remaining);
            }
            return;
        }
        var stack = opening.slot.getItem();
        var data = MoldedPlasticData.get(stack).orElse(null);
        var requested = MoldedPlasticData.get(opening.original).orElseThrow();
        if (source == 0 || client.gui.screen() != opening.parent || client.player == null || data == null
            || !requested.modelHash().equals(data.modelHash()) || !requested.finalType().equals(data.finalType())
            || !opening.open(source, data, client.player.getUUID())) {
            release(source);
        }
    }

    static void release(long source) {
        if (source != 0 && Minecraft.getInstance().getConnection() != null) {
            ClientPacketDistributor.sendToServer(new InventoryWindowClose(source));
        }
    }

    private static String layoutKey(UUID player, ItemStack stack, MoldedPlasticData data) {
        if (data.storageId().isPresent()) {
            return player + "/" + data.storageId().orElseThrow();
        }
        // 同款制品仍需堆叠。布局标识不写入物品，也不包含会随编辑变化的元件设置。
        var name = stack.get(DataComponents.CUSTOM_NAME);
        var identity = new StringBuilder().append(data.finalType()).append('/').append(data.modelHash())
            .append('/').append(BuiltInRegistries.ITEM.getKey(stack.getItem())).append('/').append(PlasticMeltColor.get(data.material()));
        for (var placement : data.contents().trayComponents()) {
            identity.append('/').append(placement.cell().index()).append('=')
                .append(BuiltInRegistries.BLOCK.getKey(placement.component().state().getBlock()));
        }
        identity.append('/').append(name == null ? data.name() : name.getString());
        return player + "/" + UUID.nameUUIDFromBytes(identity.toString().getBytes(StandardCharsets.UTF_8));
    }

    private record Pending(int request, AbstractContainerScreen<?> parent, Slot slot, ItemStack original, ItemStack cursor) {
        private boolean open(long source, MoldedPlasticData data, UUID player) {
            ItemStack stack = this.slot.getItem();
            int menuSlot = this.parent.getMenu().slots.indexOf(this.slot);
            var anchor = new FloatingScreens.Anchor(layoutKey(player, stack, data), () -> this.anchor(data, menuSlot));
            if (MoldingProductTypes.isCrate(data.finalType())) {
                if (data.storageId().isEmpty()) {
                    return false;
                }
                var screen = new InventoryCrateScreen(BlockPos.of(source), this.slot, data,
                    () -> click(this.parent, this.slot, true));
                if (!FloatingScreens.open(this.parent, screen, screen.getImageWidth(), screen.getImageHeight(), anchor, screen::onClose)) {
                    return false;
                }
                this.parent.getMinecraft().player.playSound(SoundEvents.BARREL_OPEN, 0.6f, 1f);
                return true;
            }
            if (MoldingProductTypes.isChute(data.finalType())) {
                return PlasticChuteScreen.open(this.parent, anchor, source, stack);
            }
            if (MoldingProductTypes.isAnvil(data.finalType())) {
                return InventoryAnvilScreen.open(this.parent, anchor, source, data);
            }
            return InventoryTrayScreen.open(this.parent, anchor, source, stack, data);
        }

        private @Nullable ScreenRectangle anchor(MoldedPlasticData initial, int menuSlot) {
            int x = this.parent.getLeftPos() + this.slot.x;
            int y = this.parent.getTopPos() + this.slot.y;
            // 创造物品栏切页会替换槽对象，配方书也可能挡住槽位。已知来源时无需逐帧搜索整个菜单。
            var slots = this.parent.getMenu().slots;
            if (menuSlot < 0 || menuSlot >= slots.size() || slots.get(menuSlot) != this.slot || !this.slot.isActive()) {
                return null;
            }
            for (var child : this.parent.children()) {
                if (child instanceof RecipeBookComponent<?> book && book.isVisible() && book.isWidthTooNarrow()) {
                    return null;
                }
            }
            ItemStack stack = this.slot.getItem();
            var current = MoldedPlasticData.get(stack).orElse(null);
            if (current == null || !stack.is(this.original.getItem()) || current != initial
                && (!initial.finalType().equals(current.finalType()) || !initial.modelHash().equals(current.modelHash())
                    || !initial.storageId().equals(current.storageId()))) {
                return null;
            }
            return new ScreenRectangle(x - 1, y - 1, 18, 18);
        }
    }
}
