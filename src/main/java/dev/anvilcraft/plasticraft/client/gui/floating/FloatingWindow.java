package dev.anvilcraft.plasticraft.client.gui.floating;

import com.mojang.blaze3d.platform.cursor.CursorType;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.mixin.FloatingScreenAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

final class FloatingWindow {
    private static final Identifier FRAME = AnvilcraftPlasticraft.of("textures/gui/misc/floating_item_frame.png");
    private static final CursorType NWSE = CursorType.createStandardCursor(GLFW.GLFW_RESIZE_NWSE_CURSOR, "nwse", CursorTypes.RESIZE_ALL);
    private static final CursorType NESW = CursorType.createStandardCursor(GLFW.GLFW_RESIZE_NESW_CURSOR, "nesw", CursorTypes.RESIZE_ALL);
    private final Supplier<@Nullable ScreenRectangle> anchor;
    private final Executor originalExecutor;
    private final Map<Screen, Placement> hidden = new IdentityHashMap<>();
    final @Nullable FloatingWindow parent;
    final int depth;
    final boolean pointAnchor;
    final Screen screen;
    final Runnable dismiss;
    WindowBounds bounds;
    WindowBounds source;

    FloatingWindow(@Nullable FloatingWindow parent, Screen screen, Supplier<@Nullable ScreenRectangle> anchor,
                   WindowBounds source, WindowBounds bounds, Runnable dismiss, boolean pointAnchor) {
        this.parent = parent;
        this.depth = parent == null ? 1 : parent.depth + 1;
        this.pointAnchor = pointAnchor;
        this.screen = screen;
        this.anchor = anchor;
        this.source = source;
        this.bounds = bounds;
        this.dismiss = dismiss;
        this.originalExecutor = ((FloatingScreenAccessor) screen).plasticraft$executor();
    }

    void init() {
        Minecraft client = this.screen.getMinecraft();
        ((FloatingScreenAccessor) this.screen).plasticraft$executor(task -> client.execute(() -> {
            if (FloatingScreens.contains(this.screen)) {
                task.run();
            }
        }));
        this.screen.added();
        this.screen.init(this.bounds.width(), this.bounds.height());
    }

    void remove() {
        if (this.pointAnchor && this.parent != null) {
            this.parent.hidden.put(this.screen, new Placement(this.parent.bounds, this.bounds));
        }
        ((FloatingScreenAccessor) this.screen).plasticraft$executor(this.originalExecutor);
        this.screen.setFocused(null);
        this.screen.removed();
    }

    @Nullable WindowBounds restore(Screen child) {
        var placement = this.hidden.remove(child);
        return placement == null ? null : placement.child.relativeTo(placement.parent, this.bounds);
    }

    private record Placement(WindowBounds parent, WindowBounds child) {
    }

    boolean belongsTo(FloatingWindow ancestor) {
        for (FloatingWindow current = this; current != null; current = current.parent) {
            if (current == ancestor) {
                return true;
            }
        }
        return false;
    }

    boolean updateAnchor() {
        ScreenRectangle area = this.anchor.get();
        if (area == null) {
            return false;
        }
        this.source = (this.parent == null ? WindowBounds.ROOT : this.parent.bounds).transform(area);
        return true;
    }

    MouseButtonEvent local(MouseButtonEvent event) {
        return new MouseButtonEvent(this.bounds.localX(event.x()), this.bounds.localY(event.y()), event.buttonInfo());
    }

    void render(GuiGraphicsExtractor graphics, double x, double y, float partialTick, boolean hovered) {
        graphics.nextStratum();
        int localX = hovered ? (int) Math.floor(this.bounds.localX(x)) : -10000;
        int localY = hovered ? (int) Math.floor(this.bounds.localY(y)) : -10000;
        var window = new FloatingGraphics(graphics, this.bounds, localX, localY, hovered);
        this.screen.extractBackground(window, localX, localY, partialTick);
        graphics.nextStratum();
        this.screen.extractRenderState(window, localX, localY, partialTick);
        // 输入法的预编辑文字跟随键盘焦点，鼠标移出窗口后也要继续绘制。
        window.extractDeferredElements(localX, localY, partialTick);
    }

    void drawLink(GuiGraphicsExtractor graphics) {
        int radius = this.source.scale() < 0.7 ? 2 : 3;
        var start = this.pointAnchor ? this.source.centered(radius * 2, radius * 2) : this.source;
        var link = start.linkTo(this.pointAnchor ? this.bounds.facing(start.centerX(), start.centerY()) : this.bounds);
        var pose = graphics.pose();
        if (link != null) {
            WindowBounds item = this.parent == null ? null : this.parent.source;
            if (this.pointAnchor && item != null && link.crosses(item)) {
                var side = this.bounds.facing(start.centerX(), this.bounds.centerY());
                var alternate = start.linkTo(side);
                if (alternate != null && !alternate.crosses(item)) {
                    link = alternate;
                }
            }
            WindowLink.draw(graphics, link, item);
        }
        if (this.pointAnchor) {
            int x = (int) Math.round(start.centerX());
            int y = (int) Math.round(start.centerY());
            graphics.fill(x - radius, y - radius, x + radius, y + radius, 0xFF44445A);
            graphics.fill(x - radius + 1, y - radius + 1, x + radius - 1, y + radius - 1, 0xFFFFFFFF);
            return;
        }
        pose.pushMatrix();
        pose.translate((float) this.source.x(), (float) this.source.y());
        pose.scale((float) this.source.scale());
        graphics.blit(RenderPipelines.GUI_TEXTURED, FRAME, -1, -1, 0, 0, this.source.width() + 2, this.source.height() + 2,
            20, 20, 20, 20);
        pose.popMatrix();
    }

    static CursorType resizeCursor(WindowBounds.Edge edge) {
        if (edge.x() == 0) {
            return CursorTypes.RESIZE_NS;
        }
        if (edge.y() == 0) {
            return CursorTypes.RESIZE_EW;
        }
        return edge.x() == edge.y() ? NWSE : NESW;
    }
}
