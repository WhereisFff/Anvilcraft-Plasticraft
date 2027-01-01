package dev.anvilcraft.plasticraft.client.gui.screen;

import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.client.gui.floating.FloatingScreens;
import dev.anvilcraft.plasticraft.client.renderer.PlasticPaletteTintManager;
import dev.anvilcraft.plasticraft.inventory.PlasticChuteMenu;
import dev.anvilcraft.plasticraft.item.PlasticMeltColor;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.product.ChuteContents;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import dev.anvilcraft.plasticraft.network.InventoryChuteAction;
import dev.anvilcraft.plasticraft.network.InventoryChuteState;
import dev.dubhe.anvilcraft.api.itemhandler.SlotItemHandlerWithFilter;
import dev.dubhe.anvilcraft.client.gui.component.EnableFilterButton;
import dev.dubhe.anvilcraft.client.gui.component.OutputDirectionButton;
import dev.dubhe.anvilcraft.client.gui.screen.IFilterScreen;
import dev.dubhe.anvilcraft.constant.Constant;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Objects;

/** 两种界面共享溜槽槽位和过滤控件，随身窗口省去父容器已经显示的玩家背包。 */
public final class PlasticChuteScreen extends AbstractContainerScreen<PlasticChuteMenu>
    implements IFilterScreen<PlasticChuteMenu>, FloatingScreens.InventoryTarget {
    private static final Identifier OVERLAY = AnvilcraftPlasticraft.of("textures/gui/background/plastic_chute_overlay.png");
    private static final int WORLD_PANEL_HEIGHT = 77;
    private static final int INVENTORY_HEIGHT = 81;
    private static @Nullable PlasticChuteScreen active;
    private final long source;
    private final boolean creative;
    private Identifier base;
    private int tint;
    private ItemStack appearance = ItemStack.EMPTY;
    private int dragSlots;
    private int gather = -1;
    private final LinkedHashMap<Integer, ItemStack> quickMoves = new LinkedHashMap<>();
    private int lastMove = -1;
    private boolean repeatMove;
    private OutputDirectionButton direction;
    private EnableFilterButton filter;
    private boolean pending;
    private boolean closing;

    public PlasticChuteScreen(PlasticChuteMenu menu, Inventory inventory, Component title) {
        this(menu, inventory, title, 0, false);
    }

    private PlasticChuteScreen(PlasticChuteMenu menu, Inventory inventory, Component title, long source, boolean creative) {
        super(menu, inventory, title, 176, source == 0 ? 166 : INVENTORY_HEIGHT);
        this.source = source;
        this.creative = creative;
        this.updateAppearance(menu.stack());
    }

    private void updateAppearance(ItemStack stack) {
        this.appearance = stack;
        var data = MoldedPlasticData.get(stack);
        var material = data.flatMap(product -> PlasticMaterial.fromMelt(product.materialView())).orElse(PlasticMaterial.UNIVERSAL);
        var color = data.map(product -> PlasticMeltColor.get(product.materialView())).orElse(DyeColor.WHITE);
        String background = this.source == 0 ? "_chute_base.png" : "_inventory_chute.png";
        this.base = AnvilcraftPlasticraft.of("textures/gui/background/" + material.key() + background);
        this.tint = (material.isTransparent() ? 0x73000000 : 0xFF000000)
            | (PlasticPaletteTintManager.INSTANCE.tint(material, color) & 0xFFFFFF);
    }

    static boolean open(Screen parent, FloatingScreens.Anchor anchor, long source, ItemStack stack) {
        var inventory = Objects.requireNonNull(Minecraft.getInstance().player).getInventory();
        var screen = new PlasticChuteScreen(PlasticChuteMenu.inInventory(inventory, stack), inventory, stack.getHoverName(), source,
            parent instanceof CreativeModeInventoryScreen);
        return FloatingScreens.open(parent, screen, screen.imageWidth, screen.imageHeight, anchor, screen::onClose);
    }

    @Override
    protected void init() {
        super.init();
        if (this.source != 0) {
            active = this;
        }
        this.direction = this.addRenderableWidget(new OutputDirectionButton(this.leftPos + 134, this.topPos + 18,
            ignored -> this.openPorts(), Direction.DOWN));
        this.filter = this.addRenderableWidget(new EnableFilterButton(this.leftPos + 134, this.topPos + 36,
            ignored -> this.button(PlasticChuteMenu.FILTER), this::isFilterEnabled));
        this.updateButtons();
    }

    private void updateButtons() {
        boolean enabled = this.menu.magnetic() && this.menu.ports().size() >= 2;
        this.direction.active = enabled;
        this.direction.setMessage(Component.translatable(enabled
            ? "screen.anvilcraftplasticraft.chute.ports" : "screen.anvilcraftplasticraft.chute.needs_magnet"));
        this.filter.flush();
    }

    private void openPorts() {
        if (this.direction.active) {
            var anchor = new FloatingScreens.Anchor("chute_ports", () -> this.menu.magnetic()
                ? new ScreenRectangle(this.direction.getX(), this.direction.getY(), 16, 16) : null);
            ChutePortsScreen.open(this, anchor);
        }
    }

    @Override
    public PlasticChuteMenu getFilterMenu() {
        return this.menu;
    }

    @Override
    public int getOffsetX() {
        return this.leftPos;
    }

    @Override
    public int getOffsetY() {
        return this.topPos;
    }

    @Override
    protected void updateSlotWidgets() {
        var widgets = new ArrayList<SlotWidget>();
        for (var slot : this.menu.slots) {
            if (this.source == 0 || slot instanceof SlotItemHandlerWithFilter) {
                widgets.add(this.createFilterSlotWidget(slot, this.minecraft, this.imageWidth, this.leftPos, this.topPos));
            }
        }
        this.setSlotWidgets(widgets);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics) {
        this.menu.refresh();
        if (this.menu.stack() != this.appearance) {
            this.updateAppearance(this.menu.stack());
        }
        if (this.source == 0) {
            this.extractTransparentBackground(graphics);
        }
        int baseHeight = this.source == 0 ? WORLD_PANEL_HEIGHT : INVENTORY_HEIGHT;
        // 浮窗只叠加到九宫格下沿，避免玩家背包的分隔线截断底部纹理。
        int overlayHeight = this.source == 0 ? this.imageHeight : WORLD_PANEL_HEIGHT - 1;
        graphics.blit(GuiPipeline.TEXTURED, this.base, this.leftPos, this.topPos, 0, 0, this.imageWidth, baseHeight,
            this.imageWidth, baseHeight, this.tint);
        graphics.blit(GuiPipeline.TEXTURED, OVERLAY, this.leftPos, this.topPos, 0, 0, this.imageWidth, overlayHeight, 176, 166);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics) {
        var name = this.font.substrByWidth(this.title, this.imageWidth - 16);
        graphics.text(this.font, name.getString(this.imageWidth), (this.imageWidth - this.font.width(name)) / 2,
            Constant.SCREEN_TITLE_Y, 0xFF404040, false);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        this.updateButtons();
        if (this.source == 0) {
            super.extractRenderState(graphics);
        } else {
            this.extractContents(graphics);
        }
        if (!this.direction.active) {
            int x = this.direction.getX();
            int y = this.direction.getY();
            graphics.fill(x, y, x + 16, y + 16, 0x99525252);
            if (this.direction.isMouseOver(graphics.mouseX(), graphics.mouseY())) {
                graphics.setTooltipForNextFrame(this.direction.getMessage(), graphics.mouseX(), graphics.mouseY());
            }
        }
    }

    void button(int button) {
        if (this.source == 0) {
            this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, button);
        } else {
            this.request(-1, button, ContainerInput.PICKUP);
        }
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (dy != 0 && this.getRawHoveredSlot() instanceof SlotItemHandlerWithFilter slot) {
            int index = slot.getContainerSlot();
            int step = this.minecraft.hasShiftDown() ? 5 : 1;
            int previous = this.getSlotLimit(index);
            int limit = Math.clamp(previous + (dy > 0 ? step : -step), 1, 64);
            if (limit != previous && !this.pending) {
                this.button(index * 64 + limit);
                this.setSlotLimit(index, limit);
            }
            return true;
        }
        return super.mouseScrolled(x, y, dx, dy);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        this.menu.refresh();
        // 第二次按下时首格可能已经清空，保留首次转移的样本，让松开事件归集同类物品。
        this.repeatMove = doubleClick && event.isLeftMouse() && event.hasShiftDown()
            && this.getRawHoveredSlot() instanceof SlotItemHandlerWithFilter slot && slot.index == this.lastMove;
        if (!this.repeatMove) {
            this.lastMove = -1;
        }
        try {
            return super.mouseClicked(event, doubleClick);
        } finally {
            this.repeatMove = false;
        }
    }

    @Override
    protected void slotClicked(@Nullable SlotWidget slot, int id, int button, ContainerInput input) {
        if (input == ContainerInput.QUICK_MOVE && slot != null && slot.slot() instanceof SlotItemHandlerWithFilter) {
            if (this.repeatMove || this.pending && slot.slot().index == this.lastMove) {
                return;
            }
            if (!this.pending && slot.slot().hasItem()) {
                this.lastMove = slot.slot().index;
            }
        }
        if (this.source == 0) {
            super.slotClicked(slot, id, button, input);
        } else if (input == ContainerInput.QUICK_CRAFT) {
            int phase = AbstractContainerMenu.getQuickcraftHeader(button);
            if (phase == 0) {
                this.dragSlots = 0;
            } else if (phase == 1 && slot != null && slot.slot() instanceof SlotItemHandlerWithFilter) {
                this.dragSlots |= 1 << slot.slot().getContainerSlot();
            } else if (phase == 2 && this.dragSlots != 0) {
                this.request(this.dragSlots, AbstractContainerMenu.getQuickcraftType(button), input);
                this.dragSlots = 0;
            }
        } else if (slot != null && slot.slot() instanceof SlotItemHandlerWithFilter) {
            slot.clickSlot(input);
            int index = slot.slot().getContainerSlot();
            if (input == ContainerInput.QUICK_MOVE) {
                this.updateLastQuickMoved(slot.slot());
                if (this.pending) {
                    if (slot.slot().hasItem()) {
                        this.quickMoves.put(index, slot.slot().getItem().copy());
                    }
                    return;
                }
            } else if (this.pending && input == ContainerInput.PICKUP_ALL) {
                this.gather = index;
                return;
            }
            this.request(index, input == ContainerInput.CLONE ? 2 : button, input);
        }
    }

    private void request(int slot, int button, ContainerInput input) {
        if (this.pending || this.minecraft.player == null) {
            return;
        }
        this.pending = true;
        var cursor = this.creative ? this.minecraft.player.containerMenu.getCarried().copy() : ItemStack.EMPTY;
        ClientPacketDistributor.sendToServer(new InventoryChuteAction(this.source, slot, button, input, this.creative, cursor));
    }

    public static void accept(InventoryChuteState state) {
        var screen = active;
        if (screen == null || screen.source != state.source()) {
            return;
        }
        screen.pending = false;
        if (state.contents().isEmpty()) {
            FloatingScreens.close(screen);
            return;
        }
        screen.menu.items().restore(state.contents().orElseThrow());
        if (screen.creative && screen.minecraft.player != null) {
            screen.minecraft.player.containerMenu.setCarried(state.cursor());
        }
        screen.menu.refresh();
        if (screen.closing) {
            FloatingScreens.close(screen);
        } else if (screen.gather >= 0) {
            screen.request(screen.gather, 0, ContainerInput.PICKUP_ALL);
            screen.gather = -1;
        } else {
            for (var next = screen.quickMoves.pollFirstEntry(); next != null; next = screen.quickMoves.pollFirstEntry()) {
                var stack = screen.menu.getSlot(PlasticChuteMenu.FIRST_SLOT + next.getKey()).getItem();
                if (ItemStack.isSameItemSameComponents(stack, next.getValue())) {
                    screen.request(next.getKey(), 0, ContainerInput.QUICK_MOVE);
                    break;
                }
            }
        }
    }

    @Override
    public boolean waitingForCursor() {
        return this.pending;
    }

    @Override
    public boolean acceptsShortcut(MouseButtonEvent mouse) {
        return (mouse.isLeftMouse() || mouse.isRightMouse()) && mouse.hasShiftDown();
    }

    @Override
    public void clickInventory(int slot, MouseButtonEvent mouse, boolean doubleClick) {
        this.request(ChuteContents.SLOTS + slot, mouse.isRightMouse() ? 1 : 0, ContainerInput.QUICK_MOVE);
    }

    @Override
    public void onClose() {
        if (this.source == 0) {
            super.onClose();
        } else if (this.pending) {
            this.closing = true;
        } else {
            FloatingScreens.close(this);
        }
    }

    @Override
    public void removed() {
        if (this.source == 0) {
            super.removed();
        } else {
            if (active == this) {
                active = null;
            }
            InventoryWindows.release(this.source);
        }
    }
}
