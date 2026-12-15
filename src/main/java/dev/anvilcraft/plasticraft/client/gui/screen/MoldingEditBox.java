package dev.anvilcraft.plasticraft.client.gui.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import org.joml.Vector2f;

/** 成型舱按逻辑尺寸排版，光标悬停和输入法定位需要在控件与窗口坐标之间换算。 */
public class MoldingEditBox extends EditBox {
    MoldingEditBox(Font font, int width, int height, Component narration) {
        super(font, width, height, narration);
    }

    @Override
    public void extractWidgetRenderState(GuiGraphicsExtractor graphics) {
        Vector2f start = graphics.pose().transformPosition(getX(), getY(), new Vector2f());
        Vector2f end = graphics.pose().transformPosition(getRight(), getBottom(), new Vector2f());
        int x = graphics.mouseX();
        int y = graphics.mouseY();
        this.isHovered = Minecraft.getInstance().getLastInputType().isMouse() && graphics.containsPointInScissor(x, y)
            && x >= start.x && x < end.x && y >= start.y && y < end.y;
        super.extractWidgetRenderState(graphics);
    }
}
