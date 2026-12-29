package dev.anvilcraft.plasticraft.client.gui.screen;

import dev.anvilcraft.plasticraft.inventory.PlasticMoldingChamberMenu;
import dev.anvilcraft.plasticraft.molding.machine.MoldingFormingMode;
import dev.anvilcraft.plasticraft.molding.machine.MoldingProductionMode;
import dev.anvilcraft.plasticraft.molding.machine.MoldingResourceFilter;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

final class MoldingResourceFilterMenu {
    private static final String PREFIX = "screen.anvilcraftplasticraft.molding.resource_filter.";
    private static final int ROW_HEIGHT = 19;
    private static final int PADDING = 3;
    private final List<Row> rows = new ArrayList<>();
    private final MoldingFormingMode formingMode;
    private final MoldingProductionMode productionMode;
    private final int menuX;
    private final int menuY;
    private final int width;
    private final int height;

    MoldingResourceFilterMenu(PlasticMoldingChamberMenu menu, Font font, int slotX, int slotY) {
        this.formingMode = menu.formingMode();
        this.productionMode = menu.productionMode();
        for (MoldingResourceFilter filter : MoldingResourceFilter.values()) {
            if (filter.selectable(this.formingMode) && filter != MoldingResourceFilter.NONE) {
                this.rows.add(new Row(filter));
            }
        }
        this.rows.add(new Row(MoldingResourceFilter.NONE));
        int contentWidth = 0;
        for (Row row : this.rows) {
            contentWidth = Math.max(contentWidth, Math.max(26 + font.width(row.name), 6 + font.width(row.hint)));
        }
        this.width = Math.min(PlasticMoldingChamberScreen.LOGICAL_WIDTH - 4, contentWidth + PADDING * 2);
        this.height = PADDING * 2 + this.rows.size() * ROW_HEIGHT + font.lineHeight + 5;
        this.menuX = Math.clamp(slotX + 20, 2, PlasticMoldingChamberScreen.LOGICAL_WIDTH - this.width - 2);
        this.menuY = Math.clamp(slotY + 16 - this.height, 2, PlasticMoldingChamberScreen.LOGICAL_HEIGHT - this.height - 2);
    }

    boolean available(PlasticMoldingChamberMenu menu) {
        return menu.writable() && menu.formingMode() == this.formingMode && menu.productionMode() == this.productionMode;
    }

    boolean contains(double mouseX, double mouseY) {
        return mouseX >= this.menuX && mouseX < this.menuX + this.width && mouseY >= this.menuY && mouseY < this.menuY + this.height;
    }

    @Nullable MoldingResourceFilter filterAt(double mouseX, double mouseY) {
        int row = (int) Math.floor((mouseY - this.menuY - PADDING) / ROW_HEIGHT);
        if (mouseX < this.menuX + PADDING || mouseX >= this.menuX + this.width - PADDING || row < 0 || row >= this.rows.size()) {
            return null;
        }
        return this.rows.get(row).filter;
    }

    void render(GuiGraphics graphics, Font font, int left, int top, double mouseX, double mouseY, MoldingResourceFilter selected) {
        int panelX = left + this.menuX;
        int panelY = top + this.menuY;
        int right = panelX + this.width;
        int bottom = panelY + this.height;

        graphics.fill(panelX, panelY, right, bottom, 0xFF20242C);
        graphics.renderOutline(panelX, panelY, this.width, this.height, 0xFF8F7AA8);
        graphics.renderOutline(panelX + 1, panelY + 1, this.width - 2, this.height - 2, 0xFF464655);
        MoldingResourceFilter hovered = this.filterAt(mouseX - left, mouseY - top);
        int rowY = panelY + PADDING;
        for (Row row : this.rows) {
            if (row.filter == hovered) {
                graphics.fill(panelX + PADDING, rowY, right - PADDING, rowY + ROW_HEIGHT, 0xFF4C395B);
            }
            if (row.filter == selected) {
                graphics.renderOutline(panelX + PADDING, rowY, this.width - PADDING * 2, ROW_HEIGHT, 0xFFBA9CD2);
            }
            if (!row.icon.isEmpty()) {
                graphics.renderFakeItem(row.icon, panelX + 6, rowY + 1);
            }
            drawText(graphics, font, row.name, panelX + 25, rowY + 5, this.width - 31, 0xFFF4EFF9);
            if (row.filter == (hovered == null ? selected : hovered)) {
                drawText(graphics, font, row.hint, panelX + 6, bottom - font.lineHeight - 4, this.width - 12, 0xFFD8C5E7);
            }
            rowY += ROW_HEIGHT;
        }
        graphics.fill(panelX + PADDING, rowY + 1, right - PADDING, rowY + 2, 0xFF565361);
    }

    private static void drawText(GuiGraphics graphics, Font font, Component text, int x, int y, int maxWidth, int color) {
        float scale = Math.min(1f, (float) maxWidth / Math.max(1, font.width(text)));
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(scale, scale, 1);
        graphics.drawString(font, text, 0, 0, color, false);
        graphics.pose().popPose();
    }

    private record Row(MoldingResourceFilter filter, ItemStack icon, Component name, Component hint) {
        private Row(MoldingResourceFilter filter) {
            this(filter, filter.displayStack());
        }

        private Row(MoldingResourceFilter filter, ItemStack icon) {
            this(filter, icon, switch (filter) {
                case NONE -> Component.translatable(PREFIX + "clear");
                case PLASTIC_MELT -> Component.translatable(PREFIX + "plastic_melt.name");
                default -> icon.getHoverName();
            }, Component.translatable(PREFIX + filter.getSerializedName()));
        }
    }
}
