package dev.anvilcraft.plasticraft.client.gui.floating;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.client.gui.screen.InventoryCrateScreen;
import dev.anvilcraft.plasticraft.mixin.FloatingContainerAccessor;
import dev.anvilcraft.plasticraft.mixin.FloatingGraphicsAccessor;
import dev.anvilcraft.plasticraft.mixin.StorageScreenAccessor;
import dev.dubhe.anvilcraft.client.gui.screen.CategorySettingsScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.jspecify.annotations.Nullable;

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
    private static final WindowLayouts LAYOUTS = new WindowLayouts(
        FMLPaths.CONFIGDIR.get().resolve(AnvilcraftPlasticraft.MOD_ID + "-windows.json"));
    private static @Nullable Screen root;
    private static int layoutWidth;
    private static int layoutHeight;
    private static @Nullable FloatingWindow focus;
    private static @Nullable Capture capture;
    private static int consumedButtons;
    private static int closeKey = -1;

    private FloatingScreens() {
    }

    /** 浮窗只接收实际玩家背包的槽号。涉及指针时要等服务端确认后才能让另一层操作。 */
    public interface InventoryTarget {
        boolean waitingForCursor();

        boolean acceptsShortcut(MouseButtonEvent mouse);

        void clickInventory(int slot, MouseButtonEvent mouse, boolean doubleClick);

        default void dragInventory(int slot) {
        }
    }

    /** 物品的标识独立于槽位。子窗口只需提供当前父窗口内的标识。 */
    public record Anchor(String id, Supplier<@Nullable ScreenRectangle> area) {
    }

    public static boolean open(Screen parent, Screen screen, int width, int height, Anchor anchor) {
        return open(parent, screen, width, height, anchor, () -> close(screen));
    }

    /** 自带确认或取消流程的子界面可以指定关闭按键的处理方式。 */
    public static boolean open(Screen parent, Screen screen, int width, int height, Anchor anchor, Runnable dismiss) {
        Screen host = Minecraft.getInstance().gui.screen();
        FloatingWindow owner = find(parent);
        if (host == null || (parent != host && (owner == null || root != host)) || owner != null && (owner.depth >= MAX_DEPTH || owner.fade.closing())
            || screen == host || contains(screen) || width <= 0 || height <= 0) {
            return false;
        }
        ScreenRectangle area = anchor.area.get();
        if (area == null) {
            return false;
        }
        if (owner == null) {
            closeAll();
            layoutWidth = host.width;
            layoutHeight = host.height;
        }
        root = host;
        WindowBounds source = (owner == null ? WindowBounds.ROOT : owner.bounds).transform(area);
        WindowBounds bounds = owner == null && host instanceof AbstractContainerScreen<?> container
            ? WindowBounds.beside(width, height, host.width, host.height, source,
                new ScreenRectangle(container.getLeftPos(), container.getTopPos(), container.getImageWidth(), container.getImageHeight()))
            : WindowBounds.place(width, height, host.width, host.height, source);
        String key = owner == null ? anchor.id : owner.key + "/" + anchor.id;
        bounds = LAYOUTS.restore(key, bounds, host.width, host.height);
        add(new FloatingWindow(owner, screen, key, anchor.area, source, bounds, dismiss, false));
        return true;
    }

    /** 预览中某个区域关联的子界面，区域坐标相对于父窗口。 */
    public record Panel(Screen screen, int width, int height, ScreenRectangle area, int cell) {
    }

    /** 将同一预览中的多个目标一次排版，层数按祖先路径计算，焦点留在预览上。 */
    public static void surround(Screen parent, List<Panel> panels) {
        FloatingWindow owner = find(parent);
        if (owner == null || owner.depth >= MAX_DEPTH || root == null || panels.size() < 2) {
            return;
        }
        var tiles = panels.stream().map(panel -> new WindowGroup.Tile(panel.width, panel.height, panel.area)).toList();
        var layout = WindowGroup.arrange(root.width, root.height, owner.bounds, owner.source, tiles);
        owner.bounds = LAYOUTS.restore(owner.key, layout.getFirst(), root.width, root.height);
        for (int i = 0; i < panels.size(); i++) {
            addPanel(owner, panels.get(i), layout.get(i + 1).relativeTo(layout.getFirst(), owner.bounds));
        }
        focusOn(owner);
    }

    /** 重新打开预览中的单个目标，保留其他子窗口的手动位置。 */
    public static void openPanel(Screen parent, Panel panel) {
        FloatingWindow owner = find(parent);
        if (owner != null && owner.depth < MAX_DEPTH && root != null) {
            var source = owner.bounds.transform(panel.area);
            addPanel(owner, panel, WindowBounds.place(panel.width, panel.height, root.width, root.height, source));
        }
    }

    private static void addPanel(FloatingWindow owner, Panel panel, WindowBounds bounds) {
        var current = find(panel.screen);
        if (current != null && current.fade.closing()) {
            closeBranch(current);
        }
        if (root != null && !contains(panel.screen)) {
            String key = owner.key + "/" + panel.cell;
            var previous = owner.restore(panel.screen);
            add(new FloatingWindow(owner, panel.screen, key, panel::area, owner.bounds.transform(panel.area),
                previous != null ? previous : LAYOUTS.restore(key, bounds, root.width, root.height), () -> close(panel.screen), true));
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
        if (window != null && !window.fade.closing()) {
            // 淡出期间保留渲染所需的控件，立即停止该分支的交互。原菜单被替换时直接释放。
            long now = Util.getMillis();
            for (var child : WINDOWS) {
                if (child.belongsTo(window)) {
                    child.fade.close(now);
                }
            }
            if (focus != null && focus.belongsTo(window)) {
                focusOn(window.parent);
            }
            if (capture != null && capture.window.belongsTo(window)) {
                capture = null;
            }
            if (window.fade.finished(now)) {
                closeBranch(window);
            }
        }
    }

    private static @Nullable FloatingWindow find(Screen screen) {
        int index = indexOf(screen);
        return index == -1 ? null : WINDOWS.get(index);
    }

    public static boolean contains(Screen screen) {
        return indexOf(screen) >= 0;
    }

    private static boolean interactive(Screen screen) {
        var window = find(screen);
        return window != null && !window.fade.closing();
    }

    /** 本体控件仍按容器编号解释 SDL 鼠标事件，分类列表中的按钮也需要转换。 */
    public static boolean owns(GuiEventListener target) {
        Screen host = Minecraft.getInstance().gui.screen();
        if (host != null && (host == root || host instanceof StorageScreenAccessor || host instanceof CategorySettingsScreen)
            && owns(host, target)) {
            return true;
        }
        for (var window : WINDOWS) {
            if (owns(window.screen, target)) {
                return true;
            }
        }
        return false;
    }

    private static boolean owns(Screen screen, GuiEventListener target) {
        if (screen == target) {
            return true;
        }
        for (var child : screen.children()) {
            if (child == target || child instanceof ContainerEventHandler group && group.children().contains(target)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isHost(Screen screen) {
        return root == screen;
    }

    /** 超过窗口边界的提示使用屏幕绘制队列，避免受子界面裁剪和缩放影响。 */
    public static GuiGraphicsExtractor overlay(GuiGraphicsExtractor graphics) {
        return graphics instanceof FloatingGraphics window ? window.parent() : graphics;
    }

    /** 首批物品可能在窗口动画结束后才到达。返回 true 时后续帧可以直接绘制。 */
    public static boolean revealContents(Screen screen, GuiGraphicsExtractor graphics, Runnable draw) {
        var window = find(screen);
        if (window == null) {
            draw.run();
            return true;
        }
        return window.revealContents(graphics, draw);
    }

    public static double localX(Screen screen, double original) {
        return localMouse(screen, original, true);
    }

    public static double localY(Screen screen, double original) {
        return localMouse(screen, original, false);
    }

    private static double localMouse(Screen screen, double original, boolean horizontal) {
        if (root == null) {
            return original;
        }
        var client = Minecraft.getInstance();
        double x = client.mouseHandler.getScaledXPos(client.getWindow());
        double y = client.mouseHandler.getScaledYPos(client.getWindow());
        // 仓储的丢弃和数字键会重新读取鼠标位置，不能选中上层窗口遮住的槽位。
        if (screen == root) {
            return hideHostPointer(screen, x, y) ? -10000 : original;
        }
        var window = find(screen);
        if (window == null) {
            return original;
        }
        if (hit(x, y) != window || capture != null && (capture.moving || capture.window != window)) {
            return -10000;
        }
        return horizontal ? window.bounds.localX(x) : window.bounds.localY(y);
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
            Screen target = window == null ? root : window.screen;
            // 空格批量键和按住时的排序状态属于各自的仓储实例，切换时补齐已经按下的修饰键。
            if (target instanceof StorageScreenAccessor storage && !(target.getFocused() instanceof EditBox)) {
                KEY_OWNERS.forEach((key, owner) -> {
                    if (owner != target && storage.plasticraft$orderKey(key)) {
                        target.keyPressed(new KeyEvent(key, 0, 0, false));
                    }
                });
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
            if (root != null) {
                LAYOUTS.remember(window.key, window.bounds, layoutWidth, layoutHeight, window.moved);
            }
            if (focus == window) {
                focus = window.parent;
            }
            if (capture != null && capture.window == window) {
                capture = null;
            }
            window.remove();
        }
        LAYOUTS.save();
        if (WINDOWS.isEmpty()) {
            root = null;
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
        if (Minecraft.getInstance().gui.screen() != root) {
            closeAll();
            return;
        }
        updateAnchors();
        for (int i = 0; i < WINDOWS.size(); i++) {
            var window = WINDOWS.get(i);
            if (!window.fade.closing()) {
                window.screen.tick();
            }
        }
    }

    private static void updateAnchors() {
        if (root != null && root.width > 0 && root.height > 0 && (root.width != layoutWidth || root.height != layoutHeight)) {
            for (var window : WINDOWS) {
                LAYOUTS.remember(window.key, window.bounds, layoutWidth, layoutHeight, window.moved);
                window.moved = false;
                window.bounds = LAYOUTS.restore(window.key, window.bounds, root.width, root.height);
            }
            layoutWidth = root.width;
            layoutHeight = root.height;
            if (capture != null && capture.moving) {
                capture = null;
            }
        }
        int guiScale = Minecraft.getInstance().getWindow().getGuiScale();
        long now = Util.getMillis();
        for (int i = 0; i < WINDOWS.size();) {
            FloatingWindow window = WINDOWS.get(i);
            if (window.fade.closing()) {
                if (window.fade.finished(now)) {
                    closeBranch(window);
                } else {
                    i++;
                }
                continue;
            }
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
            if (!window.fade.closing() && window.bounds.contains(x, y)) {
                return window;
            }
        }
        return null;
    }

    public static boolean blocked(Screen screen, double x, double y) {
        return screen == root && !WINDOWS.isEmpty() && !WINDOWS.getFirst().fade.closing()
            && (hit(x, y) != null || WINDOWS.getFirst().source.contains(x, y));
    }

    private static boolean hideHostPointer(Screen screen, double x, double y) {
        // 存入手势在背包内滑动时仍要让原界面显示当前格子的高亮。
        return blocked(screen, x, y) || capture != null && capture.inventory == null;
    }

    private static int inventorySlot(Screen host) {
        if (!(host instanceof AbstractContainerScreen<?> container)) {
            return -1;
        }
        var player = Minecraft.getInstance().player;
        var slot = container.getRawHoveredSlot();
        if (player == null || player.isSpectator() || slot == null || slot.container != player.getInventory() || !slot.mayPickup(player)) {
            return -1;
        }
        int index = slot.getSlotIndex();
        return index >= 0 && index < Inventory.INVENTORY_SIZE ? index : -1;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void beforeRender(ScreenEvent.Render.Pre event) {
        if (event.getScreen() != root) {
            return;
        }
        updateAnchors();
        var client = event.getScreen().getMinecraft();
        if (hideHostPointer(event.getScreen(), client.mouseHandler.getScaledXPos(client.getWindow()),
            client.mouseHandler.getScaledYPos(client.getWindow()))) {
            // 在下层收集槽位高亮、提示和指针物品之前移走鼠标，避免两层同时绘制。
            event.setCanceled(true);
            var state = ((FloatingGraphicsAccessor) event.getGuiGraphics()).plasticraft$renderState();
            event.getScreen().extractRenderStateWithTooltipAndSubtitles(new GuiGraphicsExtractor(client, state, -10000, -10000));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void render(ScreenEvent.Render.Post event) {
        if (event.getScreen() != root) {
            return;
        }
        var graphics = event.getGuiGraphics();
        var client = event.getScreen().getMinecraft();
        double x = client.mouseHandler.getScaledXPos(client.getWindow());
        double y = client.mouseHandler.getScaledYPos(client.getWindow());
        FloatingWindow hovered = hit(x, y);
        long now = Util.getMillis();
        for (int i = 0; i < WINDOWS.size();) {
            int depth = WINDOWS.get(i).depth;
            int start = i;
            graphics.nextStratum();
            while (i < WINDOWS.size() && WINDOWS.get(i).depth == depth) {
                var window = WINDOWS.get(i++);
                window.drawLink(graphics, now, focus != null && focus.belongsTo(window));
            }
            for (int j = start; j < i; j++) {
                FloatingWindow window = WINDOWS.get(j);
                boolean interactive = capture == null || capture.window == window && !capture.moving && capture.inventory == null;
                window.render(graphics, x, y, window == hovered && interactive);
            }
        }
        if (!hideHostPointer(event.getScreen(), x, y)) {
            return;
        }
        if (event.getScreen() instanceof AbstractContainerScreen<?> container) {
            graphics.nextStratum();
            container.extractCarriedItem(graphics);
        }
        if (capture != null && capture.moving) {
            graphics.requestCursor(capture.edge.interior() ? CursorTypes.RESIZE_ALL : FloatingWindow.resizeCursor(capture.edge));
        } else if (hovered != null && (capture == null || capture.inventory == null)) {
            var edge = hovered.bounds.edge(x, y);
            if (!edge.interior()) {
                graphics.requestCursor(FloatingWindow.resizeCursor(edge));
            }
        }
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
        if (root == null || WINDOWS.getFirst().fade.closing()) {
            return;
        }
        MouseButtonEvent mouse = event.getMouseButtonEvent();
        if (capture != null) {
            consumePress(mouse.button());
            event.setCanceled(true);
            return;
        }
        if (Minecraft.getInstance().options.keyInventory.isActiveAndMatches(InputConstants.Type.MOUSE.getOrCreate(mouse.button()))) {
            consumePress(mouse.button());
            event.setCanceled(true);
            dismissFocused(event.getScreen());
            return;
        }
        FloatingWindow target = hit(mouse.x(), mouse.y());
        if ((target != null || focus != null) && root instanceof StorageScreenAccessor storage && storage.plasticraft$interactionPending()) {
            consumePress(mouse.button());
            event.setCanceled(true);
            return;
        }
        for (int i = WINDOWS.size() - 1; i >= 0; i--) {
            FloatingWindow child = WINDOWS.get(i);
            if (child.fade.closing()) {
                continue;
            }
            if (child.parent == target && child.source.contains(mouse.x(), mouse.y())) {
                consumePress(mouse.button());
                event.setCanceled(true);
                if (mouse.isRightMouse()) {
                    if (!(child.screen instanceof InventoryCrateScreen crate) || !crate.insertFromCursor()) {
                        child.dismiss.run();
                    }
                } else {
                    focusOn(child);
                }
                return;
            }
            if (child != target && child.screen instanceof InventoryTarget cursor && cursor.waitingForCursor()) {
                consumePress(mouse.button());
                event.setCanceled(true);
                return;
            }
        }
        // 先按已有焦点选择目标。滑动和松开始终交给接收此次按下的窗口。
        if (target == null && focus != null && focus.screen instanceof InventoryTarget inventory && inventory.acceptsShortcut(mouse)) {
            int index = inventorySlot(event.getScreen());
            if (index >= 0) {
                consumePress(mouse.button());
                event.setCanceled(true);
                capture = new Capture(focus, mouse, focus.bounds, focus.bounds.edge(mouse.x(), mouse.y()), false, 0, inventory);
                inventory.clickInventory(index, mouse, event.isDoubleClick());
                return;
            }
        }
        focusOn(target);
        if (target == null) {
            return;
        }
        consumePress(mouse.button());
        event.setCanceled(true);
        var edge = target.bounds.edge(mouse.x(), mouse.y());
        boolean moving = mouse.isLeftMouse() && !edge.interior();
        if (!moving) {
            boolean handled = target.screen.mouseClicked(target.local(mouse), event.isDoubleClick());
            moving = mouse.isLeftMouse() && !handled;
        }
        if (!target.fade.closing() && WINDOWS.contains(target)) {
            double minScale = 0.25;
            if (moving && !edge.interior()) {
                for (var window : WINDOWS) {
                    if (window.belongsTo(target)) {
                        minScale = Math.max(minScale, 0.25 * target.bounds.scale() / window.bounds.scale());
                    }
                }
            }
            capture = new Capture(target, mouse, target.bounds, edge, moving, minScale, null);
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
        var mouse = event.getMouseButtonEvent();
        if ((consumedButtons & 1 << mouse.button()) != 0) {
            event.setCanceled(true);
            if (capture != null && capture.start.button() == mouse.button()) {
                var window = capture.window;
                if (capture.inventory != null) {
                    if (!blocked(event.getScreen(), mouse.x(), mouse.y())) {
                        int index = inventorySlot(event.getScreen());
                        if (index >= 0) {
                            capture.inventory.dragInventory(index);
                        }
                    }
                } else if (capture.moving) {
                    var previous = window.bounds;
                    window.moved = true;
                    window.bounds = capture.bounds.drag(capture.edge, mouse.x() - capture.start.x(),
                        mouse.y() - capture.start.y(), capture.minimum);
                    for (FloatingWindow child : WINDOWS) {
                        if (child != window && child.belongsTo(window)) {
                            child.moved = true;
                            child.bounds = child.bounds.relativeTo(previous, window.bounds);
                        }
                    }
                } else {
                    window.screen.mouseDragged(window.local(mouse), event.getDragX() / window.bounds.scale(),
                        event.getDragY() / window.bounds.scale());
                }
            }
        } else if (blocked(event.getScreen(), mouse.x(), mouse.y())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void release(ScreenEvent.MouseButtonReleased.Pre event) {
        var mouse = event.getMouseButtonEvent();
        if ((consumedButtons & 1 << mouse.button()) != 0) {
            consumedButtons &= ~(1 << mouse.button());
            event.setCanceled(true);
            if (capture != null && capture.start.button() == mouse.button()) {
                var released = capture;
                capture = null;
                if (released.inventory != null) {
                    released.window.screen.mouseReleased(new MouseButtonEvent(-1, -1, mouse.buttonInfo()));
                } else if (!released.moving) {
                    released.window.screen.mouseReleased(released.window.local(mouse));
                }
            }
        } else if (blocked(event.getScreen(), mouse.x(), mouse.y())) {
            event.setCanceled(true);
            if (event.getScreen() instanceof AbstractContainerScreen<?> container) {
                if (container instanceof StorageScreenAccessor) {
                    container.mouseReleased(new MouseButtonEvent(-1, -1, mouse.buttonInfo()));
                }
                var drag = (FloatingContainerAccessor) container;
                drag.plasticraft$quickCrafting(false);
                drag.plasticraft$quickCraftSlots().clear();
            }
            event.getScreen().setDragging(false);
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
        var key = event.getKeyEvent();
        if (closeKey != -1 && key.key() == closeKey) {
            event.setCanceled(true);
            return;
        }
        if (event.getScreen() != root) {
            return;
        }
        Screen target = focus == null ? event.getScreen() : focus.screen;
        boolean inventoryKey = Minecraft.getInstance().options.keyInventory.isActiveAndMatches(InputConstants.getKey(key));
        if (!key.isEscape() && inventoryKey && target.getFocused() instanceof EditBox input && input.canConsumeInput()) {
            // 原版容器会把输入框未处理的字母键当成关窗键，文字仍由后续字符事件输入。
            input.keyPressed(key);
            event.setCanceled(true);
        } else if (key.isEscape() || inventoryKey && focus != null) {
            event.setCanceled(true);
            closeKey = key.key();
            dismissFocused(event.getScreen());
        } else {
            // 焦点回到宿主后，让原界面判断配方书等内嵌输入框是否占用物品栏键。
            Screen owner = KEY_OWNERS.computeIfAbsent(key.key(), ignored -> target);
            if (owner != event.getScreen()) {
                if (interactive(owner)) {
                    owner.keyPressed(key);
                }
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void keyReleased(ScreenEvent.KeyReleased.Pre event) {
        if (closeKey != -1 && event.getKeyEvent().key() == closeKey) {
            closeKey = -1;
            event.setCanceled(true);
        } else {
            // 仓储之间切换时两边可能都收到过修饰键，其余键仅由首次接收者处理。
            Screen owner = KEY_OWNERS.remove(event.getKeyEvent().key());
            if (owner != null) {
                releaseModifier(event.getScreen(), owner, event);
                for (var window : WINDOWS) {
                    if (!window.fade.closing()) {
                        releaseModifier(window.screen, owner, event);
                    }
                }
            }
            if (owner != null && owner != event.getScreen()) {
                if (interactive(owner)) {
                    owner.keyReleased(event.getKeyEvent());
                }
                event.setCanceled(true);
            }
        }
    }

    private static void releaseModifier(Screen screen, Screen owner, ScreenEvent.KeyReleased.Pre event) {
        if (screen != owner && screen instanceof StorageScreenAccessor storage && storage.plasticraft$orderKey(event.getKeyEvent().key())) {
            screen.keyReleased(event.getKeyEvent());
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void character(ScreenEvent.CharacterTyped.Pre event) {
        if (closeKey != -1) {
            event.setCanceled(true);
        } else if (event.getScreen() == root && focus != null) {
            focus.screen.charTyped(event.getCharacterEvent());
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void preedit(ScreenEvent.Preedit.Pre event) {
        if (event.getScreen() == root && focus != null) {
            focus.screen.preeditUpdated(event.getPreeditEvent());
            event.setCanceled(true);
        }
    }

    private record Capture(
        FloatingWindow window, MouseButtonEvent start, WindowBounds bounds, WindowBounds.Edge edge, boolean moving, double minimum,
        @Nullable InventoryTarget inventory
    ) {
    }
}
