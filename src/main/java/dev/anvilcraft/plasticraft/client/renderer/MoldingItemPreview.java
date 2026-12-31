package dev.anvilcraft.plasticraft.client.renderer;

import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.dubhe.anvilcraft.client.gui.tooltip.StructurePreviewPlacement;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import org.jspecify.annotations.Nullable;

/** 与结构磁盘共用对侧定位，在悬停物品时预览压印图案或成型蓝图。 */
@EventBusSubscriber(modid = AnvilcraftPlasticraft.MOD_ID, value = Dist.CLIENT)
public final class MoldingItemPreview {
    private static final int PREFERRED_SIZE = 80;

    private MoldingItemPreview() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void render(RenderTooltipEvent.Pre event) {
        var stack = event.getItemStack();
        var pattern = ImprintPatternPreview.pattern(stack);
        var level = Minecraft.getInstance().level;
        var model = pattern == null && level != null ? MoldingBlueprintDiskPreviewRenderer.preview(stack) : null;
        if (pattern == null && model == null) {
            return;
        }
        var placement = oppositeTooltip(event);
        if (placement == null) {
            return;
        }
        var graphics = event.getGraphics();
        int x = placement.x();
        int y = placement.y();
        int size = placement.size();
        graphics.nextStratum();
        graphics.fill(x - 2, y - 2, x + size + 2, y + size + 2, 0xF0100010);
        graphics.outline(x - 2, y - 2, size + 4, size + 4, 0x505000FF);
        if (pattern != null) {
            ImprintPatternPreview.render(graphics, pattern, x, y, size);
        } else if (model != null && level != null) {
            MoldingBlueprintDiskPreviewRenderer.renderModel(graphics, model, placement, level.getGameTime());
        }
    }

    static @Nullable StructurePreviewPlacement oppositeTooltip(RenderTooltipEvent.Pre event) {
        var font = event.getFont();
        int width = 0;
        int height = event.getComponents().size() == 1 ? -2 : 0;
        for (var line : event.getComponents()) {
            width = Math.max(width, line.getWidth(font));
            height += line.getHeight(font);
        }
        var position = event.getTooltipPositioner().positionTooltip(event.getScreenWidth(), event.getScreenHeight(),
            event.getX(), event.getY(), width, height);
        return StructurePreviewPlacement.opposite(event.getScreenWidth(), event.getScreenHeight(),
            event.getX(), position.x(), position.y(), width, PREFERRED_SIZE);
    }
}
