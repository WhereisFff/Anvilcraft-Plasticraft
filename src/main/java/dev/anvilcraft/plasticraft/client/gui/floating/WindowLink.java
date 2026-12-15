package dev.anvilcraft.plasticraft.client.gui.floating;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.jspecify.annotations.Nullable;

record WindowLink(WindowBounds.Link link, @Nullable ScreenRectangle scissorArea) implements GuiElementRenderState {
    static void draw(GuiGraphicsExtractor graphics, WindowBounds.Link link, @Nullable WindowBounds item) {
        if (item == null || !link.crosses(item)) {
            graphics.submitGuiElementRenderState(new WindowLink(link, null));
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

    private static void clip(GuiGraphicsExtractor graphics, WindowBounds.Link link, int x, int y, int right, int bottom) {
        if (right > x && bottom > y) {
            var segment = new WindowLink(link, new ScreenRectangle(x, y, right - x, bottom - y));
            if (segment.bounds() != null) {
                graphics.submitGuiElementRenderState(segment);
            }
        }
    }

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
        double x = this.link.from().centerX();
        double y = this.link.from().centerY();
        double dx = this.link.to().centerX() - x;
        double dy = this.link.to().centerY() - y;
        var bounds = new ScreenRectangle((int) Math.floor(Math.min(x, x + dx)) - 1, (int) Math.floor(Math.min(y, y + dy)) - 1,
            (int) Math.ceil(Math.abs(dx)) + 3, (int) Math.ceil(Math.abs(dy)) + 3);
        return this.scissorArea == null ? bounds : this.scissorArea.intersection(bounds);
    }

    @Override
    public void buildVertices(VertexConsumer buffer) {
        // 线宽内若包含矩形顶点，在该顶点换边，避免穿过透明窗口的角。
        double a = this.link.from().cornerOffset(this.link.ux(), this.link.uy());
        double b = -this.link.to().cornerOffset(this.link.ux(), this.link.uy());
        double first = Math.clamp(Math.min(a, b), -1, 1);
        double last = Math.clamp(Math.max(a, b), -1, 1);
        this.strip(buffer, -1, first);
        this.strip(buffer, first, last);
        this.strip(buffer, last, 1);
    }

    private void strip(VertexConsumer buffer, double left, double right) {
        if (left >= right) {
            return;
        }
        var a = this.link.segment(left);
        var b = this.link.segment(right);
        buffer.addVertex((float) a.x0(), (float) a.y0(), 0).setColor(0xFFFFFFFF);
        buffer.addVertex((float) b.x0(), (float) b.y0(), 0).setColor(0xFFFFFFFF);
        buffer.addVertex((float) b.x1(), (float) b.y1(), 0).setColor(0xFFFFFFFF);
        buffer.addVertex((float) a.x1(), (float) a.y1(), 0).setColor(0xFFFFFFFF);
    }
}
