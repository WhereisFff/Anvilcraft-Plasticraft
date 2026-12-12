package dev.anvilcraft.plasticraft.client.gui.screen;

import com.mojang.blaze3d.platform.NativeImage;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.client.gui.PlasticraftGuiSounds;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPattern;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.awt.Color;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;
import java.util.function.IntBinaryOperator;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

final class ImprintTextureBrowser {
    static final String PREFIX = "screen.anvilcraftplasticraft.molding.texture.";
    static final int MAX_IMAGE = 4096;
    private static final int PICKER_X = 254;
    private static final int PICKER_Y = 90;
    private static final ResourceLocation GRID = libraryTexture("16_color_overlay");
    private static final ResourceLocation SCROLL_GRID = libraryTexture("groups");
    private static final ResourceLocation SLIDER = libraryTexture("overlay_slider");
    private static final ResourceLocation PREVIEW =
        ResourceLocation.fromNamespaceAndPath(AnvilcraftPlasticraft.MOD_ID, "dynamic/imprint_import");
    private final Minecraft client = Minecraft.getInstance();
    private final Path directory = client.gameDirectory.toPath().resolve("anvilcraftplasticraft").resolve("textures");
    private final ImprintTextureFiles library = new ImprintTextureFiles(directory);
    private final Consumer<Component> message;
    private final Runnable onCropOpened;
    private List<ImprintModelTextures.Texture> sprites = List.of();
    private ItemStack source = ItemStack.EMPTY;
    private @Nullable TextureAtlasSprite atlasGeneration;
    private @Nullable NativeImage image;
    private @Nullable ImprintSelection cropSelection;
    private int selected;
    private int row;
    private long nextScrollTick;
    private boolean picker;
    private boolean dragging;
    private double sliderGrab;
    private volatile int request;
    private CompletableFuture<Void> pendingRead = CompletableFuture.completedFuture(null);
    private boolean loading;

    ImprintTextureBrowser(Consumer<Component> message, Runnable onCropOpened) {
        this.message = message;
        this.onCropOpened = onCropOpened;
    }

    private static ResourceLocation libraryTexture(String name) {
        return ResourceLocation.fromNamespaceAndPath("anvillib", "textures/gui/background/" + name + ".png");
    }

    void refresh(boolean openDirectory) {
        try {
            library.refresh();
            if (openDirectory) {
                Util.getPlatform().openFile(directory.toFile());
            }
        } catch (IOException exception) {
            failure(directory, exception);
        }
    }

    static boolean imageFile(Path path) {
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        return name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg");
    }

    boolean export(ImprintPattern pattern, String successKey) {
        try {
            Path file = writePng(directory, pattern);
            refresh(false);
            message.accept(Component.translatable(successKey, file.getFileName().toString()));
            return true;
        } catch (IOException exception) {
            AnvilcraftPlasticraft.LOGGER.warn("导出压印图到 {} 失败", directory, exception);
            message.accept(Component.translatable(PREFIX + "export_failed", exception.toString()));
            return false;
        }
    }

    static Path writePng(Path directory, ImprintPattern pattern) throws IOException {
        Files.createDirectories(directory);
        Path temporary = Files.createTempFile(directory, ".imprint-", ".tmp");
        try {
            BufferedImage image = new BufferedImage(pattern.width(), pattern.height(), BufferedImage.TYPE_INT_ARGB);
            image.setRGB(0, 0, pattern.width(), pattern.height(), pattern.pixels(), 0, pattern.width());
            if (!ImageIO.write(image, "png", temporary.toFile())) {
                throw new IOException("PNG encoder unavailable");
            }
            return ImprintTextureFiles.publish(temporary, directory.resolve("imprint.png"));
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    List<Path> files(String query) {
        return library.filtered(query);
    }

    void load(Path file, Runnable ready) {
        int token = ++request;
        loading = true;
        // 连续选择大图时串行解码，仅保留最后一次请求，限制 4K 像素缓冲区的并发占用。
        pendingRead = pendingRead.thenApplyAsync(unused -> {
            if (token != request) {
                return null;
            }
            try {
                return readImage(file).toNativeImage();
            } catch (IOException exception) {
                throw new CompletionException(exception);
            }
        }, Util.ioPool()).<Void>handleAsync((loaded, error) -> {
            if (token != request) {
                if (loaded != null) {
                    loaded.close();
                }
                return null;
            }
            loading = false;
            if (error != null) {
                failure(file, error.getCause() == null ? error : error.getCause());
                return null;
            }
            clear();
            registerPreview(loaded);
            library.select(file);
            resetCrop();
            ready.run();
            return null;
        }, client).exceptionally(error -> {
            failure(file, error.getCause() == null ? error : error.getCause());
            return null;
        });
    }

    static LoadedImage readImage(Path path) throws IOException {
        try (ImageInputStream input = ImageIO.createImageInputStream(path.toFile())) {
            return readImage(input);
        }
    }

    static LoadedImage readImage(@Nullable ImageInputStream input) throws IOException {
        if (input == null) {
            throw new IOException("Unreadable image");
        }
        var readers = ImageIO.getImageReaders(input);
        if (!readers.hasNext()) {
            throw new IOException("Unknown image format");
        }
        ImageReader reader = readers.next();
        try {
            reader.setInput(input, true, true);
            int w = reader.getWidth(0);
            int h = reader.getHeight(0);
            if (w < 1 || h < 1 || w > MAX_IMAGE || h > MAX_IMAGE) {
                throw new IOException(w + " × " + h + " (max. " + MAX_IMAGE + " × " + MAX_IMAGE + ")");
            }
            BufferedImage raster = reader.read(0);
            return new LoadedImage(w, h, raster);
        } finally {
            reader.dispose();
        }
    }

    private void failure(Path path, Throwable exception) {
        AnvilcraftPlasticraft.LOGGER.warn("读取压印贴图 {} 失败", path, exception);
        message.accept(Component.translatable(PREFIX + "failed", path.getFileName().toString(), exception.toString()));
    }

    void chooseItem(ItemStack stack) {
        clear();
        library.select(null);
        source = stack.copyWithCount(1);
        sprites = new ImprintModelTextures().find(source);
        atlasGeneration = atlasMarker();
        if (sprites.isEmpty()) {
            message.accept(Component.translatable(PREFIX + "missing"));
        } else {
            selectSprite(0);
        }
    }

    private void selectSprite(int index) {
        releasePreview();
        selected = index;
        var texture = sprites.get(index);
        var sprite = texture.sprite();
        if (sprite != null && sprite.contents().getUniqueFrames().limit(2).count() > 1) {
            // 动画图集会继续播放，预览和裁切都固定使用导入时的首帧。
            NativeImage firstFrame = new NativeImage(texture.width(), texture.height(), false);
            for (int y = 0; y < texture.height(); y++) {
                for (int x = 0; x < texture.width(); x++) {
                    firstFrame.setPixelRGBA(x, y, FastColor.ABGR32.fromArgb32(texture.pixel(x, y)));
                }
            }
            registerPreview(firstFrame);
        }
        resetCrop();
    }

    private void registerPreview(NativeImage pixels) {
        DynamicTexture texture = new DynamicTexture(pixels);
        try {
            client.getTextureManager().register(PREVIEW, texture);
        } catch (RuntimeException exception) {
            texture.close();
            throw exception;
        }
        image = pixels;
    }

    private void releasePreview() {
        if (image != null) {
            client.getTextureManager().release(PREVIEW);
            image = null;
        }
    }

    private void resetCrop() {
        cropSelection = oversized() ? new ImprintSelection(width(), height()) : null;
        if (cropSelection != null) {
            onCropOpened.run();
        }
    }

    void tick() {
        if (!source.isEmpty() && atlasMarker() != atlasGeneration) {
            chooseItem(source);
        }
    }

    private TextureAtlasSprite atlasMarker() {
        return client.getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(MissingTextureAtlasSprite.getLocation());
    }

    void clear() {
        request++;
        loading = false;
        releasePreview();
        cropSelection = null;
        source = ItemStack.EMPTY;
        sprites = List.of();
        atlasGeneration = null;
        selected = 0;
        row = 0;
        closePicker();
    }

    boolean hasPreview() {
        return image != null || !sprites.isEmpty();
    }

    boolean blocksPrint() {
        return loading || oversized();
    }

    boolean loading() {
        return loading;
    }

    boolean oversized() {
        return width() > ImprintPattern.SIZE || height() > ImprintPattern.SIZE;
    }

    int width() {
        return image != null ? image.getWidth() : sprites.isEmpty() ? 0 : sprites.get(selected).width();
    }

    int height() {
        return image != null ? image.getHeight() : sprites.isEmpty() ? 0 : sprites.get(selected).height();
    }

    int pixel(int x, int y) {
        return image == null ? sprites.get(selected).pixel(x, y) : FastColor.ABGR32.fromArgb32(image.getPixelRGBA(x, y));
    }

    @Nullable ImprintSelection cropSelection() {
        return loading ? null : cropSelection;
    }

    boolean canCrop() {
        return cropBounds(cropSelection(), width(), height()) != null;
    }

    boolean applyCrop(PlasticMoldingChamberScreen screen) {
        if (!screen.allImprintPigments()) {
            return false;
        }
        ImprintPattern pattern = crop(cropSelection(), width(), height(), this::pixel);
        if (pattern == null || !screen.importImprint(pattern.width(), pattern.height(), pattern.pixels())) {
            return false;
        }
        clear();
        return true;
    }

    static @Nullable ImprintPattern crop(@Nullable ImprintSelection selection, int width, int height, IntBinaryOperator pixel) {
        if (selection == null || selection.drawing()) {
            return null;
        }
        Rectangle bounds = cropBounds(selection, width, height);
        if (bounds == null) {
            return null;
        }
        int[] pixels = new int[bounds.width * bounds.height];
        for (int y = 0; y < bounds.height; y++) {
            for (int x = 0; x < bounds.width; x++) {
                int sx = bounds.x + x;
                int sy = bounds.y + y;
                if (selection.contains(sx, sy)) {
                    pixels[y * bounds.width + x] = pixel.applyAsInt(sx, sy);
                }
            }
        }
        return new ImprintPattern(bounds.width, bounds.height, pixels);
    }

    private static @Nullable Rectangle cropBounds(@Nullable ImprintSelection selection, int width, int height) {
        if (selection == null || !selection.active()) {
            return null;
        }
        Rectangle bounds = selection.bounds();
        if (bounds.isEmpty() || bounds.width > ImprintPattern.SIZE || bounds.height > ImprintPattern.SIZE
            || bounds.x < 0 || bounds.y < 0 || bounds.x + bounds.width > width || bounds.y + bounds.height > height) {
            return null;
        }
        return bounds;
    }

    @Nullable Path selectedFile() {
        return library.selected();
    }

    boolean pinned(Path file) {
        return library.pinned(file);
    }

    void fileAction(Path file, FileAction action) {
        try {
            switch (action) {
                case PIN -> library.togglePin(file);
                case COPY -> library.copy(file);
                case DELETE -> {
                    library.delete(file);
                    clear();
                }
                default -> throw new IllegalStateException("未知贴图文件操作 " + action);
            }
        } catch (IOException exception) {
            AnvilcraftPlasticraft.LOGGER.warn("贴图文件操作 {} 失败：{}", action, file, exception);
            message.accept(Component.translatable(PREFIX + "action_failed", file.getFileName().toString(), exception.toString()));
        }
    }

    enum FileAction {
        PIN, COPY, DELETE
    }

    void apply(PlasticMoldingChamberScreen screen) {
        if (!hasPreview() || loading) {
            return;
        }
        int w = width();
        int h = height();
        if (oversized()) {
            message.accept(Component.translatable(PREFIX + "oversized", w, h));
        } else if (!screen.allImprintPigments()) {
            message.accept(Component.translatable(PREFIX + "locked"));
        } else {
            int[] argb = new int[w * h];
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    argb[y * w + x] = pixel(x, y);
                }
            }
            screen.importImprint(w, h, argb);
        }
    }

    void renderPreview(GuiGraphics graphics, int x, int y, int areaWidth, int areaHeight) {
        if (!hasPreview()) {
            return;
        }
        double scale = Math.min((double) areaWidth / width(), (double) areaHeight / height());
        int w = Math.max(1, (int) Math.round(width() * scale));
        int h = Math.max(1, (int) Math.round(height() * scale));
        int left = x + (areaWidth - w) / 2;
        int top = y + (areaHeight - h) / 2;
        drawSource(graphics, left, top, w, h);
    }

    void drawSource(GuiGraphics graphics, int left, int top, int w, int h) {
        if (image != null) {
            MoldingGuiGraphics.withAlphaBlend(() -> graphics.blit(PREVIEW, left, top, 0, 0, w, h, w, h));
        } else if (!sprites.isEmpty()) {
            sprites.get(selected).draw(graphics, left, top, w, h);
        }
    }

    static void rainbow(GuiGraphics graphics, int x, int y, int w, int h) {
        float phase = (Util.getMillis() % 3000) / 3000f;
        for (int dy = 0; dy < h; dy += 2) {
            for (int dx = 0; dx < w; dx += 2) {
                int rgb = Color.HSBtoRGB(phase + dx * 0.05f + dy * 0.025f, 0.85f, 1f);
                graphics.fill(x + dx, y + dy, x + Math.min(w, dx + 2), y + Math.min(h, dy + 2), 0xA0000000 | (rgb & 0xFFFFFF));
            }
        }
    }

    void togglePicker() {
        if (sprites.size() < 2) {
            message.accept(Component.translatable(PREFIX + "single"));
        } else {
            picker = !picker;
            dragging = false;
        }
    }

    boolean closePicker() {
        boolean wasOpen = picker;
        picker = false;
        dragging = false;
        return wasOpen;
    }

    boolean pickerOpen() {
        return picker;
    }

    private int maxRow() {
        return Math.max(0, (sprites.size() + 3) / 4 - 4);
    }

    void renderPicker(GuiGraphics graphics, int originX, int originY, int mouseX, int mouseY) {
        if (!picker) {
            return;
        }
        int left = originX + PICKER_X;
        int top = originY + PICKER_Y;
        int w = maxRow() > 0 ? 85 : 78;
        graphics.flush();
        graphics.blit(w == 85 ? SCROLL_GRID : GRID, left, top, 0, 0, w, 80, w, 80);
        for (int cell = 0; cell < Math.min(16, sprites.size() - row * 4); cell++) {
            int x = left + 4 + cell % 4 * 18;
            int y = top + 4 + cell / 4 * 18;
            int index = row * 4 + cell;
            sprites.get(index).draw(graphics, x, y, 16, 16);
            if (index == selected || (mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 16)) {
                graphics.fill(x, y, x + 16, y + 16, 0x66FFFFFF);
            }
        }
        if (maxRow() > 0) {
            graphics.blit(SLIDER, left + 77, top + sliderTop(),
                dragging ? 4 : 0, 0, 4, 12, 8, 12);
        }
    }

    private int sliderTop() {
        return 4 + Math.round(58f * row / Math.max(1, maxRow()));
    }

    boolean clickPicker(double x, double y, int button) {
        if (!picker) {
            return false;
        }
        x -= PICKER_X;
        y -= PICKER_Y;
        if (x < 0 || x >= (maxRow() > 0 ? 85 : 78) || y < 0 || y >= 80) {
            closePicker();
            return true;
        }
        if (button != 0) {
            return true;
        }
        if (maxRow() > 0 && x >= 76 && x < 83) {
            dragging = true;
            sliderGrab = y >= sliderTop() && y < sliderTop() + 12 ? y - sliderTop() : 6;
            drag(y + PICKER_Y);
        } else if (x >= 3 && x < 75 && y >= 3 && y < 75) {
            int index = row * 4 + ((int) y - 3) / 18 * 4 + ((int) x - 3) / 18;
            if (index < sprites.size()) {
                if (index != selected) {
                    selectSprite(index);
                }
                closePicker();
            }
        }
        return true;
    }

    boolean drag(double y) {
        if (dragging) {
            scrollTo((int) Math.round((y - PICKER_Y - 4 - sliderGrab) * maxRow() / 58));
        }
        return dragging;
    }

    boolean release() {
        boolean wasDragging = dragging;
        dragging = false;
        return wasDragging;
    }

    boolean scroll(double amount) {
        if (picker) {
            scrollTo(row - (int) Math.signum(amount));
        }
        return picker;
    }

    private void scrollTo(int requestedRow) {
        int next = Math.clamp(requestedRow, 0, maxRow());
        if (next == row) {
            return;
        }
        row = next;
        long now = Util.getMillis();
        if (now >= nextScrollTick) {
            PlasticraftGuiSounds.tick(1.12f, 0.25f);
            nextScrollTick = now + 50;
        }
    }

    record LoadedImage(int width, int height, BufferedImage preview) {
        NativeImage toNativeImage() {
            NativeImage nativeImage = new NativeImage(width, height, false);
            int[] row = new int[width];
            for (int y = 0; y < height; y++) {
                preview.getRGB(0, y, width, 1, row, 0, width);
                for (int x = 0; x < width; x++) {
                    nativeImage.setPixelRGBA(x, y, FastColor.ABGR32.fromArgb32(row[x]));
                }
            }
            return nativeImage;
        }
    }
}
