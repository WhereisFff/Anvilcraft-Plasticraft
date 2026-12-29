package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.client.molding.scene.ModelAtlasLayout;
import dev.anvilcraft.plasticraft.molding.machine.PrintingPalette;
import dev.anvilcraft.plasticraft.molding.model.MoldingTextures;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 只为可见模型上传当前帧。按贴图复用显存，移动模型或切换选区不会重建图集。 */
public final class MoldingAtlas {
    private static final int MAX_BYTES = 64 * 1024 * 1024;
    private static final Map<Key, MoldingAtlas> CACHE = new LinkedHashMap<>(32, 0.75f, true);
    private static int nextId;
    private static long tick;
    private static long usageTick;
    private static long usedBytes;

    private final Identifier id;
    private final DynamicTexture texture;
    private final List<Animation> animations = new ArrayList<>();
    private final int bytes;
    private long translucentImages;
    private long lastUse;

    private record Key(MoldingTextures textures, PrintingPalette palette, boolean magnetized) {
    }

    private MoldingAtlas(Key key) {
        var source = key.textures;
        var overlay = key.magnetized ? DynamicPlasticTextureManager.INSTANCE.magneticOverlay() : null;
        this.id = AnvilcraftPlasticraft.of("dynamic/molding/" + nextId++);
        ModelAtlasLayout layout = ModelAtlasLayout.of(source);
        int memory = 2 * layout.width() * layout.height() * Integer.BYTES;
        var pixels = source.pixels();
        var atlas = new NativeImage(layout.width(), layout.height(), true);
        try {
            atlas.setPixel(0, 0, -1);
            for (int i = 0; i < source.images().size(); i++) {
                var image = source.images().get(i);
                int[] colors = pixels.get(i);
                if (key.palette != PrintingPalette.FULL) {
                    for (int pixel = 0; pixel < colors.length; pixel++) {
                        colors[pixel] = convert(colors[pixel], key.palette);
                    }
                }
                if (overlay != null) {
                    overlay.apply(colors, image.width(), image.height());
                }
                var animation = new Animation(image, layout.regions().get(i), colors);
                if (animation.translucent()) {
                    this.translucentImages |= 1L << i;
                }
                animation.draw(atlas, tick, animation.region.x(), animation.region.y());
                if (image.sequence().size() > 1) {
                    this.animations.add(animation);
                    memory += image.pixels() * Integer.BYTES;
                }
            }
            this.texture = new DynamicTexture(this.id::toString, atlas);
        } catch (RuntimeException | Error failure) {
            atlas.close();
            throw failure;
        }
        Minecraft.getInstance().getTextureManager().register(this.id, this.texture);
        this.bytes = memory;
        this.lastUse = usageTick;
    }

    public Identifier id() {
        return this.id;
    }

    public boolean translucent() {
        return this.translucentImages != 0;
    }

    public long translucentImages() {
        return this.translucentImages;
    }

    public static MoldingAtlas get(MoldingTextures source) {
        return get(source, PrintingPalette.FULL, false);
    }

    public static MoldingAtlas get(MoldingTextures source, PrintingPalette palette, boolean magnetized) {
        var key = new Key(source, palette, magnetized);
        MoldingAtlas atlas = CACHE.get(key);
        if (atlas == null) {
            atlas = new MoldingAtlas(key);
            CACHE.put(key, atlas);
            usedBytes += atlas.bytes;
        }
        if (atlas.lastUse != usageTick) {
            atlas.lastUse = usageTick;
            atlas.update();
        }
        return atlas;
    }

    // 原色缺一时保留灰阶和透明度，把彩色部分限制在剩余两种颜料及其混合色之间。
    static int convert(int color, PrintingPalette palette) {
        int r = color >>> 16 & 255;
        int g = color >>> 8 & 255;
        int b = color & 255;
        int base = Math.min(r, Math.min(g, b));
        int peak = Math.max(r, Math.max(g, b));
        int alpha = color & 0xFF000000;
        return switch (palette) {
            case FULL -> color;
            case RED_YELLOW -> alpha | peak << 16 | (g + Math.max(0, b - Math.max(r, g)) / 2) << 8 | base;
            case RED_BLUE -> alpha | Math.max(r, g - b + base) << 16 | base << 8 | Math.max(b, g - r + base);
            case YELLOW_BLUE -> alpha | Math.min(r, g) << 16 | Math.max(g, r) << 8 | b;
            case MELT -> throw new IllegalArgumentException("Melt layers have no printed palette");
        };
    }

    public static void clientTick(ClientTickEvent.Post event) {
        usageTick++;
        if (!Minecraft.getInstance().isPaused()) {
            tick++;
        }
        // 等当前帧提交完再回收，避免待绘制的物品仍引用被释放的贴图。
        var entries = CACHE.values().iterator();
        while (entries.hasNext()) {
            MoldingAtlas atlas = entries.next();
            if (usageTick - atlas.lastUse <= 1 || usedBytes <= MAX_BYTES && usageTick - atlas.lastUse <= 600) {
                break;
            }
            atlas.close();
            entries.remove();
        }
    }

    static void clear() {
        CACHE.values().forEach(MoldingAtlas::close);
        CACHE.clear();
    }

    private void close() {
        usedBytes -= this.bytes;
        Minecraft.getInstance().getTextureManager().release(this.id);
    }

    private void update() {
        for (Animation animation : this.animations) {
            if (!animation.changed(tick)) {
                continue;
            }
            var region = animation.region;
            NativeImage atlas = this.texture.getPixels();
            if (atlas == null) {
                throw new IllegalStateException("Missing molding atlas " + this.id);
            }
            animation.draw(atlas, tick, region.x(), region.y());
            int x = region.x() - 1;
            int y = region.y() - 1;
            RenderSystem.getDevice().createCommandEncoder().writeToTexture(
                this.texture.getTexture(), atlas, 0, 0, x, y, region.width() + 2, region.height() + 2, x, y
            );
        }
    }

    static final class Animation {
        private final MoldingTextures.Image image;
        private final ModelAtlasLayout.Region region;
        private final int[] pixels;
        private final int duration;
        private long nextFrame;

        Animation(MoldingTextures.Image image, ModelAtlasLayout.Region region, int[] pixels) {
            this.image = image;
            this.region = region;
            this.pixels = pixels;
            this.duration = image.sequence().stream().mapToInt(MoldingTextures.Frame::ticks).sum();
        }

        boolean translucent() {
            for (int color : this.pixels) {
                int alpha = color >>> 24;
                if (alpha < 255 && (alpha > 0 || this.image.interpolate())) {
                    return true;
                }
            }
            return false;
        }

        boolean changed(long time) {
            return time >= this.nextFrame;
        }

        void draw(NativeImage target, long time, int x, int y) {
            int elapsed = Math.floorMod(time, this.duration);
            var frames = this.image.sequence();
            int index = 0;
            while (elapsed >= frames.get(index).ticks()) {
                elapsed -= frames.get(index++).ticks();
            }
            var current = frames.get(index);
            this.nextFrame = time + (this.image.interpolate() ? 1 : current.ticks() - elapsed);
            int width = this.image.width();
            int height = this.image.height();
            int first = current.index() * width * height;
            int second = frames.get((index + 1) % frames.size()).index() * width * height;
            float fraction = this.image.interpolate() ? (float) elapsed / current.ticks() : 0;
            for (int row = -1; row <= height; row++) {
                int start = Math.clamp(row, 0, height - 1) * width;
                for (int column = -1; column <= width; column++) {
                    int offset = start + Math.clamp(column, 0, width - 1);
                    int color = this.pixels[first + offset];
                    if (fraction > 0) {
                        color = blend(color, this.pixels[second + offset], fraction);
                    }
                    target.setPixel(x + column, y + row, color);
                }
            }
        }

        private static int blend(int first, int second, float fraction) {
            int color = 0;
            for (int shift = 0; shift <= 24; shift += 8) {
                int a = first >>> shift & 255;
                int b = second >>> shift & 255;
                color |= Math.round(a + (b - a) * fraction) << shift;
            }
            return color;
        }
    }
}
