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

/** 塑料板条箱共用仓储背景，仅在分类栏底板露出的区域显示制品材质。 */
public class PlasticCrateScreen extends StorageScreen {
    private static final Identifier PANEL = AnvilcraftPlasticraft.of("textures/gui/background/inventory_crate.png");
    private final PlasticMaterial material;
    private final DyeColor dye;
    private final Identifier pattern;

    PlasticCrateScreen(BlockPos source, Component title, PlasticMaterial material, DyeColor dye) {
        super(source, title);
        this.material = material;
        this.dye = dye;
        this.pattern = AnvilcraftPlasticraft.of("textures/gui/background/" + material.key() + "_crate.png");
    }

    public static void open(BlockPos source, Component title, PlasticMaterial material, DyeColor dye) {
        var client = Minecraft.getInstance();
        if (client.player != null) {
            var screen = new PlasticCrateScreen(source, title, material, dye);
            client.setScreenAndShow(screen);
        }
    }

    public void drawPanel(GuiGraphicsExtractor graphics, Identifier background, boolean flipped, boolean crafting) {
        int category = flipped ? 194 : 0;
        if (this instanceof InventoryCrateScreen) {
            graphics.blit(RenderPipelines.GUI_TEXTURED, background, this.leftPos + category, this.topPos, category, 0, 106, 222, 512, 256);
            graphics.blit(RenderPipelines.GUI_TEXTURED, PANEL, this.leftPos + (flipped ? 0 : 106), this.topPos, 0, 0, 194, 222, 194, 222);
        } else {
            graphics.blit(RenderPipelines.GUI_TEXTURED, background, this.leftPos, this.topPos, 0, 0, 300, 222, 512, 256);
        }
        int color = PlasticPaletteTintManager.INSTANCE.tint(this.material, this.dye);
        graphics.blit(RenderPipelines.GUI_TEXTURED, this.pattern, this.leftPos + category, this.topPos, 0, crafting ? 222 : 0, 106, 222, 106, 444, color);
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
