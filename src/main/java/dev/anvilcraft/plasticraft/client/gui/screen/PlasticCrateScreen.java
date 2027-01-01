package dev.anvilcraft.plasticraft.client.gui.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.client.gui.floating.FloatingScreens;
import dev.anvilcraft.plasticraft.client.renderer.PlasticPaletteTintManager;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.dubhe.anvilcraft.client.gui.screen.CategorySettingsScreen;
import dev.dubhe.anvilcraft.client.gui.screen.StorageScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.world.item.DyeColor;
import org.jspecify.annotations.Nullable;

/** 塑料板条箱共用仓储背景，仅在分类栏底板露出的区域显示制品材质。 */
public class PlasticCrateScreen extends StorageScreen {
    private static final int PANEL_ALPHA = 0x73;
    private static final ResourceLocation PANEL = AnvilcraftPlasticraft.of("textures/gui/background/inventory_crate.png");
    private static final ResourceLocation CRAFTING_FLIPPED = ScreenMode.CRAFTING.getBackground(true);
    private final @Nullable PlasticMaterial material;
    private final DyeColor dye;
    private final ResourceLocation pattern;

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
            client.player.containerMenu = screen.getMenu();
            client.setScreen(screen);
        }
    }

    public void drawPanel(GuiGraphics graphics, ResourceLocation background, boolean flipped) {
        boolean crafting = background.equals(flipped ? CRAFTING_FLIPPED : ScreenMode.CRAFTING.getBackground(false));
        int category = flipped ? 194 : 0;
        int storage = flipped ? 0 : 106;
        if (this instanceof InventoryCrateScreen) {
            graphics.blit(PANEL, this.leftPos + storage, this.topPos, 0, 0, 194, 222, 194, 222);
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
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        graphics.setColor(FastColor.ARGB32.red(color) / 255f, FastColor.ARGB32.green(color) / 255f,
            FastColor.ARGB32.blue(color) / 255f, FastColor.ARGB32.alpha(color) / 255f);
        try {
            graphics.blit(this.pattern, this.leftPos + category, this.topPos, 0, crafting ? 222 : 0, 106, 222, 106, 444);
        } finally {
            graphics.setColor(1, 1, 1, 1);
            RenderSystem.disableBlend();
        }
    }

    // 仓储底色与控件共用一张贴图，只截取外框和控件才能让间隙透出界面后方的内容。
    private void drawControls(GuiGraphics graphics, ResourceLocation background, int x, boolean crafting) {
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

    private void drawSection(GuiGraphics graphics, ResourceLocation background, int x, int y, int width, int height) {
        graphics.blit(background, this.leftPos + x, this.topPos + y, x, y, width, height, 512, 256);
    }

    public void openCategories(Button button) {
        var categories = new Categories(this);
        if (this instanceof InventoryCrateScreen) {
            var anchor = new FloatingScreens.Anchor("categories",
                () -> new ScreenRectangle(button.getX() + button.getWidth() / 2 - 9, button.getY() + 1, 18, 18));
            FloatingScreens.open(this, categories, this.width, this.height, anchor, categories::onClose);
        } else {
            this.getMinecraft().setScreen(categories);
        }
    }

    /** 退出分类编辑后保留箱体的材质，随身模式还需保留父窗口与指针。 */
    public static final class Categories extends CategorySettingsScreen {
        private final PlasticCrateScreen crate;

        private Categories(PlasticCrateScreen crate) {
            super(crate.getSourcePos(), crate.getTitle());
            this.crate = crate;
        }

        public void finish() {
            if (this.crate instanceof InventoryCrateScreen) {
                FloatingScreens.close(this);
                this.crate.rebuildWidgets();
            } else {
                PlasticCrateScreen.open(this.crate.getSourcePos(), this.crate.getTitle(), this.crate.material, this.crate.dye);
            }
        }
    }

    @Override
    public void onClose() {
        super.onClose();
        InventoryWindows.release(this.getSourcePos().asLong());
    }
}
