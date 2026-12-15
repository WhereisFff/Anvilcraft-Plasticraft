package dev.anvilcraft.plasticraft.client.gui.floating;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Objects;

/** 连线和来源框共用图形缓冲，只在任一端移动后重新计算端点。 */
final class WindowLink {
    private final WindowBounds source;
    private final WindowBounds bounds;
    private final @Nullable WindowBounds item;
    private final boolean point;
    private final boolean clip;
    private final WindowBounds.Segment[] edges;

    WindowLink(WindowBounds source, WindowBounds bounds, @Nullable WindowBounds item, boolean point) {
        this.source = source;
        this.bounds = bounds;
        this.item = item;
        this.point = point;
        int size = this.radius() * 2;
        var start = point ? source.centered(size, size) : source;
        var line = start.linkTo(point ? bounds.facing(start.centerX(), start.centerY()) : bounds);
        if (point && line != null && item != null && line.crosses(item)) {
            var other = start.linkTo(bounds.facing(start.centerX(), bounds.centerY()));
            if (other != null && !other.crosses(item)) {
                line = other;
            }
        }
        this.clip = line != null && item != null && line.crosses(item);
        this.edges = line == null ? new WindowBounds.Segment[0] : segments(line);
    }

    boolean matches(WindowBounds source, WindowBounds bounds, @Nullable WindowBounds item) {
        return this.source.equals(source) && this.bounds.equals(bounds) && Objects.equals(this.item, item);
    }

    private int radius() {
        return this.source.scale() < 0.7 ? 2 : 3;
    }

    private static WindowBounds.Segment[] segments(WindowBounds.Link line) {
        // 线宽内若包含矩形顶点，在该顶点换边，避免穿过透明窗口的角。
        double a = line.from().cornerOffset(line.ux(), line.uy());
        double b = -line.to().cornerOffset(line.ux(), line.uy());
        double first = Math.clamp(Math.min(a, b), -1, 1);
        double last = Math.clamp(Math.max(a, b), -1, 1);
        var edges = new ArrayList<WindowBounds.Segment>(4);
        edges.add(line.segment(-1));
        if (first > -1 && first < 1) {
            edges.add(line.segment(first));
        }
        if (last > first && last < 1) {
            edges.add(line.segment(last));
        }
        edges.add(line.segment(1));
        return edges.toArray(WindowBounds.Segment[]::new);
    }

    void draw(GuiGraphics graphics, int alpha) {
        int color = alpha | 0xFFFFFF;
        if (this.clip && this.item != null) {
            // 第二层连线经过来源物品时，保留物品框内部的原始画面。
            int left = (int) Math.floor(this.item.x()) - 1;
            int top = (int) Math.floor(this.item.y()) - 1;
            int right = (int) Math.ceil(this.item.x() + this.item.width() * this.item.scale()) + 1;
            int bottom = (int) Math.ceil(this.item.y() + this.item.height() * this.item.scale()) + 1;
            graphics.flush();
            this.clip(graphics, color, 0, 0, graphics.guiWidth(), top);
            this.clip(graphics, color, 0, bottom, graphics.guiWidth(), graphics.guiHeight());
            this.clip(graphics, color, 0, top, left, bottom);
            this.clip(graphics, color, right, top, graphics.guiWidth(), bottom);
        } else if (this.edges.length > 0) {
            this.drawStrip(graphics, color);
        }
        VertexConsumer buffer = graphics.bufferSource().getBuffer(RenderType.gui());
        var pose = graphics.pose();
        if (this.point) {
            int x = (int) Math.round(this.source.centerX());
            int y = (int) Math.round(this.source.centerY());
            int r = this.radius();
            rect(buffer, pose.last().pose(), x - r, y - r, x + r, y + r, alpha | 0x575757);
            rect(buffer, pose.last().pose(), x - r + 1, y - r + 1, x + r - 1, y + r - 1, color);
            return;
        }
        pose.pushPose();
        pose.translate(this.source.x(), this.source.y(), 0);
        pose.scale((float) this.source.scale(), (float) this.source.scale(), 1);
        var matrix = pose.last().pose();
        int w = this.source.width();
        int h = this.source.height();
        // 沿用十六色选择框的灰白高光和灰色底边，中间完整留出物品的 16 像素。
        int outline = alpha | 0x575757;
        rect(buffer, matrix, -1, -1, w + 1, 0, outline);
        rect(buffer, matrix, -1, h, w + 1, h + 1, outline);
        rect(buffer, matrix, -1, 0, 0, h, outline);
        rect(buffer, matrix, w, 0, w + 1, h, outline);
        rect(buffer, matrix, 0, 0, w, 1, color);
        rect(buffer, matrix, 0, 1, 1, h - 1, alpha | 0xDDDDDD);
        rect(buffer, matrix, w - 1, 1, w, h - 1, alpha | 0xC6C6C6);
        rect(buffer, matrix, 0, h - 1, w, h, alpha | 0xA8A8A8);
        pose.popPose();
    }

    private static void rect(VertexConsumer buffer, Matrix4f pose, int x, int y, int right, int bottom, int color) {
        buffer.addVertex(pose, x, y, 0).setColor(color);
        buffer.addVertex(pose, x, bottom, 0).setColor(color);
        buffer.addVertex(pose, right, bottom, 0).setColor(color);
        buffer.addVertex(pose, right, y, 0).setColor(color);
    }

    private void clip(GuiGraphics graphics, int color, int x, int y, int right, int bottom) {
        if (right > x && bottom > y) {
            graphics.enableScissor(x, y, right, bottom);
            try {
                this.drawStrip(graphics, color);
                graphics.flush();
            } finally {
                graphics.disableScissor();
            }
        }
    }

    private void drawStrip(GuiGraphics graphics, int color) {
        Matrix4f pose = graphics.pose().last().pose();
        VertexConsumer buffer = graphics.bufferSource().getBuffer(RenderType.gui());
        for (int i = 1; i < this.edges.length; i++) {
            var a = this.edges[i - 1];
            var b = this.edges[i];
            buffer.addVertex(pose, (float) a.x0(), (float) a.y0(), 0).setColor(color);
            buffer.addVertex(pose, (float) b.x0(), (float) b.y0(), 0).setColor(color);
            buffer.addVertex(pose, (float) b.x1(), (float) b.y1(), 0).setColor(color);
            buffer.addVertex(pose, (float) a.x1(), (float) a.y1(), 0).setColor(color);
        }
    }
}
