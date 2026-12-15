package dev.anvilcraft.plasticraft.client.gui.floating;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.mojang.logging.LogUtils;
import net.minecraft.util.Util;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.concurrent.CompletableFuture;

/** 仅在客户端记录布局，按最近关闭的顺序保留有限数量的物品与子窗口。 */
final class WindowLayouts {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new Gson();
    private static final int LIMIT = 256;
    private final Path file;
    private final LinkedHashMap<String, Saved> entries = new LinkedHashMap<>();
    private CompletableFuture<Void> writing = CompletableFuture.completedFuture(null);
    private boolean dirty;

    WindowLayouts(Path file) {
        this.file = file;
        if (!Files.isRegularFile(file)) {
            return;
        }
        try (var reader = Files.newBufferedReader(file)) {
            Saved[] saved = GSON.fromJson(reader, Saved[].class);
            if (saved != null) {
                for (var entry : saved) {
                    if (entry != null && entry.valid()) {
                        this.put(entry);
                    }
                }
            }
        } catch (IOException | JsonParseException exception) {
            LOGGER.warn("无法读取浮窗布局 {}", file, exception);
        }
    }

    WindowBounds restore(String key, WindowBounds initial, int width, int height) {
        Saved saved = this.entries.get(key);
        if (saved == null || saved.bounds.width() != initial.width() || saved.bounds.height() != initial.height()) {
            return initial;
        }
        return resize(saved.bounds, saved.width, saved.height, width, height);
    }

    private static WindowBounds resize(WindowBounds bounds, int oldWidth, int oldHeight, int width, int height) {
        if (oldWidth == width && oldHeight == height && bounds.x() < width - 8 && bounds.y() < height - 8
            && bounds.x() + bounds.width() * bounds.scale() > 8 && bounds.y() + bounds.height() * bounds.scale() > 8) {
            return bounds;
        }
        // 所有窗口围绕同一屏幕中心等比变换，避免相邻的支架子窗在缩屏后互相覆盖。
        double ratio = Math.min((double) width / oldWidth, (double) height / oldHeight);
        double scale = Math.min(bounds.scale() * ratio, Math.min((double) width / bounds.width(), (double) height / bounds.height()));
        double w = bounds.width() * scale;
        double h = bounds.height() * scale;
        double x = Math.clamp((bounds.centerX() - oldWidth / 2d) * ratio + (width - w) / 2, 0, Math.max(0, width - w));
        double y = Math.clamp((bounds.centerY() - oldHeight / 2d) * ratio + (height - h) / 2, 0, Math.max(0, height - h));
        return new WindowBounds(x, y, bounds.width(), bounds.height(), scale);
    }

    void remember(String key, WindowBounds bounds, int width, int height, boolean moved) {
        // 自动适配后的坐标不能覆盖手动布局，否则反复改变长宽比会让窗口越变越小。
        Saved previous = this.entries.get(key);
        if (!moved && previous != null && previous.bounds.width() == bounds.width() && previous.bounds.height() == bounds.height()) {
            return;
        }
        Saved entry = new Saved(key, bounds, width, height);
        if (entry.valid() && !entry.equals(previous)) {
            this.put(entry);
            this.dirty = true;
        }
    }

    private void put(Saved entry) {
        this.entries.putLast(entry.key, entry);
        if (this.entries.size() > LIMIT) {
            this.entries.pollFirstEntry();
        }
    }

    CompletableFuture<Void> save() {
        if (this.dirty) {
            this.dirty = false;
            var snapshot = this.entries.values().toArray(Saved[]::new);
            // 快速切换物品时按关窗顺序写入，防止较早的异步任务覆盖新位置。
            this.writing = this.writing.thenRunAsync(() -> this.write(snapshot), Util.ioPool());
        }
        return this.writing;
    }

    private void write(Saved[] snapshot) {
        try {
            Path temporary = Files.createTempFile(this.file.getParent(), ".windows-", ".tmp");
            try {
                Files.writeString(temporary, GSON.toJson(snapshot));
                try {
                    Files.move(temporary, this.file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException unsupported) {
                    Files.move(temporary, this.file, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(temporary);
            }
        } catch (IOException exception) {
            LOGGER.warn("无法保存浮窗布局 {}", this.file, exception);
        }
    }

    private record Saved(String key, WindowBounds bounds, int width, int height) {
        private boolean valid() {
            return this.key != null && !this.key.isEmpty() && this.width > 0 && this.height > 0 && this.bounds != null
                && Double.isFinite(this.bounds.x()) && Double.isFinite(this.bounds.y())
                && this.bounds.width() > 0 && this.bounds.height() > 0 && this.bounds.scale() > 0
                && Double.isFinite(this.bounds.width() * this.bounds.scale()) && Double.isFinite(this.bounds.height() * this.bounds.scale());
        }
    }
}
