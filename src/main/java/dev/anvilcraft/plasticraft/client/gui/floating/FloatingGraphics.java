package dev.anvilcraft.plasticraft.client.gui.floating;

import com.mojang.blaze3d.platform.cursor.CursorType;
import dev.anvilcraft.plasticraft.mixin.FloatingGraphicsAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionfc;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

import java.util.List;

final class FloatingGraphics extends GuiGraphicsExtractor {
    private final GuiGraphicsExtractor parent;
    private final WindowBounds bounds;
    private final boolean hovered;

    FloatingGraphics(GuiGraphicsExtractor parent, WindowBounds bounds, int mouseX, int mouseY, boolean hovered) {
        super(Minecraft.getInstance(), ((FloatingGraphicsAccessor) parent).plasticraft$renderState(), mouseX, mouseY);
        this.parent = parent;
        this.bounds = bounds;
        this.hovered = hovered;
        // 原版会对裁剪区域的原点和宽高分别向下取整。先在屏幕坐标中向外取整，保留右下角的完整像素。
        this.enableScissor((int) Math.floor(bounds.x()), (int) Math.floor(bounds.y()),
            (int) Math.ceil(bounds.x() + bounds.width() * bounds.scale()),
            (int) Math.ceil(bounds.y() + bounds.height() * bounds.scale()));
        this.pose().translate((float) bounds.x(), (float) bounds.y());
        this.pose().scale((float) bounds.scale());
    }

    GuiGraphicsExtractor parent() {
        return this.parent;
    }

    @Override
    public int guiWidth() {
        // 父类构造裁剪栈时还没有窗口边界，初始裁剪区域使用整个屏幕。
        return this.bounds == null ? super.guiWidth() : this.bounds.width();
    }

    @Override
    public int guiHeight() {
        return this.bounds == null ? super.guiHeight() : this.bounds.height();
    }

    @Override
    public void blurBeforeThisStratum() {
        // 模糊作用于整帧，只允许由原界面安排。
    }

    @Override
    public boolean containsPointInScissor(int x, int y) {
        // 窗口内控件用局部坐标命中，原版裁剪栈已经应用了位移和缩放。
        return this.hovered && super.containsPointInScissor(this.screenX(x), this.screenY(y));
    }

    @Override
    public void requestCursor(CursorType cursor) {
        if (this.hovered) {
            this.parent.requestCursor(cursor);
        }
    }

    @Override
    public void entity(EntityRenderState entity, float scale, Vector3fc translation, Quaternionfc rotation,
                       @Nullable Quaternionfc camera, int x0, int y0, int x1, int y1) {
        // 原版画中画直接使用屏幕矩形，跳过了普通界面元素的矩阵变换。
        super.entity(entity, scale * (float) this.bounds.scale(), translation, rotation, camera,
            this.screenX(x0), this.screenY(y0), this.screenX(x1), this.screenY(y1));
    }

    @Override
    public void tooltip(Font font, List<ClientTooltipComponent> lines, int x, int y, ClientTooltipPositioner positioner,
                        @Nullable Identifier style, int linesBeforeExtraSpace, ItemStack stack) {
        if (this.hovered) {
            this.parent.tooltip(font, lines, this.screenX(x), this.screenY(y), positioner, style, linesBeforeExtraSpace, stack);
        }
    }

    private int screenX(int x) {
        return (int) Math.round(this.bounds.x() + x * this.bounds.scale());
    }

    private int screenY(int y) {
        return (int) Math.round(this.bounds.y() + y * this.bounds.scale());
    }
}
