package dev.anvilcraft.plasticraft.client.gui.floating;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;

record WindowLink(WindowBounds.Link link) {
    static void draw(GuiGraphics graphics, WindowBounds.Link link, @Nullable WindowBounds item) {
        if (item == null || !link.crosses(item)) {
            new WindowLink(link).drawStrip(graphics);
            return;
        }
        // 拖动预览或单个设置窗后，第二层连线也可能经过第一层的来源物品。
        int left = (int) Math.floor(item.x()) - 1;
        int top = (int) Math.floor(item.y()) - 1;
        final int right = (int) Math.ceil(item.x() + item.width() * item.scale()) + 1;
        int bottom = (int) Math.ceil(item.y() + item.height() * item.scale()) + 1;
        clip(graphics, link, 0, 0, graphics.guiWidth(), top);
        clip(graphics, link, 0, bottom, graphics.guiWidth(), graphics.guiHeight());
        clip(graphics, link, 0, top, left, bottom);
        clip(graphics, link, right, top, graphics.guiWidth(), bottom);
    }

    private static void clip(GuiGraphics graphics, WindowBounds.Link link, int x, int y, int right, int bottom) {
        if (right > x && bottom > y) {
            graphics.flush();
            graphics.enableScissor(x, y, right, bottom);
            try {
                new WindowLink(link).drawStrip(graphics);
                graphics.flush();
            } finally {
                graphics.disableScissor();
            }
        }
    }

    private void drawStrip(GuiGraphics graphics) {
        Matrix4f pose = graphics.pose().last().pose();
        VertexConsumer buffer = graphics.bufferSource().getBuffer(RenderType.gui());
        // 线宽内若包含矩形顶点，在该顶点换边，避免穿过透明窗口的角。
        double a = this.link.from().cornerOffset(this.link.ux(), this.link.uy());
        double b = -this.link.to().cornerOffset(this.link.ux(), this.link.uy());
        double first = Math.clamp(Math.min(a, b), -1, 1);
        double last = Math.clamp(Math.max(a, b), -1, 1);
        this.strip(buffer, pose, -1, first);
        this.strip(buffer, pose, first, last);
        this.strip(buffer, pose, last, 1);
    }

    private void strip(VertexConsumer buffer, Matrix4f pose, double left, double right) {
        if (left >= right) {
            return;
        }
        var a = this.link.segment(left);
        var b = this.link.segment(right);
        buffer.addVertex(pose, (float) a.x0(), (float) a.y0(), 0).setColor(0xFFFFFFFF);
        buffer.addVertex(pose, (float) b.x0(), (float) b.y0(), 0).setColor(0xFFFFFFFF);
        buffer.addVertex(pose, (float) b.x1(), (float) b.y1(), 0).setColor(0xFFFFFFFF);
        buffer.addVertex(pose, (float) a.x1(), (float) a.y1(), 0).setColor(0xFFFFFFFF);
    }
}
