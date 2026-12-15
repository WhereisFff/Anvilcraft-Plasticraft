package dev.anvilcraft.plasticraft.client.gui.floating;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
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

    void draw(GuiGraphicsExtractor graphics, int alpha) {
        int color = alpha | 0xFFFFFF;
        if (this.clip && this.item != null) {
            // 第二层连线经过来源物品时，保留物品框内部的原始画面。
            int left = (int) Math.floor(this.item.x()) - 1;
            int top = (int) Math.floor(this.item.y()) - 1;
            int right = (int) Math.ceil(this.item.x() + this.item.width() * this.item.scale()) + 1;
            int bottom = (int) Math.ceil(this.item.y() + this.item.height() * this.item.scale()) + 1;
            this.clip(graphics, color, 0, 0, graphics.guiWidth(), top);
            this.clip(graphics, color, 0, bottom, graphics.guiWidth(), graphics.guiHeight());
            this.clip(graphics, color, 0, top, left, bottom);
            this.clip(graphics, color, right, top, graphics.guiWidth(), bottom);
        } else if (this.edges.length > 0) {
            graphics.submitGuiElementRenderState(new Strip(this, color, null));
        }
        var pose = graphics.pose();
        if (this.point) {
            int x = (int) Math.round(this.source.centerX());
            int y = (int) Math.round(this.source.centerY());
            int r = this.radius();
            graphics.fill(x - r, y - r, x + r, y + r, alpha | 0x575757);
            graphics.fill(x - r + 1, y - r + 1, x + r - 1, y + r - 1, color);
            return;
        }
        pose.pushMatrix();
        pose.translate((float) this.source.x(), (float) this.source.y());
        pose.scale((float) this.source.scale());
        int w = this.source.width();
        int h = this.source.height();
        // 沿用十六色选择框的灰白高光和灰色底边，中间完整留出物品的 16 像素。
        int outline = alpha | 0x575757;
        graphics.fill(-1, -1, w + 1, 0, outline);
        graphics.fill(-1, h, w + 1, h + 1, outline);
        graphics.fill(-1, 0, 0, h, outline);
        graphics.fill(w, 0, w + 1, h, outline);
        graphics.fill(0, 0, w, 1, color);
        graphics.fill(0, 1, 1, h - 1, alpha | 0xDDDDDD);
        graphics.fill(w - 1, 1, w, h - 1, alpha | 0xC6C6C6);
        graphics.fill(0, h - 1, w, h, alpha | 0xA8A8A8);
        pose.popMatrix();
    }

    private void clip(GuiGraphicsExtractor graphics, int color, int x, int y, int right, int bottom) {
        if (right > x && bottom > y) {
            var strip = new Strip(this, color, new ScreenRectangle(x, y, right - x, bottom - y));
            if (strip.bounds() != null) {
                graphics.submitGuiElementRenderState(strip);
            }
        }
    }

    private record Strip(WindowLink line, int color, @Nullable ScreenRectangle scissorArea) implements GuiElementRenderState {
        @Override
        public RenderPipeline pipeline() {
            return RenderPipelines.GUI;
        }

        @Override
        public TextureSetup textureSetup() {
            return TextureSetup.noTexture();
        }

        @Override
        public @Nullable ScreenRectangle bounds() {
            var from = this.line.edges[0];
            var to = this.line.edges[this.line.edges.length - 1];
            int left = (int) Math.floor(Math.min(Math.min(from.x0(), from.x1()), Math.min(to.x0(), to.x1())));
            int top = (int) Math.floor(Math.min(Math.min(from.y0(), from.y1()), Math.min(to.y0(), to.y1())));
            int right = (int) Math.ceil(Math.max(Math.max(from.x0(), from.x1()), Math.max(to.x0(), to.x1())));
            int bottom = (int) Math.ceil(Math.max(Math.max(from.y0(), from.y1()), Math.max(to.y0(), to.y1())));
            var area = new ScreenRectangle(left, top, right - left, bottom - top);
            return this.scissorArea == null ? area : area.intersection(this.scissorArea);
        }

        @Override
        public void buildVertices(VertexConsumer buffer) {
            for (int i = 1; i < this.line.edges.length; i++) {
                var a = this.line.edges[i - 1];
                var b = this.line.edges[i];
                buffer.addVertex((float) a.x0(), (float) a.y0(), 0).setColor(this.color);
                buffer.addVertex((float) b.x0(), (float) b.y0(), 0).setColor(this.color);
                buffer.addVertex((float) b.x1(), (float) b.y1(), 0).setColor(this.color);
                buffer.addVertex((float) a.x1(), (float) a.y1(), 0).setColor(this.color);
            }
        }
    }
}
