package dev.anvilcraft.plasticraft.client.gui.floating;

import com.mojang.blaze3d.platform.cursor.CursorType;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import dev.anvilcraft.plasticraft.mixin.FloatingScreenAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

final class FloatingWindow {
    private static final CursorType NWSE = CursorType.createStandardCursor(GLFW.GLFW_RESIZE_NWSE_CURSOR, "nwse", CursorTypes.RESIZE_ALL);
    private static final CursorType NESW = CursorType.createStandardCursor(GLFW.GLFW_RESIZE_NESW_CURSOR, "nesw", CursorTypes.RESIZE_ALL);
    private final Supplier<@Nullable ScreenRectangle> anchor;
    private final Executor originalExecutor;
    final WindowFade fade = new WindowFade();
    private @Nullable WindowFade contents;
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

    MouseButtonEvent local(MouseButtonEvent event) {
        return new MouseButtonEvent(this.bounds.localX(event.x()), this.bounds.localY(event.y()), event.buttonInfo());
    }

    void render(GuiGraphicsExtractor graphics, double x, double y, float partialTick, boolean hovered) {
        if (this.opacity == 0) {
            return;
        }
        if (this.opacity < 1) {
            WindowOpacity.begin(graphics, this.opacity);
        } else {
            graphics.nextStratum();
        }
        try {
            int localX = hovered ? (int) Math.floor(this.bounds.localX(x)) : -10000;
            int localY = hovered ? (int) Math.floor(this.bounds.localY(y)) : -10000;
            var window = new FloatingGraphics(graphics, this.bounds, localX, localY, hovered && this.opacity == 1);
            this.screen.extractBackground(window, localX, localY, partialTick);
            graphics.nextStratum();
            this.screen.extractRenderState(window, localX, localY, partialTick);
            // 输入法的预编辑文字跟随键盘焦点，鼠标移出窗口后也要继续绘制。
            window.extractDeferredElements(localX, localY, partialTick);
        } finally {
            if (this.opacity < 1) {
                WindowOpacity.begin(graphics, 1);
            }
        }
    }

    boolean revealContents(GuiGraphicsExtractor graphics, Runnable draw) {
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
            this.contents = null;
            draw.run();
            return true;
        }
        WindowOpacity.begin(graphics, this.opacity * alpha);
        try {
            draw.run();
        } finally {
            WindowOpacity.begin(graphics, this.opacity);
        }
        return false;
    }

    void drawLink(GuiGraphicsExtractor graphics, long now, boolean focused) {
        if (this.opacity < 1 || this.fade.closing()) {
            this.opacity = this.fade.opacity(now);
            if (this.opacity == 0) {
                return;
            }
        }
        WindowBounds item = this.parent == null ? null : this.parent.source;
        if (this.link == null || !this.link.matches(this.source, this.bounds, item)) {
            this.link = new WindowLink(this.source, this.bounds, item, this.pointAnchor);
        }
        this.link.draw(graphics, Math.round((focused ? 255 : 170) * this.opacity) << 24);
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
