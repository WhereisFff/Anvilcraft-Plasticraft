package dev.anvilcraft.plasticraft.client.gui.screen;

import com.mojang.blaze3d.platform.NativeImage;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.inventory.PlasticMoldingChamberMenu;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPalette;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPattern;
import dev.anvilcraft.plasticraft.network.MoldingImprintPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.world.item.DyeColor;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

import java.awt.Rectangle;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

final class ImprintCanvas {
    static final int SIZE = ImprintPattern.SIZE;
    static final int MIN_ERASER_RADIUS = 0;
    static final int MAX_ERASER_RADIUS = SIZE / 2;
    private static final EditorMemory MEMORY = new EditorMemory();
    private final PlasticMoldingChamberMenu menu;
    private final ArrayDeque<int[]> undo = new ArrayDeque<>();
    private final ArrayDeque<int[]> redo = new ArrayDeque<>();
    private int[] pixels = new int[SIZE * SIZE];
    private final ResourceLocation textureId;
    private final int[] uploadedPixels = new int[SIZE * SIZE];
    private @Nullable DynamicTexture texture;
    private boolean wallpaper;
    private boolean dirty;
    private long generation;
    private long responseGeneration;
    private ImprintPattern authoritative = ImprintPattern.EMPTY;
    private boolean authoritativeWallpaper;
    private @Nullable ImprintPattern submitted;
    private @Nullable ImprintPattern rejectedDraft;
    private @Nullable Runnable syncedAction;
    private boolean submittedWallpaper;
    private @Nullable Tool tool;
    private int colorVersion;
    private int @Nullable [] strokeStart;
    private int lastX;
    private int lastY;
    private int anchorX;
    private int anchorY;
    private ImprintSelection selection = new ImprintSelection(SIZE, SIZE);
    private @Nullable FloatingSelection floating;
    private boolean movingSelection;

    ImprintCanvas(PlasticMoldingChamberMenu menu) {
        this.menu = menu;
        this.textureId = ResourceLocation.fromNamespaceAndPath(AnvilcraftPlasticraft.MOD_ID,
            "dynamic/imprint/" + menu.sessionId() + "/canvas");
        reset();
    }

    void reset() {
        if (this.menu.imprinting()) {
            validateColors();
        }
        resetDrawing();
    }

    @Nullable ImprintPattern takeRejectedDraft() {
        ImprintPattern draft = this.rejectedDraft;
        this.rejectedDraft = null;
        return draft;
    }

    private void resetDrawing() {
        if (busy() || hasFloating()) {
            ImprintPattern draft = new ImprintPattern(SIZE, SIZE, displayPixels());
            if (!draft.equals(this.menu.imprintPattern()) || this.wallpaper != this.menu.imprintWallpaper()) {
                this.rejectedDraft = draft;
            }
        }
        this.generation = this.menu.imprintSnapshotGeneration();
        this.responseGeneration = this.menu.imprintResponseGeneration();
        this.authoritative = this.menu.imprintPattern();
        this.authoritativeWallpaper = this.menu.imprintWallpaper();
        this.pixels = expand(this.authoritative);
        this.wallpaper = this.authoritativeWallpaper;
        this.submitted = null;
        this.syncedAction = null;
        this.dirty = false;
        this.strokeStart = null;
        this.floating = null;
        this.movingSelection = false;
        this.selection.clear();
        this.undo.clear();
        this.redo.clear();
    }

    void synchronize() {
        if (!this.menu.modelEditable() && (busy() || hasFloating())) {
            resetDrawing();
        }
        if (this.generation != this.menu.imprintSnapshotGeneration()) {
            this.generation = this.menu.imprintSnapshotGeneration();
            ImprintPattern server = this.menu.imprintPattern();
            boolean serverWallpaper = this.menu.imprintWallpaper();
            boolean response = this.responseGeneration != this.menu.imprintResponseGeneration();
            this.responseGeneration = this.menu.imprintResponseGeneration();
            // 资源槽等操作也会回传原画布，旧快照不能取消尚未得到压印响应的笔画。
            if (response || !server.equals(this.authoritative) || serverWallpaper != this.authoritativeWallpaper
                || !this.menu.modelEditable()) {
                if (this.submitted == null || !this.submitted.equals(server) || this.submittedWallpaper != serverWallpaper
                    || !this.menu.modelEditable()) {
                    resetDrawing();
                } else {
                    this.authoritative = server;
                    this.authoritativeWallpaper = serverWallpaper;
                    this.submitted = null;
                }
            }
        }
        validateColors();
        if (this.dirty && this.submitted == null && this.strokeStart == null && this.menu.modelEditable()) {
            ImprintPattern pattern = new ImprintPattern(SIZE, SIZE, this.pixels);
            this.dirty = false;
            if (!pattern.equals(this.menu.imprintPattern()) || this.wallpaper != this.menu.imprintWallpaper()) {
                this.submitted = pattern;
                this.submittedWallpaper = this.wallpaper;
                PacketDistributor.sendToServer(new MoldingImprintPacket(
                    this.menu.chamberPos(), this.menu.sessionId(), this.menu.revision(), pattern, this.wallpaper
                ));
            }
        }
        Runnable action = this.syncedAction;
        if (action != null && !busy()) {
            this.syncedAction = null;
            action.run();
        }
    }

    // 磁盘和机器操作使用服务端修订号，必须等画布提交得到确认。
    boolean readyForMachineAction() {
        return !this.menu.imprinting() || !busy();
    }

    void afterSync(Runnable action) {
        if (readyForMachineAction()) {
            action.run();
        } else {
            this.syncedAction = action;
        }
    }

    boolean awaitingAction() {
        return this.syncedAction != null;
    }

    boolean busy() {
        return this.dirty || drawing() || this.submitted != null;
    }

    boolean wallpaper() {
        return this.wallpaper;
    }

    void chooseProduct(boolean asWallpaper) {
        if (asWallpaper != this.wallpaper) {
            commitFloating();
            this.wallpaper = asWallpaper;
            this.dirty = true;
            synchronize();
        }
    }

    boolean hasInk() {
        return Arrays.stream(displayPixels()).anyMatch(pixel -> pixel != 0);
    }

    private int[] displayPixels() {
        return this.floating == null ? this.pixels : this.floating.preview;
    }

    private static int[] expand(ImprintPattern pattern) {
        int[] result = new int[SIZE * SIZE];
        int[] source = pattern.pixels();
        for (int y = 0; y < pattern.height(); y++) {
            System.arraycopy(source, y * pattern.width(), result, y * SIZE, pattern.width());
        }
        return result;
    }

    void importImage(ImprintPattern pattern) {
        commitFloating();
        int[] previous = this.pixels;
        this.pixels = expand(pattern);
        this.selection.clear();
        changed(previous);
    }

    boolean allowsColor(int argb) {
        return ImprintPalette.allowsColor(argb, this.menu.imprintMaterial(),
            this.menu.imprintBaseColor(), this.menu.pigmentMask());
    }

    private boolean canPaintColor(int argb) {
        return argb != 0 && allowsColor(argb);
    }

    private void validateColors() {
        int mask = this.menu.effectivePigmentMask();
        if (mask == 0) {
            return;
        }
        if (!canPaintColor(primaryColor())) {
            DyeColor base = this.menu.imprintBaseColor();
            DyeColor first = base != null ? base : DyeColor.byId(Integer.numberOfTrailingZeros(mask));
            MEMORY.primaryColor.setRgb(ImprintPalette.representativeColor(first));
            this.colorVersion++;
        }
        if (!canPaintColor(secondaryColor())) {
            resetSecondaryColor();
            this.colorVersion++;
        }
    }

    private void resetSecondaryColor() {
        float value = MEMORY.primaryColor.value;
        float contrast = 0f;
        DyeColor base = this.menu.imprintBaseColor();
        int mask = this.menu.pigmentMask();
        for (int i = 0; i <= 16; i++) {
            float candidate = i / 16f;
            float difference = Math.abs(candidate - MEMORY.primaryColor.value);
            int rgb = ImprintPalette.hsvToRgb(MEMORY.primaryColor.hue, MEMORY.primaryColor.saturation, candidate);
            if (difference > contrast && ImprintPalette.isDyeUnlocked(ImprintPalette.ownerDye(rgb), base, mask)) {
                value = candidate;
                contrast = difference;
            }
        }
        MEMORY.secondaryColor.setHsv(MEMORY.primaryColor.hue, MEMORY.primaryColor.saturation, value);
    }

    private Swatch activeColor() {
        return MEMORY.editingSecondary ? MEMORY.secondaryColor : MEMORY.primaryColor;
    }

    int color() {
        return activeColor().rgb;
    }

    int primaryColor() {
        return MEMORY.primaryColor.rgb;
    }

    int secondaryColor() {
        return MEMORY.secondaryColor.rgb;
    }

    float hue() {
        return activeColor().hue;
    }

    float saturation() {
        return activeColor().saturation;
    }

    float value() {
        return activeColor().value;
    }

    int colorVersion() {
        return this.colorVersion;
    }

    boolean editingSecondary() {
        return MEMORY.editingSecondary;
    }

    void setEditingSecondary(boolean secondary) {
        if (MEMORY.editingSecondary != secondary) {
            MEMORY.editingSecondary = secondary;
            this.colorVersion++;
        }
    }

    void swapColors() {
        Swatch previousPrimary = MEMORY.primaryColor;
        MEMORY.primaryColor = MEMORY.secondaryColor;
        MEMORY.secondaryColor = previousPrimary;
        this.colorVersion++;
    }

    boolean setRgb(int argb) {
        if (argb == 0 || !allowsColor(argb)) {
            return false;
        }
        activeColor().setRgb(argb);
        this.colorVersion++;
        return true;
    }

    boolean setHsv(float hue, float saturation, float value) {
        int rgb = ImprintPalette.hsvToRgb(hue, saturation, value);
        if (!allowsColor(rgb)) {
            return false;
        }
        activeColor().setHsv(hue, saturation, value);
        this.colorVersion++;
        return true;
    }

    List<Integer> colorHistory() {
        return MEMORY.historyView;
    }

    void rememberColor() {
        rememberColor(color());
    }

    private void rememberColor(int color) {
        if ((!MEMORY.colorHistory.isEmpty() && MEMORY.colorHistory.getFirst() == color) || !canPaintColor(color)) {
            return;
        }
        MEMORY.colorHistory.remove(Integer.valueOf(color));
        if (MEMORY.colorHistory.size() == 10) {
            MEMORY.colorHistory.removeLast();
        }
        MEMORY.colorHistory.addFirst(color);
    }

    private void pickPixel(int pixel) {
        if (pixel != 0) {
            if (setRgb(pixel)) {
                rememberColor();
            } else {
                this.menu.showTitleMessage(Component.translatable(
                    "message.anvilcraftplasticraft.molding.imprint_palette_locked"));
            }
        }
    }

    @Nullable Tool tool() {
        return this.tool;
    }

    void chooseTool(@Nullable Tool value) {
        if (this.tool != value) {
            finish();
        }
        if (value != null && value != Tool.SELECTION) {
            commitFloating();
        }
        this.tool = value;
    }

    boolean gradient() {
        return MEMORY.gradient;
    }

    void setGradient(boolean value) {
        finish();
        commitFloating();
        MEMORY.gradient = value;
    }

    int eraserRadius() {
        return MEMORY.eraserRadius;
    }

    void setEraserRadius(int value) {
        MEMORY.eraserRadius = Math.clamp(value, MIN_ERASER_RADIUS, MAX_ERASER_RADIUS);
    }

    SelectionMode selectionMode() {
        return MEMORY.selectionMode;
    }

    ImprintSelection selection() {
        return this.selection;
    }

    boolean hasSelection() {
        return this.selection.active() || hasFloating();
    }

    boolean hasFloating() {
        return this.floating != null;
    }

    boolean movingSelection() {
        return this.movingSelection;
    }

    boolean canDragSelectionAt(int x, int y) {
        return (hasFloating() || this.tool == null || this.tool == Tool.SELECTION)
            && this.selection.active() && this.selection.contains(x, y);
    }

    void setSelectionMode(SelectionMode mode) {
        finish();
        MEMORY.selectionMode = mode;
    }

    void begin(int x, int y) {
        finish();
        validateColors();
        this.lastX = this.anchorX = x;
        this.lastY = this.anchorY = y;
        if (canDragSelectionAt(x, y)) {
            if (this.floating == null) {
                Clipboard content = captureSelection();
                int[] base = this.pixels.clone();
                clearSelectedPixels(base);
                beginFloating(content, base, content.sourceX, content.sourceY);
            }
            this.movingSelection = true;
            return;
        }
        commitFloating();
        if (this.tool == null) {
            return;
        }
        this.strokeStart = this.pixels.clone();
        switch (this.tool) {
            case SELECTION -> this.selection.begin(MEMORY.selectionMode, (px, py) -> this.pixels[py * SIZE + px], x, y);
            case PICKER -> {
                pickPixel(this.pixels[y * SIZE + x]);
                finish();
            }
            case FILL -> {
                if (!MEMORY.gradient) {
                    fill(x, y);
                }
            }
            case BRUSH, ERASER -> {
                if (this.tool == Tool.ERASER || canPaintColor(color())) {
                    paint(x, y);
                }
            }
            default -> throw new IllegalStateException("未知画布工具 " + this.tool);
        }
    }

    void drag(int x, int y, boolean proportional, boolean centered) {
        if (this.movingSelection && this.floating != null) {
            if (x != this.lastX || y != this.lastY) {
                this.floating.moveTo(this.floating.offsetX + x - this.lastX, this.floating.offsetY + y - this.lastY, this.selection);
                this.lastX = x;
                this.lastY = y;
            }
            return;
        }
        if (this.selection.drawing()) {
            this.selection.drag(x, y, proportional, centered);
            return;
        }
        if (this.strokeStart == null) {
            return;
        }
        if (this.tool == Tool.FILL) {
            if (MEMORY.gradient && (x != this.lastX || y != this.lastY)) {
                paintGradient(x, y);
            }
        } else if (this.tool == Tool.ERASER || this.tool == Tool.BRUSH && canPaintColor(color())) {
            // 熔体可能在拖动中改变，只在每次输入时校验一次整段笔迹。
            int dx = x - this.lastX;
            int dy = y - this.lastY;
            int length = Math.max(Math.abs(dx), Math.abs(dy));
            for (int i = 1; i <= length; i++) {
                paint(this.lastX + Math.round((float) dx * i / length), this.lastY + Math.round((float) dy * i / length));
            }
        }
        this.lastX = x;
        this.lastY = y;
    }

    boolean drawing() {
        return this.strokeStart != null || this.selection.drawing();
    }

    void finish() {
        this.movingSelection = false;
        this.selection.finish();
        int[] previous = this.strokeStart;
        this.strokeStart = null;
        if (previous != null) {
            changed(previous);
        }
    }

    void deselect() {
        commitFloating();
        this.selection.clear();
    }

    void selectAll() {
        commitFloating();
        this.selection.all();
    }

    static void eraseCircle(int[] pixels, ImprintSelection selection, int x, int y, int radius) {
        for (int py = Math.max(0, y - radius); py <= Math.min(SIZE - 1, y + radius); py++) {
            for (int px = Math.max(0, x - radius); px <= Math.min(SIZE - 1, x + radius); px++) {
                int dx = px - x;
                int dy = py - y;
                if (dx * dx + dy * dy <= radius * radius && selection.contains(px, py)) {
                    pixels[py * SIZE + px] = 0;
                }
            }
        }
    }

    private void paint(int x, int y) {
        if (this.tool == Tool.ERASER) {
            eraseCircle(this.pixels, this.selection, x, y, MEMORY.eraserRadius);
        } else if (this.selection.contains(x, y)) {
            int index = y * SIZE + x;
            int ink = color();
            if (this.pixels[index] != ink) {
                this.pixels[index] = ink;
                rememberColor(ink);
            }
        }
    }

    private void fill(int x, int y) {
        int target = color();
        if (!canPaintColor(target) || target == this.pixels[y * SIZE + x]) {
            return;
        }
        BitSet connected = this.selection.connected((px, py) -> this.pixels[py * SIZE + px], x, y);
        for (int i = connected.nextSetBit(0); i >= 0; i = connected.nextSetBit(i + 1)) {
            this.pixels[i] = target;
        }
        if (!connected.isEmpty()) {
            rememberColor();
        }
    }

    private void paintGradient(int endX, int endY) {
        int dx = endX - this.anchorX;
        int dy = endY - this.anchorY;
        int steps = Math.max(Math.abs(dx), Math.abs(dy));
        validateColors();
        if (steps == 0 || !canPaintColor(primaryColor()) || !canPaintColor(secondaryColor())) {
            if (this.strokeStart != null) {
                System.arraycopy(this.strokeStart, 0, this.pixels, 0, this.pixels.length);
            }
            return;
        }
        int[] colors = gradientColors(primaryColor(), secondaryColor(), steps);
        int denominator = dx * dx + dy * dy;
        boolean painted = false;
        for (int py = 0; py < SIZE; py++) {
            for (int px = 0; px < SIZE; px++) {
                if (this.selection.contains(px, py)) {
                    int projection = (px - this.anchorX) * dx + (py - this.anchorY) * dy;
                    int step = Math.clamp(Math.round((float) steps * projection / denominator), 0, steps);
                    int index = py * SIZE + px;
                    painted |= this.pixels[index] != colors[step];
                    this.pixels[index] = colors[step];
                }
            }
        }
        if (painted) {
            rememberColor(secondaryColor());
            rememberColor(primaryColor());
        }
    }

    private int[] gradientColors(int start, int end, int steps) {
        int[] colors = new int[steps + 1];
        colors[0] = start;
        // 采样间隔至多为一个 RGB 通道色阶，短笔画也能吸附到两个像素之间的合法边界色。
        int stride = this.menu.effectivePigmentMask() == ImprintPalette.ALL_PIGMENTS ? 1 : Math.ceilDiv(255, steps);
        int samples = steps * stride;
        int lastIndex = 0;
        int lastColor = start;
        for (int i = 1; i <= samples; i++) {
            int rgb = interpolateColor(start, end, i, samples);
            if (!allowsColor(rgb)) {
                continue;
            }
            for (int step = lastIndex / stride + 1; step <= i / stride; step++) {
                int position = step * stride;
                colors[step] = position - lastIndex <= i - position ? lastColor : rgb;
            }
            lastIndex = i;
            lastColor = rgb;
        }
        return colors;
    }

    private static int interpolateColor(int start, int end, int step, int steps) {
        int rgb = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int from = start >>> shift & 255;
            int to = end >>> shift & 255;
            rgb |= (from * (steps - step) + to * step + steps / 2) / steps << shift;
        }
        return rgb;
    }

    private void changed(int[] previous) {
        if (Arrays.equals(previous, this.pixels)) {
            return;
        }
        recordChange(previous);
    }

    private static void pushHistory(ArrayDeque<int[]> history, int[] pixels) {
        while (history.size() >= 32) {
            history.removeFirst();
        }
        history.addLast(pixels);
    }

    private void recordChange(int[] previous) {
        pushHistory(this.undo, previous);
        this.redo.clear();
        this.dirty = true;
        synchronize();
    }

    boolean canUndo() {
        return !this.undo.isEmpty();
    }

    void undo(boolean forward) {
        if (this.floating != null && !forward) {
            this.redo.clear();
            pushHistory(this.redo, this.floating.preview);
            cancelFloating();
            return;
        }
        commitFloating();
        ArrayDeque<int[]> source = forward ? this.redo : this.undo;
        if (!source.isEmpty()) {
            pushHistory(forward ? this.undo : this.redo, this.pixels);
            this.pixels = source.removeLast();
            this.dirty = true;
            synchronize();
        }
    }

    void copyDraft(ImprintPattern draft) {
        BitSet mask = new BitSet(SIZE * SIZE);
        mask.set(0, SIZE * SIZE);
        MEMORY.clipboard = new Clipboard(draft, mask, 0, 0);
    }

    boolean canPaste() {
        return MEMORY.clipboard != null;
    }

    void copy() {
        if (this.floating != null) {
            MEMORY.clipboard = this.floating.atCurrentPosition();
        } else if (this.selection.active()) {
            MEMORY.clipboard = captureSelection();
        }
    }

    private Clipboard captureSelection() {
        Rectangle bounds = this.selection.bounds();
        int width = bounds.width;
        int height = bounds.height;
        int[] copy = new int[width * height];
        BitSet mask = new BitSet(copy.length);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (this.selection.contains(x + bounds.x, y + bounds.y)) {
                    int index = y * width + x;
                    copy[index] = this.pixels[(y + bounds.y) * SIZE + x + bounds.x];
                    mask.set(index);
                }
            }
        }
        return new Clipboard(new ImprintPattern(width, height, copy), mask, bounds.x, bounds.y);
    }

    private void clearSelectedPixels(int[] target) {
        for (int i = 0; i < target.length; i++) {
            if (this.selection.contains(i % SIZE, i / SIZE)) {
                target[i] = 0;
            }
        }
    }

    void cut() {
        if (!hasSelection()) {
            return;
        }
        copy();
        eraseSelection();
        this.selection.clear();
    }

    void eraseSelection() {
        if (this.floating != null) {
            // 移动时底图已挖去源选区，粘贴时底图完整保留，透明孔洞下的颜色无需重算。
            FloatingSelection layer = this.floating;
            this.pixels = layer.baseCanvas;
            this.floating = null;
            this.movingSelection = false;
            this.selection.clear();
            changed(layer.undoSnapshot);
            return;
        }
        int[] previous = this.pixels.clone();
        clearSelectedPixels(this.pixels);
        changed(previous);
    }

    void clearCanvas() {
        finish();
        commitFloating();
        int[] previous = this.pixels;
        this.pixels = new int[SIZE * SIZE];
        changed(previous);
    }

    void paste() {
        Clipboard content = MEMORY.clipboard;
        if (content == null) {
            return;
        }
        commitFloating();
        Rectangle bounds = this.selection.bounds();
        int maxX = SIZE - content.image.width();
        int maxY = SIZE - content.image.height();
        boolean fits = this.selection.active() && bounds.x <= maxX && bounds.y <= maxY;
        beginFloating(content, this.pixels, fits ? bounds.x : maxX / 2, fits ? bounds.y : maxY / 2);
    }

    private void beginFloating(Clipboard content, int[] baseCanvas, int offsetX, int offsetY) {
        FloatingSelection layer = new FloatingSelection(content, baseCanvas, this.pixels, this.selection);
        this.floating = layer;
        this.selection = new ImprintSelection(SIZE, SIZE);
        layer.moveTo(offsetX, offsetY, this.selection);
    }

    void commitFloating() {
        FloatingSelection layer = this.floating;
        if (layer != null) {
            this.floating = null;
            this.movingSelection = false;
            this.pixels = layer.preview;
            recordChange(layer.undoSnapshot);
        }
    }

    void cancelFloating() {
        FloatingSelection layer = this.floating;
        if (layer != null) {
            this.floating = null;
            this.movingSelection = false;
            this.pixels = layer.undoSnapshot;
            this.selection = layer.previousSelection;
        }
    }

    void render(GuiGraphics graphics, int x, int y, int scale) {
        int side = SIZE * scale;
        int[] display = displayPixels();
        if (this.texture == null || !Arrays.equals(this.uploadedPixels, display)) {
            uploadCanvas(display);
        }
        graphics.blit(this.textureId, x, y, 0, 0, side, side, side, side);
        for (int offset = 16 * scale; offset < side; offset += 16 * scale) {
            graphics.fill(x + offset, y, x + offset + 1, y + side, 0x886E97C5);
            graphics.fill(x, y + offset, x + side, y + offset + 1, 0x886E97C5);
        }
        graphics.renderOutline(x - 1, y - 1, side + 2, side + 2, 0xFF89929E);
    }

    private void uploadCanvas(int[] display) {
        int[] previous = this.texture == null ? null : this.uploadedPixels;
        if (this.texture == null) {
            DynamicTexture created = new DynamicTexture(SIZE, SIZE, false);
            try {
                Minecraft.getInstance().getTextureManager().register(this.textureId, created);
            } catch (RuntimeException exception) {
                created.close();
                throw exception;
            }
            this.texture = created;
        }
        updateImage(Objects.requireNonNull(this.texture.getPixels()), display, previous);
        this.texture.upload();
        System.arraycopy(display, 0, this.uploadedPixels, 0, display.length);
    }

    static void updateImage(NativeImage image, int[] display, int @Nullable [] previous) {
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                int index = y * SIZE + x;
                int color = display[index];
                if (previous != null && previous[index] == color) {
                    continue;
                }
                int background = ((x / 4 + y / 4) & 1) == 0 ? 0xFF484C53 : 0xFF555A62;
                int opaque = FastColor.ARGB32.lerp(FastColor.ARGB32.alpha(color) / 255f, background, color | 0xFF000000);
                image.setPixelRGBA(x, y, FastColor.ABGR32.fromArgb32(opaque));
            }
        }
    }

    void close() {
        if (this.texture != null) {
            Minecraft.getInstance().getTextureManager().release(this.textureId);
            this.texture = null;
        }
    }

    enum Tool {
        BRUSH, FILL, ERASER, PICKER, SELECTION
    }

    enum SelectionMode {
        RECTANGLE, LASSO, WAND, SAME_COLOR
    }

    private static final class EditorMemory {
        private Swatch primaryColor = new Swatch();
        private Swatch secondaryColor = new Swatch();
        private boolean editingSecondary;
        private final List<Integer> colorHistory = new ArrayList<>(10);
        private final List<Integer> historyView = Collections.unmodifiableList(this.colorHistory);
        private SelectionMode selectionMode = SelectionMode.RECTANGLE;
        private boolean gradient;
        private int eraserRadius = MIN_ERASER_RADIUS;
        private @Nullable Clipboard clipboard;
    }

    private static final class Swatch {
        private int rgb;
        private float hue;
        private float saturation;
        private float value;

        private void setRgb(int argb) {
            float[] hsv = ImprintPalette.rgbToHsv(argb);
            // 黑色无法反推出饱和度，所有无彩色也无法反推出色相。
            if (hsv[2] > 0f) {
                this.saturation = hsv[1];
            }
            if (hsv[1] > 0f) {
                this.hue = hsv[0];
            }
            this.value = hsv[2];
            this.rgb = argb;
        }

        private void setHsv(float hue, float saturation, float value) {
            this.hue = hue;
            this.saturation = saturation;
            this.value = value;
            this.rgb = ImprintPalette.hsvToRgb(hue, saturation, value);
        }
    }

    private record Clipboard(ImprintPattern image, BitSet mask, int sourceX, int sourceY) {
    }

    private static final class FloatingSelection {
        private final Clipboard content;
        private final int[] baseCanvas;
        private final int[] undoSnapshot;
        private final ImprintSelection previousSelection;
        private final int[] preview = new int[SIZE * SIZE];
        private int offsetX;
        private int offsetY;

        private FloatingSelection(Clipboard content, int[] baseCanvas, int[] undoSnapshot, ImprintSelection previousSelection) {
            this.content = content;
            this.baseCanvas = baseCanvas;
            this.undoSnapshot = undoSnapshot;
            this.previousSelection = previousSelection;
        }

        private void moveTo(int x, int y, ImprintSelection selection) {
            this.offsetX = x;
            this.offsetY = y;
            ImprintPattern image = this.content.image;
            selection.project(this.content.mask, image.width(), x, y);
            System.arraycopy(this.baseCanvas, 0, this.preview, 0, this.preview.length);
            for (int py = Math.max(0, y); py < Math.min(SIZE, y + image.height()); py++) {
                for (int px = Math.max(0, x); px < Math.min(SIZE, x + image.width()); px++) {
                    int color = image.argb(px - x, py - y);
                    if (color != 0 && this.content.mask.get((py - y) * image.width() + px - x)) {
                        this.preview[py * SIZE + px] = color;
                    }
                }
            }
        }

        private Clipboard atCurrentPosition() {
            return new Clipboard(this.content.image, this.content.mask, this.offsetX, this.offsetY);
        }
    }
}
