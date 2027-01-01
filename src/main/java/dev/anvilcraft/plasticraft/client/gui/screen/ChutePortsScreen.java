package dev.anvilcraft.plasticraft.client.gui.screen;

import dev.anvilcraft.plasticraft.client.gui.floating.FloatingScreens;
import dev.anvilcraft.plasticraft.inventory.PlasticChuteMenu;
import dev.anvilcraft.plasticraft.molding.product.ChuteMode;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import dev.dubhe.anvilcraft.client.gui.component.TexturedButton;
import dev.dubhe.anvilcraft.client.gui.component.category.CategoryButton;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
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
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.updateModes();
        super.render(graphics, mouseX, mouseY, partialTick);
        if (this.modes.size() > PAGE_SIZE) {
            String pages = "< " + (this.page + 1) + " / " + Math.ceilDiv(this.modes.size(), PAGE_SIZE) + " >";
            graphics.fill(44, 135, 120, 149, 0xC0303030);
            graphics.drawCenteredString(this.font, pages, WIDTH / 2, 138, 0xFFFFFFFF);
        }
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (this.modes.size() > PAGE_SIZE && y >= 135 && y < 149 && x >= 44 && x < 120) {
            int pages = Math.ceilDiv(this.modes.size(), PAGE_SIZE);
            this.showPage(Math.floorMod(this.page + (x < WIDTH / 2 ? -1 : 1), pages));
            return true;
        }
        return super.mouseClicked(x, y, button);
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
            this.button = this.addRenderableWidget(new TexturedButton(1, 1, 86, 20, CategoryButton.NORMAL, 20, 86, 80,
                ignored -> parent.button(PlasticChuteMenu.FIRST_PORT + this.index)));
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            super.render(graphics, mouseX, mouseY, partialTick);
            var label = this.getTitle();
            graphics.drawString(this.font, label, this.button.getX() + (this.button.getWidth() - this.font.width(label)) / 2,
                this.button.getY() + 5, this.button.active ? 0xFF383838 : 0xFF747474, false);
        }

        @Override
        public Component getTitle() {
            ChuteMode mode = modes.get(this.index);
            int color = mode == ChuteMode.INPUT ? 0x24496B : 0x792E2B;
            return Component.literal((this.index + 1) + " ")
                .append(Component.translatable("screen.anvilcraftplasticraft.chute." + mode.getSerializedName()).withColor(color));
        }

        @Override
        public void renderBackground(GuiGraphics graphics, int x, int y, float partialTick) {
            this.button.active = parent.getMenu().magnetic() && !parent.waitingForCursor();
        }
    }
}
