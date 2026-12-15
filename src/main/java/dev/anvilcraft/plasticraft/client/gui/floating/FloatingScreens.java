package dev.anvilcraft.plasticraft.client.gui.floating;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.mixin.InventoryWindowSlotAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 在当前界面上嵌入任意 Screen。父界面提供局部坐标下的来源区域，返回 null 表示来源已失效。
 * 同一层的窗口独立，移除父窗口时先释放其后代。实际菜单和指针仍属于原界面。
 */
@EventBusSubscriber(modid = AnvilcraftPlasticraft.MOD_ID, value = Dist.CLIENT)
public final class FloatingScreens {
    private static final int MAX_DEPTH = 4;
    private static final List<FloatingWindow> WINDOWS = new ArrayList<>(MAX_DEPTH);
    private static final Map<Integer, Screen> KEY_OWNERS = new HashMap<>();
    private static @Nullable Screen root;
    private static @Nullable FloatingWindow focus;
    private static @Nullable Capture capture;
    private static int consumedButtons;
    private static int closeKey = -1;

    private FloatingScreens() {
    }

    /** 共享鼠标物品的菜单可暂缓下层点击，避免上一笔存取结果覆盖下一笔操作。 */
    public interface SharedCursor {
        boolean waitingForCursor();
    }

    public static boolean open(Screen parent, Screen screen, int width, int height, Supplier<@Nullable ScreenRectangle> anchor) {
        return open(parent, screen, width, height, anchor, () -> close(screen));
    }

    /** 自带确认或取消流程的子界面可以指定关闭按键的处理方式。 */
    public static boolean open(Screen parent, Screen screen, int width, int height,
                               Supplier<@Nullable ScreenRectangle> anchor, Runnable dismiss) {
        Screen host = Minecraft.getInstance().screen;
        FloatingWindow owner = find(parent);
        if (host == null || (parent != host && (owner == null || root != host)) || owner != null && owner.depth >= MAX_DEPTH
            || screen == host || contains(screen) || width <= 0 || height <= 0) {
            return false;
        }
        ScreenRectangle area = anchor.get();
        if (area == null) {
            return false;
        }
        if (owner == null) {
            closeAll();
        }
        root = host;
        WindowBounds source = (owner == null ? WindowBounds.ROOT : owner.bounds).transform(area);
        WindowBounds bounds = owner == null && host instanceof AbstractContainerScreen<?> container
            ? WindowBounds.beside(width, height, host.width, host.height, source,
                new ScreenRectangle(container.getGuiLeft(), container.getGuiTop(), container.getXSize(), container.getYSize()))
            : WindowBounds.place(width, height, host.width, host.height, source);
        add(new FloatingWindow(owner, screen, anchor, source, bounds, dismiss, false));
        return true;
    }

    /** 预览中某个区域关联的子界面，区域坐标相对于父窗口。 */
    public record Panel(Screen screen, int width, int height, ScreenRectangle area) {
    }

    /** 将同一预览中的多个目标一次排版，层数按祖先路径计算，焦点留在预览上。 */
    public static void surround(Screen parent, List<Panel> panels) {
        FloatingWindow owner = find(parent);
        if (owner == null || owner.depth >= MAX_DEPTH || root == null || panels.size() < 2) {
            return;
        }
        var tiles = panels.stream().map(panel -> new WindowGroup.Tile(panel.width, panel.height, panel.area)).toList();
        var layout = WindowGroup.arrange(root.width, root.height, owner.bounds, owner.source, tiles);
        owner.bounds = layout.getFirst();
        for (int i = 0; i < panels.size(); i++) {
            addPanel(owner, panels.get(i), layout.get(i + 1));
        }
        focusOn(owner);
    }

    /** 重新打开预览中的单个目标，保留其他子窗口的手动位置。 */
    public static void openPanel(Screen parent, Panel panel) {
        FloatingWindow owner = find(parent);
        if (owner != null && owner.depth < MAX_DEPTH && root != null) {
            var source = owner.bounds.transform(panel.area);
            var previous = owner.restore(panel.screen);
            addPanel(owner, panel, previous != null ? previous
                : WindowBounds.place(panel.width, panel.height, root.width, root.height, source));
        }
    }

    private static void addPanel(FloatingWindow owner, Panel panel, WindowBounds bounds) {
        if (!contains(panel.screen)) {
            add(new FloatingWindow(owner, panel.screen, panel::area, owner.bounds.transform(panel.area),
                bounds, () -> close(panel.screen), true));
        }
    }

    private static void add(FloatingWindow window) {
        WINDOWS.add(window);
        focusOn(window);
        window.init();
    }

    public static void close(Screen screen) {
        if (screen == root) {
            closeAll();
            return;
        }
        FloatingWindow window = find(screen);
        if (window != null) {
            closeBranch(window);
        }
    }

    private static @Nullable FloatingWindow find(Screen screen) {
        int index = indexOf(screen);
        return index == -1 ? null : WINDOWS.get(index);
    }

    public static boolean contains(Screen screen) {
        return indexOf(screen) >= 0;
    }

    public static boolean isHost(Screen screen) {
        return root == screen;
    }

    /** 超过窗口边界的提示使用屏幕绘制队列，避免受子界面裁剪和缩放影响。 */
    public static GuiGraphics overlay(GuiGraphics graphics) {
        return graphics instanceof FloatingGraphics window ? window.parent() : graphics;
    }

    public static double localMouseX(Screen screen, double original) {
        int index = indexOf(screen);
        return index < 0 ? original : WINDOWS.get(index).bounds.localX(mouseX(Minecraft.getInstance()));
    }

    public static double localMouseY(Screen screen, double original) {
        int index = indexOf(screen);
        return index < 0 ? original : WINDOWS.get(index).bounds.localY(mouseY(Minecraft.getInstance()));
    }

    private static int indexOf(Screen screen) {
        for (int i = 0; i < WINDOWS.size(); i++) {
            if (WINDOWS.get(i).screen == screen) {
                return i;
            }
        }
        return -1;
    }

    private static void focusOn(@Nullable FloatingWindow window) {
        if (focus != window) {
            if (focus != null) {
                focus.screen.setFocused(null);
            } else if (root != null) {
                root.setFocused(null);
            }
            focus = window;
            if (window != null) {
                WINDOWS.remove(window);
                WINDOWS.add(window);
                WINDOWS.sort(Comparator.comparingInt(entry -> entry.depth));
            }
        }
    }

    private static void closeAll() {
        if (!WINDOWS.isEmpty()) {
            closeBranch(WINDOWS.getFirst());
        }
    }

    private static void closeBranch(FloatingWindow branch) {
        for (int i = WINDOWS.size() - 1; i >= 0; i--) {
            FloatingWindow window = WINDOWS.get(i);
            if (!window.belongsTo(branch)) {
                continue;
            }
            WINDOWS.remove(i);
            if (focus == window) {
                focus = window.parent;
            }
            if (capture != null && capture.window == window) {
                capture = null;
            }
            window.remove();
        }
        if (WINDOWS.isEmpty()) {
            root = null;
            FloatingWindow.cursor(0);
        }
    }

    @SubscribeEvent
    public static void onClosing(ScreenEvent.Closing event) {
        if (event.getScreen() == root) {
            closeAll();
        }
        consumedButtons = 0;
        closeKey = -1;
        KEY_OWNERS.clear();
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (root == null) {
            return;
        }
        if (Minecraft.getInstance().screen != root) {
            closeAll();
            return;
        }
        updateAnchors();
        for (int i = 0; i < WINDOWS.size(); i++) {
            WINDOWS.get(i).screen.tick();
        }
    }

    private static void updateAnchors() {
        double guiScale = Minecraft.getInstance().getWindow().getGuiScale();
        for (int i = 0; i < WINDOWS.size();) {
            FloatingWindow window = WINDOWS.get(i);
            window.bounds = window.bounds.align(guiScale);
            if (window.updateAnchor()) {
                i++;
            } else {
                closeBranch(window);
            }
        }
    }

    private static @Nullable FloatingWindow hit(double x, double y) {
        for (int i = WINDOWS.size() - 1; i >= 0; i--) {
            FloatingWindow window = WINDOWS.get(i);
            if (window.bounds.contains(x, y)) {
                return window;
            }
        }
        return null;
    }

    private static boolean blocked(double x, double y) {
        return hit(x, y) != null || !WINDOWS.isEmpty() && WINDOWS.getFirst().source.contains(x, y);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void beforeRender(ScreenEvent.Render.Pre event) {
        if (event.getScreen() != root) {
            return;
        }
        updateAnchors();
        var client = Minecraft.getInstance();
        if (hit(mouseX(client), mouseY(client)) != null || capture != null) {
            // 在下层收集槽位高亮、提示和指针物品之前移走鼠标，避免两层同时绘制。
            event.setCanceled(true);
            event.getScreen().renderWithTooltip(event.getGuiGraphics(), -10000, -10000, event.getPartialTick());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void render(ScreenEvent.Render.Post event) {
        if (event.getScreen() != root) {
            return;
        }
        var graphics = event.getGuiGraphics();
        var client = Minecraft.getInstance();
        double x = mouseX(client);
        double y = mouseY(client);
        FloatingWindow hovered = hit(x, y);
        var pose = graphics.pose();
        graphics.flush();
        pose.pushPose();
        try {
            for (int i = 0; i < WINDOWS.size();) {
                int depth = WINDOWS.get(i).depth;
                final int start = i;
                // 原版物品与提示框会额外抬高深度，同层连线先画在窗口底部。
                pose.translate(0, 0, 500);
                while (i < WINDOWS.size() && WINDOWS.get(i).depth == depth) {
                    WINDOWS.get(i++).drawLink(graphics);
                }
                graphics.flush();
                for (int j = start; j < i; j++) {
                    FloatingWindow window = WINDOWS.get(j);
                    pose.translate(0, 0, 500);
                    window.render(graphics, x, y, event.getPartialTick(), window == hovered && (capture == null || !capture.moving));
                }
            }
            if ((hovered != null || capture != null) && event.getScreen() instanceof AbstractContainerScreen<?> container) {
                var stack = container.getMenu().getCarried();
                if (!stack.isEmpty()) {
                    pose.translate(0, 0, 500);
                    ((InventoryWindowSlotAccessor) container).plasticraft$renderItem(graphics, stack, event.getMouseX() - 8,
                        event.getMouseY() - 8, null);
                }
            }
        } finally {
            graphics.flush();
            pose.popPose();
        }
        if (capture != null && capture.moving) {
            FloatingWindow.cursor(capture.edge.interior() ? GLFW.GLFW_RESIZE_ALL_CURSOR : FloatingWindow.resizeCursor(capture.edge));
        } else {
            var edge = hovered == null ? null : hovered.bounds.edge(x, y);
            FloatingWindow.cursor(edge == null || edge.interior() ? 0 : FloatingWindow.resizeCursor(edge));
        }
    }

    private static double mouseX(Minecraft client) {
        Window window = client.getWindow();
        return client.mouseHandler.xpos() * window.getGuiScaledWidth() / window.getScreenWidth();
    }

    private static double mouseY(Minecraft client) {
        Window window = client.getWindow();
        return client.mouseHandler.ypos() * window.getGuiScaledHeight() / window.getScreenHeight();
    }

    /** 开窗请求可能晚于释放事件返回，由发起请求的界面先占用这次按键。 */
    public static void consumePress(int button) {
        consumedButtons |= 1 << button;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void press(ScreenEvent.MouseButtonPressed.Pre event) {
        if (event.getScreen() != root) {
            return;
        }
        updateAnchors();
        int button = event.getButton();
        double x = event.getMouseX();
        double y = event.getMouseY();
        if (Minecraft.getInstance().options.keyInventory.isActiveAndMatches(InputConstants.Type.MOUSE.getOrCreate(button))) {
            consumePress(button);
            event.setCanceled(true);
            dismissFocused(event.getScreen());
            return;
        }
        FloatingWindow target = hit(x, y);
        for (int i = WINDOWS.size() - 1; i >= 0; i--) {
            FloatingWindow child = WINDOWS.get(i);
            if (child.parent == target && child.source.contains(x, y)) {
                consumePress(button);
                event.setCanceled(true);
                if (button == 1) {
                    child.dismiss.run();
                } else {
                    focusOn(child);
                }
                return;
            }
            if (child != target && child.screen instanceof SharedCursor cursor && cursor.waitingForCursor()) {
                consumePress(button);
                event.setCanceled(true);
                return;
            }
        }
        focusOn(target);
        if (target == null) {
            return;
        }
        consumePress(button);
        event.setCanceled(true);
        var edge = target.bounds.edge(x, y);
        boolean moving = button == 0 && !edge.interior();
        if (!moving) {
            boolean handled = target.screen.mouseClicked(target.bounds.localX(x), target.bounds.localY(y), button);
            moving = button == 0 && !handled;
        }
        if (WINDOWS.contains(target)) {
            double minScale = 0.25;
            for (var window : WINDOWS) {
                if (window.belongsTo(target)) {
                    minScale = Math.max(minScale, 0.25 * target.bounds.scale() / window.bounds.scale());
                }
            }
            capture = new Capture(target, x, y, button, target.bounds, edge, moving, minScale);
        }
    }

    public static boolean mouseMoved(Screen screen, double x, double y) {
        if (screen != root) {
            return false;
        }
        FloatingWindow window = capture == null ? hit(x, y) : capture.window;
        if (window == null) {
            return false;
        }
        window.screen.mouseMoved(window.bounds.localX(x), window.bounds.localY(y));
        return true;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void drag(ScreenEvent.MouseDragged.Pre event) {
        int button = event.getMouseButton();
        double x = event.getMouseX();
        double y = event.getMouseY();
        if ((consumedButtons & 1 << button) != 0) {
            event.setCanceled(true);
            if (capture != null && capture.button == button) {
                var window = capture.window;
                if (capture.moving) {
                    var previous = window.bounds;
                    window.bounds = capture.bounds.drag(capture.edge, x - capture.x,
                        y - capture.y, capture.minimum);
                    for (FloatingWindow child : WINDOWS) {
                        if (child != window && child.belongsTo(window)) {
                            child.bounds = child.bounds.relativeTo(previous, window.bounds);
                        }
                    }
                } else {
                    window.screen.mouseDragged(window.bounds.localX(x), window.bounds.localY(y), button,
                        event.getDragX() / window.bounds.scale(),
                        event.getDragY() / window.bounds.scale());
                }
            }
        } else if (event.getScreen() == root && blocked(x, y)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void release(ScreenEvent.MouseButtonReleased.Pre event) {
        int button = event.getButton();
        double x = event.getMouseX();
        double y = event.getMouseY();
        if ((consumedButtons & 1 << button) != 0) {
            consumedButtons &= ~(1 << button);
            event.setCanceled(true);
            if (capture != null && capture.button == button) {
                var released = capture;
                capture = null;
                if (!released.moving) {
                    var bounds = released.window.bounds;
                    released.window.screen.mouseReleased(bounds.localX(x), bounds.localY(y), button);
                }
            }
        } else if (event.getScreen() == root && blocked(x, y)) {
            event.setCanceled(true);
            event.getScreen().setDragging(false);
            if (event.getScreen() instanceof AbstractContainerScreen<?> container) {
                container.clearDraggingState();
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void scroll(ScreenEvent.MouseScrolled.Pre event) {
        if (event.getScreen() == root) {
            FloatingWindow window = hit(event.getMouseX(), event.getMouseY());
            if (window != null) {
                window.screen.mouseScrolled(window.bounds.localX(event.getMouseX()), window.bounds.localY(event.getMouseY()),
                    event.getScrollDeltaX(), event.getScrollDeltaY());
                event.setCanceled(true);
            }
        }
    }

    private static void dismissFocused(Screen host) {
        if (focus == null) {
            closeAll();
            host.onClose();
        } else {
            focus.dismiss.run();
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void keyPressed(ScreenEvent.KeyPressed.Pre event) {
        int key = event.getKeyCode();
        if (closeKey != -1 && key == closeKey) {
            event.setCanceled(true);
            return;
        }
        if (event.getScreen() != root) {
            return;
        }
        Screen target = focus == null ? event.getScreen() : focus.screen;
        var inputKey = InputConstants.getKey(key, event.getScanCode());
        boolean inventoryKey = Minecraft.getInstance().options.keyInventory.isActiveAndMatches(inputKey);
        if (key != InputConstants.KEY_ESCAPE && inventoryKey && target.getFocused() instanceof EditBox input && input.canConsumeInput()) {
            // 原版容器会把输入框未处理的字母键当成关窗键，文字仍由后续字符事件输入。
            input.keyPressed(key, event.getScanCode(), event.getModifiers());
            event.setCanceled(true);
        } else if (key == InputConstants.KEY_ESCAPE || inventoryKey && focus != null) {
            event.setCanceled(true);
            closeKey = key;
            dismissFocused(event.getScreen());
        } else {
            // 焦点回到宿主后，让原界面判断配方书等内嵌输入框是否占用物品栏键。
            Screen owner = KEY_OWNERS.computeIfAbsent(key, ignored -> target);
            if (owner != event.getScreen()) {
                if (contains(owner)) {
                    owner.keyPressed(key, event.getScanCode(), event.getModifiers());
                }
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void keyReleased(ScreenEvent.KeyReleased.Pre event) {
        if (closeKey != -1 && event.getKeyCode() == closeKey) {
            closeKey = -1;
            event.setCanceled(true);
        } else {
            // 按住批量操作键切换焦点时，松键仍由首次收到按下事件的界面处理。
            Screen owner = KEY_OWNERS.remove(event.getKeyCode());
            if (owner != null && owner != event.getScreen()) {
                if (contains(owner)) {
                    owner.keyReleased(event.getKeyCode(), event.getScanCode(), event.getModifiers());
                }
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void character(ScreenEvent.CharacterTyped.Pre event) {
        if (closeKey != -1) {
            event.setCanceled(true);
        } else if (event.getScreen() == root && focus != null) {
            focus.screen.charTyped(event.getCodePoint(), event.getModifiers());
            event.setCanceled(true);
        }
    }

    private record Capture(
        FloatingWindow window, double x, double y, int button, WindowBounds bounds,
        WindowBounds.Edge edge, boolean moving, double minimum
    ) {
    }
}
