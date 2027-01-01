package dev.anvilcraft.plasticraft.client.gui.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.client.gui.floating.FloatingScreens;
import dev.anvilcraft.plasticraft.client.renderer.PlasticPaletteTintManager;
import dev.anvilcraft.plasticraft.inventory.PlasticChuteMenu;
import dev.anvilcraft.plasticraft.item.PlasticMeltColor;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.mixin.InventoryWindowSlotAccessor;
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
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;

/** 两种界面共享溜槽槽位和过滤控件，随身窗口省去父容器已经显示的玩家背包。 */
public final class PlasticChuteScreen extends AbstractContainerScreen<PlasticChuteMenu>
    implements IFilterScreen<PlasticChuteMenu>, FloatingScreens.InventoryTarget {
    private static final ResourceLocation OVERLAY = AnvilcraftPlasticraft.of("textures/gui/background/plastic_chute_overlay.png");
    private static final int WORLD_PANEL_HEIGHT = 77;
    private static final int INVENTORY_HEIGHT = 81;
    private static @Nullable PlasticChuteScreen active;
    private final long source;
    private final boolean creative;
    private ResourceLocation base;
    private int tint;
    private ItemStack appearance = ItemStack.EMPTY;
    private int dragSlots;
    private int gather = -1;
    private final LinkedHashMap<Integer, ItemStack> quickMoves = new LinkedHashMap<>();
    private int lastMove = -1;
    private ItemStack moved = ItemStack.EMPTY;
    private boolean pressing;
    private OutputDirectionButton direction;
    private EnableFilterButton filter;
    private boolean pending;
    private boolean closing;

    public PlasticChuteScreen(PlasticChuteMenu menu, Inventory inventory, Component title) {
        this(menu, inventory, title, 0, false);
    }

    private PlasticChuteScreen(PlasticChuteMenu menu, Inventory inventory, Component title, long source, boolean creative) {
        super(menu, inventory, title);
        this.imageHeight = source == 0 ? 166 : INVENTORY_HEIGHT;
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
    public void renderSlot(GuiGraphics graphics, Slot slot) {
        if (this.source == 0 || slot instanceof SlotItemHandlerWithFilter) {
            super.renderSlot(graphics, slot);
            IFilterScreen.super.renderSlot(graphics, slot);
        }
    }

    @Override
    protected boolean isHovering(int x, int y, int width, int height, double mouseX, double mouseY) {
        return (this.source == 0 || y < INVENTORY_HEIGHT) && super.isHovering(x, y, width, height, mouseX, mouseY);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (this.source == 0) {
            super.renderBackground(graphics, mouseX, mouseY, partialTick);
        } else {
            this.renderBg(graphics, partialTick, mouseX, mouseY);
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int baseHeight = this.source == 0 ? WORLD_PANEL_HEIGHT : INVENTORY_HEIGHT;
        // 浮窗只叠加到九宫格下沿，避免玩家背包的分隔线截断底部纹理。
        int overlayHeight = this.source == 0 ? this.imageHeight : WORLD_PANEL_HEIGHT - 1;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        graphics.setColor(FastColor.ARGB32.red(this.tint) / 255f, FastColor.ARGB32.green(this.tint) / 255f,
            FastColor.ARGB32.blue(this.tint) / 255f, FastColor.ARGB32.alpha(this.tint) / 255f);
        try {
            graphics.blit(this.base, this.leftPos, this.topPos, 0, 0, this.imageWidth, baseHeight, this.imageWidth, baseHeight);
            graphics.setColor(1, 1, 1, 1);
            graphics.blit(OVERLAY, this.leftPos, this.topPos, 0, 0, this.imageWidth, overlayHeight, 176, 166);
        } finally {
            graphics.setColor(1, 1, 1, 1);
            RenderSystem.disableBlend();
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        var name = this.font.substrByWidth(this.title, this.imageWidth - 16);
        graphics.drawString(this.font, name.getString(), (this.imageWidth - this.font.width(name)) / 2,
            Constant.SCREEN_TITLE_Y, 0xFF404040, false);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.menu.refresh();
        if (this.menu.stack() != this.appearance) {
            this.updateAppearance(this.menu.stack());
        }
        this.updateButtons();
        super.render(graphics, mouseX, mouseY, partialTick);
        if (!this.direction.active) {
            int x = this.direction.getX();
            int y = this.direction.getY();
            graphics.fill(x, y, x + 16, y + 16, 0x99525252);
        }
        this.renderTooltip(graphics, mouseX, mouseY);
        if (this.menu.getCarried().isEmpty() && this.hoveredSlot instanceof SlotItemHandlerWithFilter slot) {
            var stack = this.getHoveredFilterItem(slot);
            if (!stack.isEmpty()) {
                graphics.renderTooltip(this.font, this.getTooltipFromContainerItem(stack), stack.getTooltipImage(), stack, mouseX, mouseY);
            } else if (this.isFilterEnabled() && this.isSlotDisabled(slot.getContainerSlot())) {
                graphics.renderTooltip(this.font, Component.translatable("screen.anvilcraft.slot.disable.tooltip"), mouseX, mouseY);
            }
        }
    }

    @Override
    protected List<Component> getTooltipFromContainerItem(ItemStack stack) {
        var lines = super.getTooltipFromContainerItem(stack);
        if (this.hoveredSlot instanceof SlotItemHandlerWithFilter) {
            lines.add(SCROLL_WHEEL_TO_CHANGE_STACK_LIMIT_TOOLTIP);
            lines.add(SHIFT_TO_SCROLL_FASTER_TOOLTIP);
        }
        return lines;
    }

    void button(int button) {
        if (this.source == 0) {
            this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, button);
        } else {
            this.request(-1, button, ClickType.PICKUP);
        }
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (dy != 0 && this.hoveredSlot instanceof SlotItemHandlerWithFilter slot) {
            int index = slot.getContainerSlot();
            int step = Screen.hasShiftDown() ? 5 : 1;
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
    public boolean mouseClicked(double x, double y, int button) {
        this.menu.refresh();
        if (button != 0 || !hasShiftDown()) {
            this.lastMove = -1;
        }
        this.pressing = true;
        try {
            return super.mouseClicked(x, y, button);
        } finally {
            this.pressing = false;
        }
    }

    @Override
    protected void slotClicked(@Nullable Slot slot, int id, int button, ClickType input) {
        if (input == ClickType.QUICK_MOVE && slot instanceof SlotItemHandlerWithFilter) {
            if (this.pressing && button == 0) {
                var access = (InventoryWindowSlotAccessor) (Object) this;
                // 首次转移后槽位可能已空，保留物品样本，归集由原版在松开时处理。
                if (access.plasticraft$isDoubleClick() && slot.index == this.lastMove) {
                    access.plasticraft$setLastQuickMoved(this.moved);
                    return;
                }
                this.lastMove = !this.pending && slot.hasItem() ? slot.index : -1;
                this.moved = slot.getItem().copy();
            } else if (this.pending && slot.index == this.lastMove) {
                return;
            }
        }
        if (this.source == 0) {
            super.slotClicked(slot, id, button, input);
        } else if (input == ClickType.QUICK_CRAFT) {
            int phase = AbstractContainerMenu.getQuickcraftHeader(button);
            if (phase == 0) {
                this.dragSlots = 0;
            } else if (phase == 1 && slot instanceof SlotItemHandlerWithFilter) {
                this.dragSlots |= 1 << slot.getContainerSlot();
            } else if (phase == 2 && this.dragSlots != 0) {
                this.request(this.dragSlots, AbstractContainerMenu.getQuickcraftType(button), input);
                this.dragSlots = 0;
            }
        } else if (slot instanceof SlotItemHandlerWithFilter) {
            int index = slot.getContainerSlot();
            if (this.pending && input == ClickType.QUICK_MOVE) {
                if (slot.hasItem()) {
                    this.quickMoves.put(index, slot.getItem().copy());
                }
                return;
            }
            if (this.pending && input == ClickType.PICKUP_ALL) {
                this.gather = index;
                return;
            }
            this.request(index, input == ClickType.CLONE ? 2 : button, input);
        }
    }

    private void request(int slot, int button, ClickType input) {
        if (this.pending || this.minecraft.player == null) {
            return;
        }
        this.pending = true;
        var cursor = this.creative ? this.minecraft.player.containerMenu.getCarried().copy() : ItemStack.EMPTY;
        PacketDistributor.sendToServer(new InventoryChuteAction(this.source, slot, button, input, this.creative, cursor));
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
            screen.request(screen.gather, 0, ClickType.PICKUP_ALL);
            screen.gather = -1;
        } else {
            for (var next = screen.quickMoves.pollFirstEntry(); next != null; next = screen.quickMoves.pollFirstEntry()) {
                var stack = screen.menu.getSlot(PlasticChuteMenu.FIRST_SLOT + next.getKey()).getItem();
                if (ItemStack.isSameItemSameComponents(stack, next.getValue())) {
                    screen.request(next.getKey(), 0, ClickType.QUICK_MOVE);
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
    public boolean acceptsShortcut(int button) {
        return (button == 0 || button == 1) && hasShiftDown();
    }

    @Override
    public void clickInventory(int slot, int button) {
        this.request(ChuteContents.SLOTS + slot, button, ClickType.QUICK_MOVE);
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
