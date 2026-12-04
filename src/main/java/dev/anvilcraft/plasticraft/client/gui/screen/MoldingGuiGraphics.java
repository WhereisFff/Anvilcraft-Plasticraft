package dev.anvilcraft.plasticraft.client.gui.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.neoforged.neoforge.client.GlStateBackup;
import org.joml.Matrix4fc;
import org.joml.Vector3f;

final class MoldingGuiGraphics {
    private MoldingGuiGraphics() {
    }

    static void enableScissor(GuiGraphics graphics, int left, int top, int right, int bottom) {
        var bounds = scissorBounds(graphics.pose().last().pose(), left, top, right, bottom);
        graphics.enableScissor(bounds.left(), bounds.top(), bounds.right(), bounds.bottom());
    }

    static ScreenRectangle scissorBounds(Matrix4fc pose, int left, int top, int right, int bottom) {
        var min = new Vector3f();
        var max = new Vector3f();
        pose.transformAab(left, top, 0, right, bottom, 0, min, max);
        int x = (int) Math.floor(min.x);
        int y = (int) Math.floor(min.y);
        return new ScreenRectangle(x, y, (int) Math.ceil(max.x) - x, (int) Math.ceil(max.y) - y);
    }

    static void withAlphaBlend(Runnable draw) {
        var state = new GlStateBackup();
        RenderSystem.backupGlState(state);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        try {
            draw.run();
        } finally {
            RenderSystem.restoreGlState(state);
        }
    }
}
