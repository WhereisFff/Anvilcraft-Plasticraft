package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.FastColor;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.jspecify.annotations.Nullable;

import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** 实体、方块和物品共用图集页。已提交的局部网格持有区域，直到顶点不再使用该区域才允许复写。 */
public final class StickerAtlas implements ResourceManagerReloadListener {
    public static final StickerAtlas INSTANCE = new StickerAtlas(1024, new GpuTextures());
    private final int size;
    private final Textures textures;
    private final List<Page> pages = new ArrayList<>();
    private final Map<StickerRaster, Allocation> regions = new HashMap<>();
    private final ReferenceQueue<Region> unused = new ReferenceQueue<>();
    private int ticks;

    StickerAtlas(int size, Textures textures) {
        this.size = size;
        this.textures = textures;
    }

    record Region(ResourceLocation texture, int x, int y, int width, int height, int size) {
        float mapU(double value) {
            return (float) ((this.x + 1 + Math.clamp(value, 0, 1) * this.width) / this.size);
        }

        float mapV(double value) {
            return (float) ((this.y + 1 + Math.clamp(value, 0, 1) * this.height) / this.size);
        }
    }

    synchronized Region region(StickerRaster image) {
        this.reclaim();
        var known = this.regions.get(image);
        var shared = known == null ? null : known.get();
        if (shared != null) {
            return shared;
        }
        if (known != null) {
            this.regions.remove(image);
            known.slot.used = false;
        }
        int width = image.width() + 2;
        int height = image.height() + 2;
        if (width > this.size || height > this.size) {
            throw new IllegalArgumentException("Sticker exceeds atlas page: " + width + "x" + height);
        }
        for (Page page : this.pages) {
            Slot slot = page.root.reserve(width, height);
            if (slot != null) {
                return this.fill(image, page, slot);
            }
        }
        int index = 0;
        while (this.pageExists(index)) {
            index++;
        }
        Page page = new Page(index, ResourceLocation.fromNamespaceAndPath("anvilcraftplasticraft", "dynamic/stickers_" + index),
            new Slot(0, 0, this.size, this.size));
        this.textures.create(page.texture, this.size);
        this.pages.add(page);
        return this.fill(image, page, Objects.requireNonNull(page.root.reserve(width, height)));
    }

    private boolean pageExists(int index) {
        for (var page : this.pages) {
            if (page.index == index) {
                return true;
            }
        }
        return false;
    }

    private Region fill(StickerRaster image, Page page, Slot slot) {
        int[] pixels = new int[slot.width * slot.height];
        for (int y = 0; y < slot.height; y++) {
            for (int x = 0; x < slot.width; x++) {
                pixels[y * slot.width + x] = image.argb(Math.clamp(x - 1, 0, image.width() - 1),
                    Math.clamp(y - 1, 0, image.height() - 1));
            }
        }
        try {
            this.textures.upload(page.texture, slot.left, slot.top, slot.width, slot.height, pixels);
        } catch (RuntimeException failure) {
            slot.used = false;
            if (page.root.compact()) {
                this.pages.remove(page);
                this.textures.release(page.texture);
            }
            throw failure;
        }
        var region = new Region(page.texture, slot.left, slot.top, image.width(), image.height(), this.size);
        this.regions.put(image, new Allocation(region, this.unused, image, slot));
        return region;
    }

    private void reclaim() {
        Allocation allocation;
        boolean released = false;
        while ((allocation = (Allocation) this.unused.poll()) != null) {
            if (this.regions.remove(allocation.image, allocation)) {
                allocation.slot.used = false;
                released = true;
            }
        }
        if (released) {
            this.pages.removeIf(page -> {
                if (page.root.compact()) {
                    this.textures.release(page.texture);
                    return true;
                }
                return false;
            });
        }
    }

    @Override
    public void onResourceManagerReload(ResourceManager resources) {
        this.clear();
    }

    public synchronized void clientTick(ClientTickEvent.Post event) {
        if (++this.ticks == 20) {
            this.ticks = 0;
            EntityStickerRenderer.cleanUp();
            this.reclaim();
        }
    }

    public synchronized void clear() {
        if (this == INSTANCE) {
            EntityStickerRenderer.clear();
        }
        this.regions.clear();
        for (var page : this.pages) {
            this.textures.release(page.texture);
        }
        this.pages.clear();
        this.reclaim();
    }

    interface Textures {
        void create(ResourceLocation id, int size);

        void upload(ResourceLocation id, int x, int y, int width, int height, int[] pixels);

        void release(ResourceLocation id);
    }

    private static final class GpuTextures implements Textures {
        @Override
        public void create(ResourceLocation id, int size) {
            var texture = new DynamicTexture(size, size, true);
            Minecraft.getInstance().getTextureManager().register(id, texture);
        }

        @Override
        public void upload(ResourceLocation id, int x, int y, int width, int height, int[] pixels) {
            var texture = (DynamicTexture) Minecraft.getInstance().getTextureManager().getTexture(id);
            NativeImage image = texture.getPixels();
            for (int row = 0; row < height; row++) {
                for (int col = 0; col < width; col++) {
                    image.setPixelRGBA(x + col, y + row, FastColor.ABGR32.fromArgb32(pixels[row * width + col]));
                }
            }
            texture.bind();
            image.upload(0, x, y, x, y, width, height, false, false);
        }

        @Override
        public void release(ResourceLocation id) {
            Minecraft.getInstance().getTextureManager().release(id);
        }
    }

    private record Page(int index, ResourceLocation texture, Slot root) {
    }

    private static final class Allocation extends WeakReference<Region> {
        private final StickerRaster image;
        private final Slot slot;

        private Allocation(Region region, ReferenceQueue<Region> unused, StickerRaster image, Slot slot) {
            super(region, unused);
            this.image = image;
            this.slot = slot;
        }
    }

    private static final class Slot {
        private final int left;
        private final int top;
        private final int width;
        private final int height;
        private boolean used;
        private @Nullable Slot first;
        private @Nullable Slot second;

        private Slot(int left, int top, int width, int height) {
            this.left = left;
            this.top = top;
            this.width = width;
            this.height = height;
        }

        private @Nullable Slot reserve(int width, int height) {
            if (this.used || width > this.width || height > this.height) {
                return null;
            }
            if (this.first != null && this.second != null) {
                Slot match = this.first.reserve(width, height);
                return match == null ? this.second.reserve(width, height) : match;
            }
            if (width == this.width && height == this.height) {
                this.used = true;
                return this;
            }
            if (this.width - width > this.height - height) {
                this.first = new Slot(this.left, this.top, width, this.height);
                this.second = new Slot(this.left + width, this.top, this.width - width, this.height);
            } else {
                this.first = new Slot(this.left, this.top, this.width, height);
                this.second = new Slot(this.left, this.top + height, this.width, this.height - height);
            }
            return this.first.reserve(width, height);
        }

        private boolean compact() {
            if (this.first != null && this.second != null) {
                boolean leftEmpty = this.first.compact();
                boolean rightEmpty = this.second.compact();
                if (!leftEmpty || !rightEmpty) {
                    return false;
                }
                this.first = null;
                this.second = null;
            }
            return !this.used;
        }
    }
}
