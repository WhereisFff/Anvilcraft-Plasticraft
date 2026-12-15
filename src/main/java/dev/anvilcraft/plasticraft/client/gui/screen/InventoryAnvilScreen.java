package dev.anvilcraft.plasticraft.client.gui.screen;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.client.gui.floating.FloatingScreens;
import dev.anvilcraft.plasticraft.client.renderer.PlasticPaletteTintManager;
import dev.anvilcraft.plasticraft.item.PlasticMeltColor;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import dev.anvilcraft.plasticraft.network.InventoryAnvilAction;
import dev.anvilcraft.plasticraft.network.InventoryAnvilState;
import dev.dubhe.anvilcraft.constant.Constant;
import dev.dubhe.anvilcraft.constant.SharedTextures;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

/** 背包塑料砧只显示改名栏、两个输入和结果，所有物品与等级变化由服务端铁砧菜单结算。 */
public final class InventoryAnvilScreen extends Screen implements FloatingScreens.InventoryTarget {
    private static final int WIDTH = 176;
    private static final int HEIGHT = 86;
    private static final int[] SLOT_X = {27, 76, 134};
    private static final int SLOT_Y = 47;
    private static @Nullable InventoryAnvilScreen active;
    private final long source;
    private final ResourceLocation base;
    private final ResourceLocation overlay;
    private final int color;
    private final boolean creative;
    private final ItemStack[] items = {ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY};
    private final EditBox name;
    private int cost;
    private boolean allowed;
    private boolean updating;
    private boolean pending;
    private boolean closing;
    private int hovered = -1;

    private InventoryAnvilScreen(long source, MoldedPlasticData data, boolean creative) {
        super(Component.translatable("container.repair"));
        this.source = source;
        this.creative = creative;
        var material = PlasticMaterial.fromMelt(data.material()).orElse(PlasticMaterial.UNIVERSAL);
        String path = "textures/gui/background/" + material.key();
        this.base = AnvilcraftPlasticraft.of(path + "_inventory_anvil.png");
        this.overlay = AnvilcraftPlasticraft.of(path + "_anvil_overlay.png");
        int tint = PlasticPaletteTintManager.INSTANCE.tint(material, PlasticMeltColor.get(data.material()));
        this.color = (material.isTransparent() ? 0x73000000 : 0xFF000000) | (tint & 0xFFFFFF);
        this.name = new EditBox(Minecraft.getInstance().font, 62, 24, 103, 12, this.title);
        this.name.setMaxLength(AnvilMenu.MAX_NAME_LENGTH);
        this.name.setBordered(false);
        this.name.setTextColor(-1);
        this.name.setEditable(false);
        this.name.setResponder(this::rename);
    }

    static boolean open(Screen parent, FloatingScreens.Anchor anchor, long source, MoldedPlasticData data) {
        var screen = new InventoryAnvilScreen(source, data, parent instanceof CreativeModeInventoryScreen);
        return FloatingScreens.open(parent, screen, WIDTH, HEIGHT, anchor, screen::onClose);
    }

    @Override
    protected void init() {
        this.addRenderableWidget(this.name);
        active = this;
    }

    private void rename(String value) {
        if (!this.updating && !this.items[0].isEmpty()) {
            ItemStack left = this.items[0];
            String name = !left.has(DataComponents.CUSTOM_NAME) && left.getHoverName().getString().equals(value) ? "" : value;
            PacketDistributor.sendToServer(InventoryAnvilAction.rename(this.source, name));
        }
    }

    public static void accept(InventoryAnvilState state) {
        if (active != null && state.source() == active.source) {
            active.update(state);
        }
    }

    private void update(InventoryAnvilState state) {
        if (!state.valid()) {
            FloatingScreens.close(this);
            return;
        }
        final boolean changed = !ItemStack.isSameItemSameComponents(this.items[0], state.left());
        this.items[0] = state.left();
        this.items[1] = state.right();
        this.items[2] = state.result();
        this.cost = state.cost();
        this.allowed = state.allowed();
        if (changed) {
            this.updating = true;
            this.name.setEditable(!state.left().isEmpty());
            this.name.setValue(state.left().isEmpty() ? "" : state.left().getHoverName().getString());
            this.setFocused(state.left().isEmpty() ? null : this.name);
            this.updating = false;
        }
        if (state.click()) {
            this.pending = false;
            if (this.creative && this.minecraft.player != null) {
                this.minecraft.player.containerMenu.setCarried(state.cursor());
            }
            if (this.closing) {
                FloatingScreens.close(this);
            }
        }
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int x, int y, float partialTick) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        graphics.setColor(FastColor.ARGB32.red(this.color) / 255f, FastColor.ARGB32.green(this.color) / 255f,
            FastColor.ARGB32.blue(this.color) / 255f, FastColor.ARGB32.alpha(this.color) / 255f);
        try {
            graphics.blit(this.base, 0, 0, 0, 0, WIDTH, HEIGHT, WIDTH, HEIGHT);
        } finally {
            graphics.setColor(1, 1, 1, 1);
            RenderSystem.disableBlend();
        }
        // 复用对应材质的锤子、箭头和槽框图案，底部留给费用。
        graphics.blit(this.overlay, 0, 0, 0, 0, WIDTH, 69, 256, 256);
        graphics.blit(this.items[0].isEmpty() ? SharedTextures.TEXT_FIELD_DISABLE : SharedTextures.TEXT_FIELD,
            59, 20, 0, 0, 110, 16, 110, 16);
        graphics.drawString(this.font, this.title, (WIDTH - this.font.width(this.title)) / 2, Constant.SCREEN_TITLE_Y, 0xFF404040, false);
    }

    @Override
    public void render(GuiGraphics graphics, int x, int y, float partialTick) {
        super.render(graphics, x, y, partialTick);
        this.hovered = slotAt(x, y);
        for (int i = 0; i < this.items.length; i++) {
            ItemStack stack = this.items[i];
            graphics.renderItem(stack, SLOT_X[i], SLOT_Y);
            graphics.renderItemDecorations(this.font, stack, SLOT_X[i], SLOT_Y);
            if (i == this.hovered) {
                graphics.fill(SLOT_X[i], SLOT_Y, SLOT_X[i] + 16, SLOT_Y + 16, 0x80FFFFFF);
                if (!stack.isEmpty() && this.minecraft.player != null && this.minecraft.player.containerMenu.getCarried().isEmpty()) {
                    graphics.renderTooltip(this.font, stack, x, y);
                }
            }
        }
        if (this.items[2].isEmpty() && (!this.items[0].isEmpty() || !this.items[1].isEmpty())) {
            graphics.blit(SharedTextures.ERROR_SPRITE, 103, 47, 0, 0, 16, 16, 16, 16);
        }
        if (!this.items[2].isEmpty() || this.cost >= 40) {
            Component text = this.items[2].isEmpty() ? Component.translatable("container.repair.expensive")
                : Component.translatable("container.repair.cost", this.cost);
            int left = WIDTH - this.font.width(text) - 8;
            graphics.fill(left - 3, 69, WIDTH - 5, 81, 0x85000000);
            graphics.drawString(this.font, text, left, 71, this.allowed ? 0xFF80FF20 : 0xFFFF6060);
        }
    }

    private static int slotAt(double x, double y) {
        for (int i = 0; i < SLOT_X.length; i++) {
            if (x >= SLOT_X[i] - 1 && x < SLOT_X[i] + 17 && y >= SLOT_Y - 1 && y < SLOT_Y + 17) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        int slot = slotAt(x, y);
        if (slot == -1) {
            if (!this.name.isMouseOver(x, y)) {
                this.setFocused(null);
            }
            return super.mouseClicked(x, y, button);
        }
        if (button == 0 || button == 1) {
            this.click(slot, button, hasShiftDown() ? ClickType.QUICK_MOVE : ClickType.PICKUP);
        } else if (this.minecraft.options.keyPickItem.isActiveAndMatches(InputConstants.Type.MOUSE.getOrCreate(button))) {
            this.click(slot, 2, ClickType.CLONE);
        }
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (this.name.isFocused() && this.name.canConsumeInput()) {
            return this.name.keyPressed(keyCode, scanCode, modifiers);
        }
        if (this.hovered >= 0) {
            var key = InputConstants.getKey(keyCode, scanCode);
            if (this.minecraft.options.keyDrop.isActiveAndMatches(key)) {
                this.click(this.hovered, hasControlDown() ? 1 : 0, ClickType.THROW);
                return true;
            }
            if (this.minecraft.options.keySwapOffhand.isActiveAndMatches(key)) {
                this.click(this.hovered, Inventory.SLOT_OFFHAND, ClickType.SWAP);
                return true;
            }
            for (int i = 0; i < Inventory.getSelectionSize(); i++) {
                if (this.minecraft.options.keyHotbarSlots[i].isActiveAndMatches(key)) {
                    this.click(this.hovered, i, ClickType.SWAP);
                    return true;
                }
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void click(int slot, int button, ClickType input) {
        if (this.pending || this.minecraft.player == null) {
            return;
        }
        this.pending = true;
        var cursor = this.creative ? this.minecraft.player.containerMenu.getCarried().copy() : ItemStack.EMPTY;
        PacketDistributor.sendToServer(new InventoryAnvilAction(this.source, slot, button, input, "", this.creative, cursor));
    }

    @Override
    public boolean acceptsShortcut(int button) {
        return (button == 0 || button == 1) && hasShiftDown();
    }

    @Override
    public void clickInventory(int slot, int button) {
        this.click(AnvilMenu.RESULT_SLOT + 1 + slot, button, ClickType.QUICK_MOVE);
    }

    @Override
    public boolean waitingForCursor() {
        return this.pending;
    }

    @Override
    public void onClose() {
        if (this.pending) {
            this.closing = true;
        } else {
            FloatingScreens.close(this);
        }
    }

    @Override
    public void removed() {
        active = null;
        InventoryWindows.release(this.source);
    }
}
