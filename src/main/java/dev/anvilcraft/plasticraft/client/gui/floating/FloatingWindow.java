package dev.anvilcraft.plasticraft.client.gui.floating;

import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.mixin.FloatingScreenAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.ResourceLocation;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

final class FloatingWindow {
    private static final ResourceLocation FRAME = AnvilcraftPlasticraft.of("textures/gui/misc/floating_item_frame.png");
    private static int cursorShape;
    private static long cursorHandle;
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

    void render(GuiGraphics graphics, double x, double y, float partialTick, boolean hovered) {
        int localX = hovered ? (int) Math.floor(this.bounds.localX(x)) : -10000;
        int localY = hovered ? (int) Math.floor(this.bounds.localY(y)) : -10000;
        var window = new FloatingGraphics(graphics, this.bounds, hovered);
        try {
            this.screen.renderWithTooltip(window, localX, localY, partialTick);
        } finally {
            window.finish();
        }
    }

    void drawLink(GuiGraphics graphics) {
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
        pose.pushPose();
        pose.translate(this.source.x(), this.source.y(), 0);
        pose.scale((float) this.source.scale(), (float) this.source.scale(), 1);
        graphics.blit(FRAME, -1, -1, this.source.width() + 2, this.source.height() + 2, 0, 0,
            20, 20, 20, 20);
        pose.popPose();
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
