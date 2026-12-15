package dev.anvilcraft.plasticraft.client.gui.screen;

import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.client.gui.floating.FloatingScreens;
import dev.anvilcraft.plasticraft.inventory.InventoryWindowSession;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;
import dev.anvilcraft.plasticraft.network.InventoryWindowClose;
import dev.anvilcraft.plasticraft.network.InventoryWindowRequest;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jspecify.annotations.Nullable;

import java.util.function.Supplier;

/** 背包制品共用开窗请求和槽位定位，原菜单被替换时丢弃迟到的响应。 */
@EventBusSubscriber(modid = AnvilcraftPlasticraft.MOD_ID, value = Dist.CLIENT)
public final class InventoryWindows {
    private static int nextRequest;
    private static @Nullable Pending pending;

    private InventoryWindows() {
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void request(ScreenEvent.MouseButtonPressed.Pre event) {
        if (!(event.getScreen() instanceof AbstractContainerScreen<?> parent) || !event.getMouseButtonEvent().isRightMouse() && pending == null) {
            return;
        }
        var player = Minecraft.getInstance().player;
        if (player == null || player.isSpectator() || !parent.getMenu().getCarried().isEmpty()) {
            return;
        }
        Slot slot = parent.getRawHoveredSlot();
        if (slot == null || slot.container != player.getInventory() || !slot.mayPickup(player)
            || !InventoryWindowSession.canOpen(slot.getItem())) {
            return;
        }
        if (pending != null && pending.parent == parent && pending.slot == slot) {
            if (event.getMouseButtonEvent().isRightMouse()) {
                pending = null;
            }
        } else if (event.getMouseButtonEvent().isRightMouse()) {
            FloatingScreens.close(parent);
            pending = new Pending(++nextRequest, parent, slot, slot.getItem().copy());
            int menu = parent instanceof CreativeModeInventoryScreen ? player.inventoryMenu.containerId : parent.getMenu().containerId;
            ClientPacketDistributor.sendToServer(new InventoryWindowRequest(nextRequest, menu, slot.getSlotIndex()));
        } else {
            return;
        }
        FloatingScreens.consumePress(event.getButton());
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void cancelRequest(ScreenEvent.Closing event) {
        if (pending != null && pending.parent == event.getScreen()) {
            pending = null;
        }
    }

    public static void accept(int request, long source) {
        Pending opening = pending;
        if (opening == null || opening.request != request) {
            release(source);
            return;
        }
        pending = null;
        var client = Minecraft.getInstance();
        var stack = opening.slot.getItem();
        var data = MoldedPlasticData.get(stack).orElse(null);
        var requested = MoldedPlasticData.get(opening.original).orElseThrow();
        if (source == 0 || client.gui.screen() != opening.parent || client.player == null || data == null
            || !requested.modelHash().equals(data.modelHash()) || !requested.finalType().equals(data.finalType())
            || !opening.open(source, data)) {
            release(source);
        }
    }

    static void release(long source) {
        if (source != 0 && Minecraft.getInstance().getConnection() != null) {
            ClientPacketDistributor.sendToServer(new InventoryWindowClose(source));
        }
    }

    private record Pending(int request, AbstractContainerScreen<?> parent, Slot slot, ItemStack original) {
        private boolean open(long source, MoldedPlasticData data) {
            ItemStack stack = this.slot.getItem();
            Supplier<@Nullable ScreenRectangle> anchor = () -> this.anchor(data);
            if (MoldingProductTypes.isCrate(data.finalType())) {
                if (data.storageId().isEmpty()) {
                    return false;
                }
                var screen = new InventoryCrateScreen(BlockPos.of(source), stack.getHoverName());
                if (!FloatingScreens.open(this.parent, screen, screen.getImageWidth(), screen.getImageHeight(), anchor, screen::onClose)) {
                    return false;
                }
                this.parent.getMinecraft().player.playSound(SoundEvents.BARREL_OPEN, 0.6f, 1f);
                return true;
            }
            if (MoldingProductTypes.isAnvil(data.finalType())) {
                return InventoryAnvilScreen.open(this.parent, anchor, source, data);
            }
            return InventoryTrayScreen.open(this.parent, anchor, source, stack, data);
        }

        private @Nullable ScreenRectangle anchor(MoldedPlasticData initial) {
            int x = this.parent.getLeftPos() + this.slot.x;
            int y = this.parent.getTopPos() + this.slot.y;
            if (!this.slot.isActive() || !this.parent.getMenu().slots.contains(this.slot)) {
                return null;
            }
            for (var child : this.parent.children()) {
                if (child instanceof RecipeBookComponent<?> book && book.isVisible() && book.isWidthTooNarrow()) {
                    return null;
                }
            }
            ItemStack stack = this.slot.getItem();
            var current = MoldedPlasticData.get(stack).orElse(null);
            if (current == null || !stack.is(this.original.getItem()) || !initial.finalType().equals(current.finalType())
                || !initial.modelHash().equals(current.modelHash()) || !initial.storageId().equals(current.storageId())) {
                return null;
            }
            return new ScreenRectangle(x - 1, y - 1, 18, 18);
        }
    }
}
