package dev.anvilcraft.plasticraft.client.gui.floating;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/** 子界面单独维护局部矩阵和裁剪栈，提示框在退出裁剪后按屏幕比例绘制。 */
final class FloatingGraphics extends GuiGraphics {
    private GuiGraphics parent;
    private WindowBounds bounds = WindowBounds.ROOT;
    private boolean hovered;
    private @Nullable Runnable tooltip;

    FloatingGraphics(GuiGraphics parent) {
        super(Minecraft.getInstance(), parent.bufferSource());
        this.parent = parent;
    }

    void begin(GuiGraphics parent, WindowBounds bounds, boolean hovered) {
        this.parent = parent;
        this.bounds = bounds;
        this.hovered = hovered;
        this.pose().setIdentity();
        this.pose().mulPose(parent.pose().last().pose());
        this.pose().translate(bounds.x(), bounds.y(), 0);
        this.pose().scale((float) bounds.scale(), (float) bounds.scale(), 1);
        var clip = bounds.clip();
        super.enableScissor(clip.left(), clip.top(), clip.right(), clip.bottom());
    }

    GuiGraphics parent() {
        return this.parent;
    }

    void finish() {
        this.disableScissor();
        var queued = this.tooltip;
        this.tooltip = null;
        if (this.hovered && queued != null) {
            queued.run();
            this.parent.flush();
        }
    }

    @Override
    public int guiWidth() {
        return this.bounds.width();
    }

    @Override
    public int guiHeight() {
        return this.bounds.height();
    }

    @Override
    public void enableScissor(int x0, int y0, int x1, int y1) {
        this.flush();
        super.enableScissor((int) Math.floor(this.bounds.x() + x0 * this.bounds.scale()),
            (int) Math.floor(this.bounds.y() + y0 * this.bounds.scale()),
            (int) Math.ceil(this.bounds.x() + x1 * this.bounds.scale()),
            (int) Math.ceil(this.bounds.y() + y1 * this.bounds.scale()));
    }

    @Override
    public void disableScissor() {
        this.flush();
        super.disableScissor();
    }

    @Override
    public boolean containsPointInScissor(int x, int y) {
        return this.hovered && super.containsPointInScissor(this.screenX(x), this.screenY(y));
    }

    @Override
    public void renderTooltip(Font font, ItemStack stack, int x, int y) {
        this.tooltip = () -> this.parent.renderTooltip(font, stack, this.screenX(x), this.screenY(y));
    }

    @Override
    public void renderTooltip(Font font, Component text, int x, int y) {
        this.tooltip = () -> this.parent.renderTooltip(font, text, this.screenX(x), this.screenY(y));
    }

    @Override
    public void renderTooltip(Font font, List<Component> lines, Optional<TooltipComponent> image, int x, int y) {
        this.tooltip = () -> this.parent.renderTooltip(font, lines, image, this.screenX(x), this.screenY(y));
    }

    @Override
    public void renderTooltip(Font font, List<? extends FormattedCharSequence> lines, int x, int y) {
        this.tooltip = () -> this.parent.renderTooltip(font, lines, this.screenX(x), this.screenY(y));
    }

    @Override
    public void renderTooltip(Font font, List<FormattedCharSequence> lines, ClientTooltipPositioner positioner, int x, int y) {
        this.tooltip = () -> this.parent.renderTooltip(font, lines, positioner, this.screenX(x), this.screenY(y));
    }

    @Override
    public void renderComponentTooltip(Font font, List<Component> lines, int x, int y) {
        this.tooltip = () -> this.parent.renderComponentTooltip(font, lines, this.screenX(x), this.screenY(y));
    }

    private int screenX(int x) {
        return (int) Math.round(this.bounds.x() + x * this.bounds.scale());
    }

    private int screenY(int y) {
        return (int) Math.round(this.bounds.y() + y * this.bounds.scale());
    }
}
