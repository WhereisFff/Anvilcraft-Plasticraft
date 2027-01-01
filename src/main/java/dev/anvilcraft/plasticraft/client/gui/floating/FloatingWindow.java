package dev.anvilcraft.plasticraft.client.gui.floating;

import dev.anvilcraft.plasticraft.mixin.FloatingScreenAccessor;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

final class FloatingWindow {
    private static int cursorShape;
    private static long cursorHandle;
    private final Supplier<@Nullable ScreenRectangle> anchor;
    private final Executor originalExecutor;
    final WindowFade fade = new WindowFade();
    private @Nullable WindowFade contents;
    private @Nullable FloatingGraphics canvas;
    private @Nullable ScreenRectangle lastArea;
    private @Nullable WindowBounds lastParent;
    private float opacity;
    private @Nullable WindowLink link;
    private final Map<Screen, Placement> hidden = new WeakHashMap<>();
    final @Nullable FloatingWindow parent;
    final int depth;
    final boolean pointAnchor;
    final String key;
    final Screen screen;
    final Runnable dismiss;
    WindowBounds bounds;
    WindowBounds source;
    boolean moved;

    FloatingWindow(@Nullable FloatingWindow parent, Screen screen, String key, Supplier<@Nullable ScreenRectangle> anchor,
                   WindowBounds source, WindowBounds bounds, Runnable dismiss, boolean pointAnchor) {
        this.parent = parent;
        this.depth = parent == null ? 1 : parent.depth + 1;
        this.pointAnchor = pointAnchor;
        this.screen = screen;
        this.key = key;
        this.anchor = anchor;
        this.source = source;
        this.bounds = bounds;
        this.dismiss = dismiss;
        this.originalExecutor = ((FloatingScreenAccessor) screen).plasticraft$executor();
    }

    void init() {
        Minecraft client = Minecraft.getInstance();
        ((FloatingScreenAccessor) this.screen).plasticraft$executor(task -> client.execute(() -> {
            if (FloatingScreens.contains(this.screen)) {
                task.run();
            }
        }));
        this.screen.added();
        this.screen.init(client, this.bounds.width(), this.bounds.height());
    }

    void remove() {
        this.fade.release();
        if (this.contents != null) {
            this.contents.release();
        }
        if (this.pointAnchor && this.parent != null) {
            this.parent.remember(this.screen, this.bounds);
        }
        ((FloatingScreenAccessor) this.screen).plasticraft$executor(this.originalExecutor);
        this.screen.setFocused(null);
        this.screen.removed();
    }

    void remember(Screen child, WindowBounds bounds) {
        this.hidden.put(child, new Placement(this.bounds, bounds));
    }

    WindowBounds restore(Screen child) {
        var placement = Objects.requireNonNull(this.hidden.remove(child));
        return placement.child.relativeTo(placement.parent, this.bounds);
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
        var origin = this.parent == null ? WindowBounds.ROOT : this.parent.bounds;
        if (origin != this.lastParent || !area.equals(this.lastArea)) {
            this.source = origin.transform(area);
            this.lastParent = origin;
            this.lastArea = area;
        }
        return true;
    }

    void render(GuiGraphics graphics, double x, double y, float partialTick, boolean hovered) {
        if (this.opacity <= 0) {
            return;
        }
        boolean fading = this.opacity < 1;
        if (fading && !this.fade.capture(this.bounds)) {
            return;
        }
        int localX = hovered ? (int) Math.floor(this.bounds.localX(x)) : -10000;
        int localY = hovered ? (int) Math.floor(this.bounds.localY(y)) : -10000;
        if (this.canvas == null || this.canvas.bufferSource() != graphics.bufferSource()) {
            this.canvas = new FloatingGraphics(graphics);
        }
        var window = this.canvas;
        window.begin(graphics, this.bounds, hovered && !fading);
        try {
            this.screen.renderWithTooltip(window, localX, localY, partialTick);
        } finally {
            window.finish();
        }
        if (fading) {
            this.fade.blend(this.opacity);
        }
    }

    boolean revealContents(GuiGraphics graphics, Runnable draw) {
        if (this.contents == null) {
            if (this.fade.closing()) {
                return false;
            }
            if (this.opacity < 0.75f) {
                draw.run();
                return true;
            }
            this.contents = new WindowFade();
        }
        float alpha = this.contents.contentOpacity(Util.getMillis(), this.fade);
        if (alpha == 1) {
            this.contents.release();
            this.contents = null;
            draw.run();
            return true;
        }
        graphics.flush();
        if (this.contents.capture(this.bounds)) {
            draw.run();
            graphics.flush();
            this.contents.blend(alpha);
        }
        return false;
    }

    void drawLink(GuiGraphics graphics, long now, boolean focused) {
        if (this.opacity < 1 || this.fade.closing()) {
            this.opacity = this.fade.opacity(now);
            if (this.opacity == 0) {
                return;
            }
            if (this.opacity == 1) {
                this.fade.release();
            }
        }
        WindowBounds item = this.parent == null ? null : this.parent.source;
        if (this.link == null || !this.link.matches(this.source, this.bounds, item)) {
            this.link = new WindowLink(this.source, this.bounds, item, this.pointAnchor);
        }
        this.link.draw(graphics, Math.round((focused ? 255 : 170) * this.opacity) << 24);
    }

    static int resizeCursor(WindowBounds.Edge edge) {
        if (edge.x() == 0) {
            return GLFW.GLFW_RESIZE_NS_CURSOR;
        }
        if (edge.y() == 0) {
            return GLFW.GLFW_RESIZE_EW_CURSOR;
        }
        return edge.x() == edge.y() ? GLFW.GLFW_RESIZE_NWSE_CURSOR : GLFW.GLFW_RESIZE_NESW_CURSOR;
    }

    static void cursor(int shape) {
        if (cursorShape == shape) {
            return;
        }
        final long previous = cursorHandle;
        cursorShape = shape;
        cursorHandle = shape == 0 ? 0 : GLFW.glfwCreateStandardCursor(shape);
        GLFW.glfwSetCursor(Minecraft.getInstance().getWindow().getWindow(), cursorHandle);
        if (previous != 0) {
            GLFW.glfwDestroyCursor(previous);
        }
    }
}
