package dev.anvilcraft.plasticraft.client.gui.screen;

import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.client.gui.floating.FloatingScreens;
import dev.anvilcraft.plasticraft.mixin.StorageScreenAccessor;
import dev.anvilcraft.plasticraft.network.InventoryCrateCursor;
import dev.dubhe.anvilcraft.client.gui.component.category.CategoryList;
import dev.dubhe.anvilcraft.client.gui.screen.CategorySettingsScreen;
import dev.dubhe.anvilcraft.client.gui.screen.StorageScreen;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/** 复用本体仓储的搜索、排序、合成和存取操作，物品栏与鼠标物品由下层界面绘制。 */
public final class InventoryCrateScreen extends StorageScreen implements FloatingScreens.SharedCursor {
    private static final Identifier PANEL = AnvilcraftPlasticraft.of("textures/gui/background/inventory_crate.png");
    public static final int ROWS = 11;
    private final BlockPos source;
    private final boolean creativeInventory;
    private ItemStack lastCursor = ItemStack.EMPTY;
    private boolean closing;

    InventoryCrateScreen(BlockPos source, Component title) {
        super(source, title);
        this.source = source;
        this.creativeInventory = this.minecraft.screen instanceof CreativeModeInventoryScreen;
    }

    public void openCategories(Button button) {
        var categories = new Categories(this);
        FloatingScreens.open(this, categories, this.width, this.height,
            () -> new ScreenRectangle(button.getX() + button.getWidth() / 2 - 9, button.getY() + 1, 18, 18), categories::onClose);
    }

    public void drawPanel(GuiGraphicsExtractor graphics, Identifier background, boolean flipped) {
        int categoryX = flipped ? 194 : 0;
        graphics.blit(RenderPipelines.GUI_TEXTURED, background, categoryX, 0, categoryX, 0, 106, 222, 512, 256);
        graphics.blit(RenderPipelines.GUI_TEXTURED, PANEL, flipped ? 0 : 106, 0, 0, 0, 194, 222, 194, 222);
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
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (this.closing) {
            return true;
        }
        this.syncCreativeCursor();
        // 分类列表占满整栏，只有按钮和滚动条会实际处理点击，空白行也可以拖窗。
        if (event.button() == 0 && this.getChildAt(event.x(), event.y()).orElse(null) instanceof CategoryList categories) {
            boolean handled = categories.mouseClicked(event, doubleClick);
            this.setFocused(handled ? categories : null);
            this.setDragging(handled);
            return handled;
        }
        return super.mouseClicked(event, doubleClick);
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
    public void extractCarriedItem(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        // 外层菜单在所有浮窗之上按原始比例绘制一次指针物品。
    }

    @Override
    public boolean waitingForCursor() {
        return ((StorageScreenAccessor) (Object) this).plasticraft$interactionPending();
    }

    @Override
    public void onClose() {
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

    /** 分类编辑器的确认和取消都回到原浮窗，保留其位置与比例。 */
    public static final class Categories extends CategorySettingsScreen {
        private final InventoryCrateScreen crate;

        private Categories(InventoryCrateScreen crate) {
            super(crate.source, crate.getTitle());
            this.crate = crate;
        }

        public void finish() {
            FloatingScreens.close(this);
            this.crate.rebuildWidgets();
        }
    }
}
