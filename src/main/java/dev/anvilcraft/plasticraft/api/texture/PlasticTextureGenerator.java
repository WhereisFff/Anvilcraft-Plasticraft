package dev.anvilcraft.plasticraft.api.texture;

import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/**
 * 与方块、实体和成型舱解耦的任意表面塑料贴图生成器。
 *
 * <p>图集布局只依赖规范化后的表面列表；基础贴图级别、凹槽和邻近遮蔽
 * 全部量化到统一的 0 至 15 灰度空间，再由指定色板行着色。</p>
 */
public final class PlasticTextureGenerator {
    public static final int VERSION = 12;

    private static final int PADDING = 1;
    public static final int MAX_ATLAS_SIZE = 4096;

    private PlasticTextureGenerator() {
    }

    /** 生成带颜色的图集与表面到 UV 的稳定映射。 */
    public static GeneratedPlasticTexture generate(
        PlasticTextureInput input,
        PlasticBaseTextureSet bases,
        PlasticColorPalette palette
    ) {
        return generate(input, bases, palette, false);
    }

    /** 透明表面的反光与透光率由基础图决定，阴影只改变染色后的亮度。 */
    public static GeneratedPlasticTexture generateTransparent(
        PlasticTextureInput input,
        PlasticBaseTextureSet bases,
        PlasticColorPalette palette
    ) {
        return generate(input, bases, palette, true);
    }

    private static GeneratedPlasticTexture generate(
        PlasticTextureInput input,
        PlasticBaseTextureSet bases,
        PlasticColorPalette palette,
        boolean transparent
    ) {
        if (input.generatorVersion() != VERSION) {
            throw new IllegalArgumentException("Unsupported plastic texture generator version: " + input.generatorVersion());
        }
        if (input.paletteRow() >= palette.rows()) {
            throw new IllegalArgumentException("Plastic palette row is unavailable: " + input.paletteRow());
        }

        PlasticTextureLayout layout = layout(input.surfaces());
        int pixelCount = layout.atlasWidth() * layout.atlasHeight();
        int[] colors = new int[pixelCount];
        byte[] grayscale = new byte[pixelCount];
        Arrays.fill(grayscale, (byte) -1);
        int stride = layout.atlasWidth();
        int[] tones = new int[PlasticGrayscaleImage.MAX_LEVELS];
        int previousShade = -1;
        for (PlasticSurface surface : input.surfaces()) {
            PlasticTextureLayout.UvRegion region = layout.regions().get(surface.id());
            PlasticGrayscaleImage base = bases.select(region.width(), region.height());
            int shade = surface.grooveShade() + surface.ambientOcclusionShade();
            if (shade != previousShade) {
                for (int raw = 0; raw < tones.length; raw++) {
                    int color = palette.colorAt(input.paletteRow(), Math.max(0, raw - shade));
                    tones[raw] = transparent ? transparentColor(color, raw) : color;
                }
                previousShade = shade;
            }
            Edge[] edges = Edge.of(surface);
            for (int y = 0; y < region.height(); y++) {
                int start = (region.y() + y) * stride + region.x();
                for (int x = 0; x < region.width(); x++) {
                    int raw = edges.length == 0
                        ? base.normalizedLevelAtResampled(x, y, region.width(), region.height())
                        : sampleCutFace(base, region, edges, x, y);
                    colors[start + x] = tones[raw];
                    grayscale[start + x] = (byte) Math.max(0, raw - shade);
                }
                int end = start + region.width() - 1;
                colors[start - 1] = colors[start];
                colors[end + 1] = colors[end];
                grayscale[start - 1] = grayscale[start];
                grayscale[end + 1] = grayscale[end];
            }
            // 复制包含左右边距的整行，四角的采样与相邻表面隔开。
            int top = region.y() * stride + region.x() - PADDING;
            int bottom = top + (region.height() - 1) * stride;
            int rowSize = region.width() + PADDING * 2;
            System.arraycopy(colors, top, colors, top - stride, rowSize);
            System.arraycopy(colors, bottom, colors, bottom + stride, rowSize);
            System.arraycopy(grayscale, top, grayscale, top - stride, rowSize);
            System.arraycopy(grayscale, bottom, grayscale, bottom + stride, rowSize);
        }
        return new GeneratedPlasticTexture(layout, colors, grayscale);
    }

    // 每条边沿内法线量取凹槽深度，避免斜切处把外框截断，或在三角扇内部重复描边。
    private static int sampleCutFace(PlasticGrayscaleImage base, PlasticTextureLayout.UvRegion region, Edge[] edges, int x, int y) {
        int u = x;
        int v = y;
        double nearestU = Math.min(x, region.width() - 1 - x) + 0.5;
        double nearestV = Math.min(y, region.height() - 1 - y) + 0.5;
        for (Edge edge : edges) {
            double distance = (x + 0.5) * edge.u + (y + 0.5) * edge.v - edge.offset;
            if (Math.abs(edge.u) > Math.abs(edge.v)) {
                if (distance < nearestU) {
                    nearestU = distance;
                    int inset = Math.max(0, (int) distance);
                    u = edge.u > 0 ? inset : region.width() - 1 - inset;
                }
            } else if (distance < nearestV) {
                nearestV = distance;
                int inset = Math.max(0, (int) distance);
                v = edge.v > 0 ? inset : region.height() - 1 - inset;
            }
        }
        return base.normalizedLevelAtResampled(u, v, region.width(), region.height());
    }

    private record Edge(double u, double v, double offset) {
        private static final Edge[] NONE = {};

        private static Edge[] of(PlasticSurface surface) {
            var outline = surface.outline();
            if (outline.isEmpty()) {
                return NONE;
            }
            double area = PlasticSurface.winding(outline);
            var previous = outline.getLast();
            Edge[] edges = new Edge[outline.size()];
            for (int i = 0; i < edges.length; i++) {
                var point = outline.get(i);
                double dx = (point.u() - previous.u()) * surface.pixelWidth();
                double dy = (point.v() - previous.v()) * surface.pixelHeight();
                double length = Math.copySign(Math.hypot(dx, dy), area);
                double u = -dy / length;
                double v = dx / length;
                edges[i] = new Edge(u, v, point.u() * surface.pixelWidth() * u + point.v() * surface.pixelHeight() * v);
                previous = point;
            }
            return edges;
        }
    }

    /** 模型和动态网格共用与材质无关的布局。 */
    public static PlasticTextureLayout layout(List<PlasticSurface> surfaces) {
        if (surfaces == null || surfaces.isEmpty()) {
            throw new IllegalArgumentException("Plastic texture layout requires at least one surface");
        }
        long paddedArea = 0L;
        int widestTile = 0;
        for (PlasticSurface surface : surfaces) {
            if (Math.max(surface.pixelWidth(), surface.pixelHeight()) > MAX_ATLAS_SIZE - PADDING * 2) {
                throw new IllegalArgumentException("Plastic surface exceeds atlas dimensions: " + surface.id());
            }
            int tileWidth = surface.pixelWidth() + PADDING * 2;
            int tileHeight = surface.pixelHeight() + PADDING * 2;
            paddedArea += (long) tileWidth * tileHeight;
            widestTile = Math.max(widestTile, tileWidth);
        }

        // 等高的面排在同一行，避免每根长条都把一排小端面撑到整根的高度。
        List<PlasticSurface> ordered = new ArrayList<>(surfaces);
        ordered.sort(Comparator.comparingInt(PlasticSurface::pixelHeight).reversed().thenComparing(PlasticSurface::id));
        int width = nextPowerOfTwo(Math.max(widestTile, (int) Math.ceil(Math.sqrt(paddedArea))));
        while (width <= MAX_ATLAS_SIZE) {
            PlasticTextureLayout layout = packRows(ordered, width);
            if (layout != null) {
                return layout;
            }
            width *= 2;
        }
        throw new IllegalArgumentException("Plastic texture atlas exceeds " + MAX_ATLAS_SIZE + " pixels");
    }

    private static @Nullable PlasticTextureLayout packRows(List<PlasticSurface> ordered, int atlasWidth) {
        Map<String, PlasticTextureLayout.UvRegion> regions = new LinkedHashMap<>();
        // 按高度降序放置，已有行的高度一定足够。按剩余宽度索引行首，优先补齐最窄的可用空隙。
        NavigableMap<Integer, Deque<Integer>> gaps = new TreeMap<>();
        int height = 0;
        for (PlasticSurface surface : ordered) {
            int tileWidth = surface.pixelWidth() + PADDING * 2;
            int tileHeight = surface.pixelHeight() + PADDING * 2;
            int cursorX;
            int cursorY;
            var gap = gaps.ceilingEntry(tileWidth);
            if (gap == null) {
                cursorX = 0;
                cursorY = height;
                height += tileHeight;
                if (height > MAX_ATLAS_SIZE) {
                    return null;
                }
            } else {
                cursorX = atlasWidth - gap.getKey();
                cursorY = gap.getValue().removeFirst();
                if (gap.getValue().isEmpty()) {
                    gaps.remove(gap.getKey());
                }
            }
            int remaining = atlasWidth - cursorX - tileWidth;
            if (remaining > PADDING * 2) {
                gaps.computeIfAbsent(remaining, ignored -> new ArrayDeque<>()).addLast(cursorY);
            }
            var region = new PlasticTextureLayout.UvRegion(
                cursorX + PADDING, cursorY + PADDING, surface.pixelWidth(), surface.pixelHeight(), surface.doubleSided());
            if (regions.put(surface.id(), region) != null) {
                throw new IllegalArgumentException("Duplicate plastic surface id: " + surface.id());
            }
        }
        return new PlasticTextureLayout(atlasWidth, nextPowerOfTwo(height), regions);
    }

    /** 资源损坏时保留同一 UV 布局并返回醒目的安全占位图。 */
    public static GeneratedPlasticTexture placeholder(PlasticTextureInput input) {
        PlasticTextureLayout layout = layout(input.surfaces());
        int[] colors = new int[layout.atlasWidth() * layout.atlasHeight()];
        byte[] grayscale = new byte[colors.length];
        for (int y = 0; y < layout.atlasHeight(); y++) {
            for (int x = 0; x < layout.atlasWidth(); x++) {
                int index = y * layout.atlasWidth() + x;
                colors[index] = ((x >> 2) + (y >> 2) & 1) == 0 ? 0xFFFF00FF : 0xFF202020;
                grayscale[index] = (byte) (((x >> 2) + (y >> 2) & 1) == 0 ? 15 : 0);
            }
        }
        return new GeneratedPlasticTexture(layout, colors, grayscale);
    }

    private static int transparentColor(int paletteColor, int level) {
        // 高光混入白色，主体保留染料色相，避免多层透明面合成后呈现同一片灰白。
        int dyeWeight = 224 - Math.max(0, level - 11) * 12;
        int red = blend(255, paletteColor >> 16 & 0xFF, dyeWeight);
        int green = blend(255, paletteColor >> 8 & 0xFF, dyeWeight);
        int blue = blend(255, paletteColor & 0xFF, dyeWeight);
        int alpha = 56 + Math.max(0, level - 9) * 17;
        return alpha << 24 | red << 16 | green << 8 | blue;
    }

    private static int blend(int first, int second, int secondWeight) {
        return (first * (255 - secondWeight) + second * secondWeight + 127) / 255;
    }

    private static int nextPowerOfTwo(int value) {
        if (value <= 1) {
            return 1;
        }
        int highest = Integer.highestOneBit(value - 1);
        if (highest > MAX_ATLAS_SIZE / 2) {
            return MAX_ATLAS_SIZE + 1;
        }
        return highest << 1;
    }
}
