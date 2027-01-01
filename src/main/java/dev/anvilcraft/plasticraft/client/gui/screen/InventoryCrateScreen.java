package dev.anvilcraft.plasticraft.client.gui.screen;

import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.client.gui.floating.FloatingScreens;
import dev.anvilcraft.plasticraft.item.PlasticMeltColor;
import dev.anvilcraft.plasticraft.mixin.StorageScreenAccessor;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import dev.anvilcraft.plasticraft.molding.product.storage.CrateTerminals;
import dev.anvilcraft.plasticraft.molding.product.storage.MoldedPlasticCrateAccess;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;
import dev.anvilcraft.plasticraft.network.InventoryCrateCursor;
import dev.dubhe.anvilcraft.client.gui.component.category.CategoryList;
import dev.dubhe.anvilcraft.item.TerminalItem;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import java.util.function.BooleanSupplier;

/** 复用本体仓储的搜索、排序、合成和存取操作，物品栏与鼠标物品由下层界面绘制。 */
public final class InventoryCrateScreen extends PlasticCrateScreen implements FloatingScreens.InventoryTarget {
    public static final int ROWS = 11;
    private static final Identifier EMPTY_TERMINAL = AnvilcraftPlasticraft.of("empty_terminal");
    private final BlockPos source;
    private final Slot crate;
    private final boolean terminalSlot;
    private int terminalX;
    private final BooleanSupplier insert;
    private final boolean creativeInventory;
    private final IntSet withdrawn = new IntOpenHashSet();
    private int inventorySlot = -1;
    private ItemStack lastCursor = ItemStack.EMPTY;
    private boolean closing;

    InventoryCrateScreen(BlockPos source, Slot crate, MoldedPlasticData data, BooleanSupplier insert) {
        super(source, crate.getItem().getHoverName(), MoldedPlasticCrateAccess.panelMaterial(data),
            PlasticMeltColor.get(data.materialView()));
        this.source = source;
        this.crate = crate;
        this.terminalSlot = MoldingProductTypes.supportsTerminal(data.finalType());
        this.insert = insert;
        this.creativeInventory = this.minecraft.gui.screen() instanceof CreativeModeInventoryScreen;
    }

    public void drawTerminal(GuiGraphicsExtractor graphics, boolean flipped) {
        this.terminalX = this.leftPos + (flipped ? 173 : 279);
        int y = this.topPos + 130;
        if (!this.terminalSlot) {
            // 浮窗底图自带凹槽，树脂箱的侧栏需要把槽框一起盖住。
            graphics.fill(this.terminalX - 1, y - 1, this.terminalX + 17, y + 17, 0xFFC6C6C6);
            return;
        }
        var installed = CrateTerminals.terminal(this.crate.getItem());
        if (installed.isEmpty()) {
            graphics.blitSprite(GuiPipeline.TEXTURED, EMPTY_TERMINAL, this.terminalX, y, 16, 16);
        } else {
            graphics.item(installed, this.terminalX, y);
        }
        if (this.overTerminal(graphics.mouseX(), graphics.mouseY())) {
            graphics.fill(this.terminalX, y, this.terminalX + 16, y + 16, 0x80FFFFFF);
            if (this.minecraft.player != null && this.minecraft.player.containerMenu.getCarried().isEmpty()) {
                if (installed.isEmpty()) {
                    graphics.setTooltipForNextFrame(Component.translatable("tooltip.anvilcraftplasticraft.terminal_slot"),
                        graphics.mouseX(), graphics.mouseY());
                } else {
                    graphics.setTooltipForNextFrame(this.font, installed, graphics.mouseX(), graphics.mouseY());
                }
            }
        }
    }

    private boolean overTerminal(double x, double y) {
        return this.terminalSlot && x >= this.terminalX && x < this.terminalX + 16 && y >= this.topPos + 130 && y < this.topPos + 146;
    }

    public boolean swapping() {
        return InventoryWindows.swapping(this);
    }

    void finishSwap(ItemStack remaining) {
        // 槽号只对上一次的仓储组合有效，不能让快捷键在新列表返回前命中旧物品。
        var storage = (StorageScreenAccessor) (Object) this;
        storage.plasticraft$order().clear();
        storage.plasticraft$displayOrder().clear();
        storage.plasticraft$reorder();
        if (this.creativeInventory && this.minecraft.player != null) {
            this.minecraft.player.containerMenu.setCarried(remaining);
            this.lastCursor = remaining.copy();
        }
    }

    @Override
    protected void containerTick() {
        this.syncCreativeCursor();
        super.containerTick();
        if (this.closing && !this.waitingForCursor()) {
            FloatingScreens.close(this);
        }
    }

    @Override
    public boolean acceptsShortcut(MouseButtonEvent mouse) {
        return (mouse.isLeftMouse() || mouse.isRightMouse())
            && (mouse.hasShiftDown() || ((StorageScreenAccessor) (Object) this).plasticraft$bulkActionDown());
    }

    @Override
    public void clickInventory(int slot, MouseButtonEvent mouse, boolean doubleClick) {
        if (this.closing || this.swapping()) {
            return;
        }
        this.syncCreativeCursor();
        // 只在此次点击中暴露背包槽号，让仓储按原有逻辑处理批量、双击、拖动和撤销。
        this.inventorySlot = slot;
        try {
            super.mouseClicked(new MouseButtonEvent(-1, -1, mouse.buttonInfo()), doubleClick);
        } finally {
            this.inventorySlot = -1;
        }
    }

    public int inventorySlot() {
        return this.inventorySlot;
    }

    @Override
    public void dragInventory(int slot) {
        if (((StorageScreenAccessor) (Object) this).plasticraft$quickMoveDragging() && this.minecraft.hasShiftDown()) {
            ((StorageScreenAccessor) (Object) this).plasticraft$queueQuickMove(slot);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (this.closing || this.swapping()) {
            return true;
        }
        this.syncCreativeCursor();
        this.withdrawn.clear();
        if (this.overTerminal(event.x(), event.y())) {
            if (!this.waitingForCursor() && this.minecraft.player != null && (event.isLeftMouse() || event.isRightMouse())) {
                var cursor = this.minecraft.player.containerMenu.getCarried();
                var installed = CrateTerminals.terminal(this.crate.getItem());
                if (cursor.isEmpty() ? !installed.isEmpty() : cursor.getItem() instanceof TerminalItem && cursor.getCount() == 1) {
                    InventoryWindows.swapTerminal(this, this.source.asLong(), cursor, installed);
                }
            }
            return true;
        }
        if (event.isLeftMouse() && event.hasShiftDown()) {
            Integer slot = ((StorageScreenAccessor) (Object) this).plasticraft$storageSlot(event.x(), event.y());
            if (slot != null && slot >= 0) {
                this.withdrawn.add(slot.intValue());
            }
        }
        // 分类列表占满整栏，只有按钮和滚动条会实际处理点击，空白行也可以拖窗。
        if (event.isLeftMouse() && this.getChildAt(event.x(), event.y()).orElse(null) instanceof CategoryList categories) {
            boolean handled = categories.mouseClicked(event, doubleClick);
            this.setFocused(handled ? categories : null);
            this.setDragging(handled);
            return handled;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (event.isLeftMouse() && !this.withdrawn.isEmpty()) {
            if (this.minecraft.hasShiftDown() && !this.closing) {
                Integer slot = ((StorageScreenAccessor) (Object) this).plasticraft$storageSlot(event.x(), event.y());
                if (slot != null && slot >= 0 && this.withdrawn.add(slot.intValue())) {
                    // 复用仓储的取出预测和服务端物品校验，避免滚动或重排后按过期槽号取物。
                    super.mouseClicked(event, false);
                }
            }
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        this.withdrawn.clear();
        return super.mouseReleased(event);
    }

    private void syncCreativeCursor() {
        if (this.creativeInventory && this.minecraft.player != null) {
            ItemStack cursor = this.minecraft.player.containerMenu.getCarried();
            if (!ItemStack.matches(this.lastCursor, cursor)) {
                this.lastCursor = cursor.copy();
                ClientPacketDistributor.sendToServer(new InventoryCrateCursor(this.source.asLong(), this.lastCursor));
            }
        }
    }

    @Override
    public void extractCarriedItem(GuiGraphicsExtractor graphics) {
        // 外层菜单在所有浮窗之上按原始比例绘制一次指针物品。
    }

    @Override
    public boolean waitingForCursor() {
        return this.swapping() || ((StorageScreenAccessor) (Object) this).plasticraft$interactionPending();
    }

    @Override
    public void onClose() {
        var storage = (StorageScreenAccessor) (Object) this;
        if (storage.plasticraft$quickMoveDragging()) {
            storage.plasticraft$finishQuickMove();
        }
        if (this.waitingForCursor()) {
            this.closing = true;
        } else {
            FloatingScreens.close(this);
        }
    }

    @Override
    public void removed() {
        if (this.minecraft.getConnection() != null) {
            super.removed();
            if (this.creativeInventory && !this.waitingForCursor()) {
                // 创造背包关闭时直接丢弃虚拟指针，服务端不应把副本再放回背包。
                ClientPacketDistributor.sendToServer(new InventoryCrateCursor(this.source.asLong(), ItemStack.EMPTY));
            }
            InventoryWindows.release(this.source.asLong());
        }
    }

    public boolean insertFromCursor() {
        return this.minecraft.player != null && !this.minecraft.player.containerMenu.getCarried().isEmpty()
            && (this.waitingForCursor() || this.insert.getAsBoolean());
    }
}
