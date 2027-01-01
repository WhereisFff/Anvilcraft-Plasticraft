package dev.anvilcraft.plasticraft.client.gui.screen;

import dev.anvilcraft.plasticraft.client.gui.floating.FloatingScreens;
import dev.anvilcraft.plasticraft.inventory.PlasticChuteMenu;
import dev.anvilcraft.plasticraft.molding.product.ChuteMode;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import dev.dubhe.anvilcraft.client.gui.component.TexturedButton;
import dev.dubhe.anvilcraft.client.gui.component.category.CategoryButton;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** 以每个局部开口的投影为连线起点，按钮顺序不受浮窗布局影响。 */
final class ChutePortsScreen extends InventoryModelScreen {
    private static final int PAGE_SIZE = 12;
    private final PlasticChuteScreen parent;
    private List<ChuteMode> modes;
    private int page;

    static void open(PlasticChuteScreen parent, FloatingScreens.Anchor anchor) {
        var menu = parent.getMenu();
        var data = MoldedPlasticData.get(menu.stack()).orElse(null);
        if (data == null || !menu.magnetic() || menu.ports().size() < 2) {
            return;
        }
        var preview = new ChutePortsScreen(parent, data);
        if (FloatingScreens.open(parent, preview, WIDTH, HEIGHT, anchor)) {
            preview.showPage(0);
        }
    }

    private ChutePortsScreen(PlasticChuteScreen parent, MoldedPlasticData data) {
        super(parent.getMenu().stack(), data, parent.getMenu().orientation());
        this.parent = parent;
        this.modes = List.of();
        this.updateModes();
    }

    private void updateModes() {
        var current = this.parent.getMenu().modes();
        if (!this.modes.isEmpty() && current.size() != this.modes.size()) {
            FloatingScreens.close(this);
            return;
        }
        if (!this.modes.equals(current)) {
            this.modes = current;
            this.product.chute().inventory().setModes(current);
        }
    }

    private void showPage(int page) {
        this.page = page;
        var ports = this.parent.getMenu().ports();
        int end = Math.min(ports.size(), (page + 1) * PAGE_SIZE);
        var next = new ArrayList<FloatingScreens.Panel>();
        for (int index = page * PAGE_SIZE; index < end; index++) {
            var area = this.project(ports.get(index).center());
            next.add(new FloatingScreens.Panel(new PortButton(index), 88, 22, area, index));
        }
        this.setPanels(next, ports.size() > PAGE_SIZE ? 135 : 150);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        this.updateModes();
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        if (this.modes.size() > PAGE_SIZE) {
            String pages = "< " + (this.page + 1) + " / " + Math.ceilDiv(this.modes.size(), PAGE_SIZE) + " >";
            graphics.fill(44, 135, 120, 149, 0xC0303030);
            graphics.centeredText(this.font, pages, WIDTH / 2, 138, 0xFFFFFFFF);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (this.modes.size() > PAGE_SIZE && event.y() >= 135 && event.y() < 149 && event.x() >= 44 && event.x() < 120) {
            int pages = Math.ceilDiv(this.modes.size(), PAGE_SIZE);
            this.showPage(Math.floorMod(this.page + (event.x() < WIDTH / 2 ? -1 : 1), pages));
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    private final class PortButton extends Screen {
        private final int index;
        private TexturedButton button;

        private PortButton(int index) {
            super(Component.translatable("screen.anvilcraftplasticraft.chute.ports"));
            this.index = index;
        }

        @Override
        protected void init() {
            this.button = this.addRenderableWidget(new TexturedButton(1, 1, 86, 20, CategoryButton.BACKGROUND, 20, 86, 80,
                ignored -> parent.button(PlasticChuteMenu.FIRST_PORT + this.index), this.getTitle()) {
                @Override
                protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
                    super.extractContents(graphics, mouseX, mouseY, partialTick);
                    var label = this.getMessage();
                    graphics.text(font, label, this.getX() + (this.width - font.width(label)) / 2,
                        this.getY() + 5, this.active ? 0xFF383838 : 0xFF747474, false);
                }
            });
        }

        @Override
        public Component getTitle() {
            ChuteMode mode = modes.get(this.index);
            int color = mode == ChuteMode.INPUT ? 0x24496B : 0x792E2B;
            return Component.literal((this.index + 1) + " ")
                .append(Component.translatable("screen.anvilcraftplasticraft.chute." + mode.getSerializedName()).withColor(color));
        }

        @Override
        public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
            this.button.active = parent.getMenu().magnetic() && !parent.waitingForCursor();
            this.button.setMessage(this.getTitle());
        }
    }
}
