package dev.anvilcraft.plasticraft.client.renderer;

import dev.anvilcraft.plasticraft.init.PlasticraftDataComponents;
import dev.anvilcraft.plasticraft.item.ImprintedSheetItem;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPattern;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** 两种印品按物品栈中的原始像素和透明度显示，共用磁盘预览的边框。 */
final class ImprintPatternPreview {
    private ImprintPatternPreview() {
    }

    static @Nullable ImprintPattern pattern(ItemStack stack) {
        if (!(stack.getItem() instanceof ImprintedSheetItem)) {
            return null;
        }
        ImprintPattern pattern = stack.get(PlasticraftDataComponents.IMPRINT_PATTERN.get());
        return pattern == null || pattern.meltCost() == 0 ? null : pattern;
    }

    static void render(GuiGraphics graphics, ImprintPattern pattern, int x, int y, int size) {
        if (size <= 0) {
            return;
        }
        int inner = size - 2 * Math.min(4, size / 8);
        float scale = (float) inner / Math.max(pattern.width(), pattern.height());
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(x + (size - pattern.width() * scale) / 2, y + (size - pattern.height() * scale) / 2, 0);
        pose.scale(scale, scale, 1);
        for (int row = 0; row < pattern.height(); row++) {
            for (int column = 0; column < pattern.width();) {
                int start = column++;
                int color = pattern.argb(start, row);
                while (column < pattern.width() && pattern.argb(column, row) == color) {
                    column++;
                }
                if ((color >>> 24) != 0) {
                    graphics.fill(start, row, column, row + 1, color);
                }
            }
        }
        pose.popPose();
    }
}
