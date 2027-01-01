package dev.anvilcraft.plasticraft.client.gui.screen;

import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.client.gui.floating.FloatingScreens;
import dev.anvilcraft.plasticraft.client.renderer.PlasticPaletteTintManager;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.dubhe.anvilcraft.client.gui.screen.CategorySettingsScreen;
import dev.dubhe.anvilcraft.client.gui.screen.StorageScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.DyeColor;
import org.jspecify.annotations.Nullable;

/** 塑料板条箱共用仓储背景，仅在分类栏底板露出的区域显示制品材质。 */
public class PlasticCrateScreen extends StorageScreen {
    private static final int PANEL_ALPHA = 0x73;
    private static final Identifier PANEL = AnvilcraftPlasticraft.of("textures/gui/background/inventory_crate.png");
    private final @Nullable PlasticMaterial material;
    private final DyeColor dye;
    private final Identifier pattern;

    PlasticCrateScreen(BlockPos source, Component title, @Nullable PlasticMaterial material, DyeColor dye) {
        super(source, title);
        this.material = material;
        this.dye = dye;
        String key = material == null ? "hardened_resin" : material.key();
        this.pattern = AnvilcraftPlasticraft.of("textures/gui/background/" + key + "_crate.png");
    }

    public static void open(BlockPos source, Component title, @Nullable PlasticMaterial material, DyeColor dye) {
        var client = Minecraft.getInstance();
        if (client.player != null) {
            var screen = new PlasticCrateScreen(source, title, material, dye);
            client.setScreenAndShow(screen);
        }
    }

    @Override
    public void onClose() {
        super.onClose();
        InventoryWindows.release(this.getMenu().getSourcePos().asLong());
    }

    public void drawPanel(GuiGraphicsExtractor graphics, Identifier background, boolean flipped, boolean crafting) {
        int category = flipped ? 194 : 0;
        int storage = flipped ? 0 : 106;
        if (this instanceof InventoryCrateScreen) {
            graphics.blit(RenderPipelines.GUI_TEXTURED, PANEL, this.leftPos + storage, this.topPos, 0, 0, 194, 222, 194, 222);
        } else {
            this.drawSection(graphics, background, storage, 0, 194, 222);
        }
        int color = this.material == null ? -1 : PlasticPaletteTintManager.INSTANCE.tint(this.material, this.dye);
        if (this.material != null && this.material.isTransparent()) {
            this.drawControls(graphics, background, category, crafting);
            // 两张纹理自带不同的 alpha，按各自的原值折算，使合成后的不透明度与铁砧底板一致。
            int textureAlpha = this.material == PlasticMaterial.CLEAR ? 158 : 235;
            int alpha = Math.round(255f * PANEL_ALPHA / textureAlpha);
            color = (alpha << 24) | (color & 0xFFFFFF);
        } else {
            this.drawSection(graphics, background, category, 0, 106, 222);
        }
        graphics.blit(RenderPipelines.GUI_TEXTURED, this.pattern, this.leftPos + category, this.topPos,
            0, crafting ? 222 : 0, 106, 222, 106, 444, color);
    }

    // 仓储底色与控件共用一张贴图，只截取外框和控件才能让间隙透出界面后方的内容。
    private void drawControls(GuiGraphicsExtractor graphics, Identifier background, int x, boolean crafting) {
        this.drawSection(graphics, background, x, 0, 106, 1);
        this.drawSection(graphics, background, x, 221, 106, 1);
        this.drawSection(graphics, background, x, 1, 1, 220);
        this.drawSection(graphics, background, x + 105, 1, 1, 220);
        this.drawSection(graphics, background, x + 2, 2, 102, 20);
        for (int button = 0; button < 4; button++) {
            this.drawSection(graphics, background, x + 2 + button * 26, 23, 24, 20);
        }
        this.drawSection(graphics, background, x + 2, 44, 102, 173);
        if (crafting) {
            this.drawSection(graphics, background, x + 2, 217, 1, 2);
            this.drawSection(graphics, background, x + 103, 217, 1, 2);
            this.drawSection(graphics, background, x + 2, 219, 102, 1);
        }
    }

    private void drawSection(GuiGraphicsExtractor graphics, Identifier background, int x, int y, int width, int height) {
        graphics.blit(RenderPipelines.GUI_TEXTURED, background, this.leftPos + x, this.topPos + y, x, y, width, height, 512, 256);
    }

    public void openCategories(Button button) {
        var categories = new Categories(this);
        if (this instanceof InventoryCrateScreen) {
            var anchor = new FloatingScreens.Anchor("categories",
                () -> new ScreenRectangle(button.getX() + button.getWidth() / 2 - 9, button.getY() + 1, 18, 18));
            FloatingScreens.open(this, categories, this.width, this.height, anchor, categories::onClose);
        } else {
            this.minecraft.setScreenAndShow(categories);
        }
    }

    /** 退出分类编辑后保留箱体的材质，随身模式还需保留父窗口与指针。 */
    public static final class Categories extends CategorySettingsScreen {
        private final PlasticCrateScreen crate;

        private Categories(PlasticCrateScreen crate) {
            super(crate.getMenu().getSourcePos(), crate.getTitle());
            this.crate = crate;
        }

        public void finish() {
            if (this.crate instanceof InventoryCrateScreen) {
                FloatingScreens.close(this);
                this.crate.rebuildWidgets();
            } else {
                PlasticCrateScreen.open(this.crate.getMenu().getSourcePos(), this.crate.getTitle(), this.crate.material, this.crate.dye);
            }
        }
    }
}
