package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.platform.NativeImage;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.api.texture.GeneratedPlasticTexture;
import dev.anvilcraft.plasticraft.api.texture.PlasticSurface;
import dev.anvilcraft.plasticraft.api.texture.PlasticTextureLayout.UvRegion;
import dev.anvilcraft.plasticraft.api.texture.PlasticTextureResourceException;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.ARGB;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** 磁极标记只参与上传前的颜色混合，普通和磁化制品可以共用同一份原始贴图。 */
final class MagneticOverlay {
    private static final int SIZE = 16;
    private static final Identifier RESOURCE = AnvilcraftPlasticraft.of("textures/entity/plastic_magnetic_overlay.png");
    private final List<Texel> marks = new ArrayList<>();

    MagneticOverlay(NativeImage image) {
        if (image.getWidth() != SIZE || image.getHeight() != SIZE) {
            throw new PlasticTextureResourceException(RESOURCE + " must be " + SIZE + "x" + SIZE);
        }
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                int color = image.getPixel(x, y);
                if (ARGB.alpha(color) != 0) {
                    this.marks.add(new Texel(x, y, color));
                }
            }
        }
    }

    static @Nullable MagneticOverlay load(ResourceManager manager) {
        try (var image = PlasticTextureSpriteSource.readImage(RESOURCE, PlasticTextureSpriteSource.readResource(manager, RESOURCE))) {
            return new MagneticOverlay(image);
        } catch (IOException | PlasticTextureResourceException exception) {
            AnvilcraftPlasticraft.LOGGER.error("Unable to load magnetic overlay {}", RESOURCE, exception);
            return null;
        }
    }

    void apply(NativeImage image, GeneratedPlasticTexture base, List<PlasticSurface> surfaces) {
        for (var surface : surfaces) {
            UvRegion region = base.layout().regions().get(surface.id());
            UvRegion area = inside(region, surface.outline());
            int span = Math.min(SIZE, Math.min(area.width(), area.height()));
            float opacity = Math.min(1, span / 12f);
            for (Texel mark : this.marks) {
                int x = area.x() + coordinate(mark.x, area.width(), span);
                int y = area.y() + coordinate(mark.y, area.height(), span);
                // 小面上多个标记可能缩到同一像素，始终从底图取色，保留透明塑料原有的透光率。
                int pixel = base.argbAt(x, y);
                // 窄面上的角标可能碰到边缘，图集的一像素边距必须与面内颜色一致。
                int left = x == region.x() ? x - 1 : x;
                int top = y == region.y() ? y - 1 : y;
                int right = x + 1 == region.x() + region.width() ? x + 1 : x;
                int bottom = y + 1 == region.y() + region.height() ? y + 1 : y;
                image.fillRect(left, top, right - left + 1, bottom - top + 1, mix(pixel, mark.color, opacity));
            }
        }
    }

    void apply(int[] pixels, int width, int height) {
        int span = Math.min(SIZE, Math.min(width, height));
        float opacity = Math.min(1, span / 12f);
        for (int frame = 0; frame < pixels.length; frame += width * height) {
            for (var mark : this.marks) {
                int index = frame + coordinate(mark.x, width, span) + width * coordinate(mark.y, height, span);
                pixels[index] = mix(pixels[index], mark.color, opacity);
            }
        }
    }

    void apply(NativeImage image, int width, int height, float opacity) {
        int span = Math.min(SIZE, Math.min(width, height));
        for (int top = 0; top < image.getHeight(); top += height) {
            for (int left = 0; left < image.getWidth(); left += width) {
                for (var mark : this.marks) {
                    int x = left + coordinate(mark.x, width, span);
                    int y = top + coordinate(mark.y, height, span);
                    image.setPixel(x, y, mix(image.getPixel(x, y), mark.color, opacity));
                }
            }
        }
    }

    // 透明外壳在绘制时还会与背景混合，适当提高标记的色彩对比度。
    private static int mix(int pixel, int mark, float opacity) {
        float weight = opacity * ARGB.alpha(mark) / 255f * (2 - ARGB.alpha(pixel) / 255f);
        return ARGB.color(ARGB.alpha(pixel), ARGB.srgbLerp(Math.min(1, weight), pixel, mark));
    }

    // 两端从各自的角落取整。细长面保留中间的留白，过小的面把两极各缩成一个点。
    private static int coordinate(int pixel, int length, int span) {
        int distance = Math.min(pixel, SIZE - 1 - pixel);
        int offset = span < 7 ? Math.min(1, length / 4) : (2 * distance + 1) * span / (2 * SIZE);
        return pixel < SIZE / 2 ? offset : length - 1 - offset;
    }

    // 斜切面可能同时裁掉外接矩形的两个角。以凸多边形的顶点均值为中心，按每条边限定内接区域的大小。
    private static UvRegion inside(UvRegion region, List<PlasticSurface.Uv> outline) {
        if (outline.isEmpty()) {
            return region;
        }
        double u = 0;
        double v = 0;
        for (var point : outline) {
            u += point.u();
            v += point.v();
        }
        u /= outline.size();
        v /= outline.size();
        double radius = 0.5;
        var previous = outline.getLast();
        for (var point : outline) {
            double du = point.u() - previous.u();
            double dv = point.v() - previous.v();
            double cross = du * (v - point.v()) - dv * (u - point.u());
            radius = Math.min(radius, Math.abs(cross) / (Math.abs(du) + Math.abs(dv)));
            previous = point;
        }
        int width = Math.max(1, (int) (2 * radius * region.width()));
        int height = Math.max(1, (int) (2 * radius * region.height()));
        int x = Math.clamp(Math.round(u * region.width() - width * 0.5), 0, region.width() - width);
        int y = Math.clamp(Math.round(v * region.height() - height * 0.5), 0, region.height() - height);
        return new UvRegion(region.x() + x, region.y() + y, width, height, region.doubleSided());
    }

    private record Texel(int x, int y, int color) {
    }
}
