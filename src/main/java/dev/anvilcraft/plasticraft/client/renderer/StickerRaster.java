package dev.anvilcraft.plasticraft.client.renderer;

import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker.Plane;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker.Point;
import net.minecraft.world.item.DyeColor;
import org.jspecify.annotations.Nullable;

import java.awt.geom.Area;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToDoubleFunction;

/** 每个有向平面独立合成可见墨色，保留浮点轮廓供网格裁切。 */
final class StickerRaster {
    private static final int SOURCE_SCALE = 16;
    private static final int MAX_SCALE = 128;
    private static final int TILE_SIZE = 1022;
    private static final double EPSILON = 1e-8;
    private final double left;
    private final double top;
    private final int scale;
    private final int width;
    private final int height;
    private final int[] pixels;
    private final boolean solid;
    private final boolean hasOpaque;
    private final int hash;

    private StickerRaster(double left, double top, int scale, int width, int height, int[] pixels, @Nullable List<Ink> inks) {
        this.left = left;
        this.top = top;
        this.scale = scale;
        this.width = width;
        this.height = height;
        this.pixels = pixels;
        if (inks != null) {
            var centers = new BitSet(pixels.length);
            for (var ink : inks) {
                stamp(ink, centers);
            }
        }
        boolean allOpaque = true;
        boolean anyOpaque = false;
        for (int pixel : pixels) {
            int alpha = pixel >>> 24;
            allOpaque &= alpha == 0 || alpha == 255;
            anyOpaque |= alpha == 255;
        }
        this.solid = allOpaque;
        this.hasOpaque = anyOpaque;
        this.hash = 31 * (31 * width + height) + Arrays.hashCode(pixels);
    }

    static StickerRaster grid(double left, double top, int width, int height, int[] pixels) {
        return new StickerRaster(left, top, SOURCE_SCALE, width, height, pixels, null);
    }

    static StickerRaster detail(int width, int height, int[] colors) {
        return new StickerRaster(0, 0, 1, width, height, colors, null);
    }

    int sample(Point uv) {
        int x = Math.clamp((int) Math.floor(uv.u() * width), 0, width - 1);
        int y = Math.clamp((int) Math.floor(uv.v() * height), 0, height - 1);
        return argb(x, y);
    }

    int width() {
        return width;
    }

    int height() {
        return height;
    }

    int argb(int x, int y) {
        return pixels[y * width + x];
    }

    boolean solid() {
        return solid;
    }

    boolean hasOpaque() {
        return hasOpaque;
    }

    @Override
    public boolean equals(@Nullable Object other) {
        return this == other || other instanceof StickerRaster image && width == image.width && height == image.height
            && hash == image.hash && Arrays.equals(pixels, image.pixels);
    }

    @Override
    public int hashCode() {
        return hash;
    }

    Point uv(Point point) {
        return new Point(Math.clamp((point.u() - left) * scale / width, 0, 1), Math.clamp((point.v() - top) * scale / height, 0, 1));
    }

    double texel() {
        return 1d / scale;
    }

    Point origin() {
        return new Point(left, top);
    }

    private void stamp(Ink ink, BitSet centers) {
        var box = ink.bounds;
        int x0 = Math.max(0, floor((box.getMinX() - left) * scale));
        int y0 = Math.max(0, floor((box.getMinY() - top) * scale));
        int x1 = Math.min(width, ceil((box.getMaxX() - left) * scale));
        int y1 = Math.min(height, ceil((box.getMaxY() - top) * scale));
        double size = texel();
        for (int y = y0; y < y1; y++) {
            double v = top + y * size;
            for (int x = x0; x < x1; x++) {
                double u = left + x * size;
                int index = y * width + x;
                if (ink.path.contains(u + size / 2, v + size / 2)) {
                    pixels[index] = ink.argb;
                    centers.set(index);
                } else if (!centers.get(index) && ink.path.intersects(u, v, size, size)) {
                    // 斜面外缘只占一部分纹素，精确轮廓会裁掉纹素位于轮廓外的部分。
                    pixels[index] = ink.argb;
                }
            }
        }
    }

    record Substrate(PlasticMaterial material, DyeColor color) {
    }

    record Back(Substrate substrate, int u, int v, List<Point> ring) {
    }

    record Tile(Plane plane, StickerRaster image, Substrate substrate, List<List<Point>> fronts, List<Back> backs) {
    }

    private record Ink(Path2D.Double path, Rectangle2D bounds, int argb) {
    }

    private record Layer(Substrate substrate, Path2D.Double path) {
    }

    private record Border(Point a, Point b) {
        boolean interior(Area covered) {
            double du = b.u() - a.u();
            double dv = b.v() - a.v();
            double length = Math.hypot(du, dv);
            if (length <= EPSILON) {
                return false;
            }
            double u = (a.u() + b.u()) / 2;
            double v = (a.v() + b.v()) / 2;
            double step = Math.min(EPSILON * 2, length / 8) / length;
            return covered.contains(u - dv * step, v + du * step) && covered.contains(u + dv * step, v - du * step);
        }
    }

    private record Axis(double phase, int scale) {
        static Axis of(List<Border> borders, ToDoubleFunction<Point> coordinate, double origin, Area covered) {
            if (borders.isEmpty()) {
                return new Axis(origin, SOURCE_SCALE);
            }
            List<Double> positions = borders.stream().map(border -> coordinate.applyAsDouble(border.a)).toList();
            double phase = positions.getFirst();
            if (!aligned(positions, phase, SOURCE_SCALE)) {
                // 宿主裁去的半个像素不改变墨色边界的相位。
                var internal = borders.stream().filter(border -> border.interior(covered))
                    .map(border -> coordinate.applyAsDouble(border.a)).toList();
                if (!internal.isEmpty()) {
                    positions = internal;
                    phase = positions.getFirst();
                }
            }
            int scale = SOURCE_SCALE;
            while (scale < MAX_SCALE && !aligned(positions, phase, scale)) {
                scale *= 2;
            }
            return new Axis(phase, scale);
        }
    }

    static List<Tile> bake(List<EntitySticker> sheets) {
        var planes = new LinkedHashMap<Plane, List<EntitySticker>>();
        var matches = new HashMap<Plane, Plane>();
        var result = new ArrayList<Tile>();
        for (var sheet : sheets) {
            if (sheet.ink().isPresent()) {
                var ink = sheet.ink().orElseThrow();
                var print = ink.pattern();
                var image = grid(ink.origin().u(), ink.origin().v(), print.width(), print.height(), print.pixels());
                var material = new Substrate(sheet.material(), sheet.color());
                var path = new Path2D.Double();
                for (var patch : sheet.patches()) {
                    path.append(StickerOutline.path(patch.vertices()), false);
                }
                var covered = new Area(path);
                result.add(new Tile(sheet.plane(), image, material, StickerOutline.polygons(covered),
                    backTiles(Map.of(material, covered), covered.getBounds2D())));
                continue;
            }
            var plane = matches.computeIfAbsent(sheet.plane(),
                key -> planes.keySet().stream().filter(key::matches).findFirst().orElse(key));
            planes.computeIfAbsent(plane, ignored -> new ArrayList<>()).add(sheet);
        }
        planes.forEach((plane, group) -> bake(plane, group, result));
        return result;
    }

    private static void bake(Plane plane, List<EntitySticker> sheets, List<Tile> result) {
        if (StickerPixelGrid.bake(plane, sheets, result)) {
            return;
        }
        var inks = new ArrayList<Ink>();
        var layers = new ArrayList<Layer>();
        var vertical = new ArrayList<Border>();
        var horizontal = new ArrayList<Border>();
        var sloped = new ArrayList<Border>();
        for (var sheet : sheets) {
            var substrate = new Substrate(sheet.material(), sheet.color());
            if (layers.isEmpty() || !layers.getLast().substrate.equals(substrate)) {
                layers.add(new Layer(substrate, new Path2D.Double()));
            }
            for (var patch : sheet.patches()) {
                if ((patch.color() >>> 24) == 0) {
                    continue;
                }
                List<Point> ring = patch.vertices();
                if (!sheet.plane().equals(plane)) {
                    ring = ring.stream().map(point -> plane.project(sheet.plane().point(point.u(), point.v()))).toList();
                }
                for (int i = 0; i < ring.size(); i++) {
                    Point a = ring.get(i);
                    Point b = ring.get((i + 1) % ring.size());
                    var border = new Border(a, b);
                    if (Math.abs(a.u() - b.u()) <= EPSILON) {
                        vertical.add(border);
                    } else if (Math.abs(a.v() - b.v()) <= EPSILON) {
                        horizontal.add(border);
                    } else {
                        sloped.add(border);
                    }
                }
                var path = StickerOutline.path(ring);
                layers.getLast().path.append(path, false);
                inks.add(new Ink(path, path.getBounds2D(), patch.color()));
            }
        }
        Area covered = new Area();
        var backs = new LinkedHashMap<Substrate, Area>();
        for (var layer : layers.reversed()) {
            var visible = new Area(layer.path);
            visible.subtract(covered);
            if (!visible.isEmpty()) {
                covered.add(visible);
                backs.computeIfAbsent(layer.substrate, ignored -> new Area()).add(visible);
            }
        }
        if (covered.isEmpty()) {
            return;
        }
        var bounds = covered.getBounds2D();
        var axisU = Axis.of(vertical, Point::u, bounds.getMinX(), covered);
        var axisV = Axis.of(horizontal, Point::v, bounds.getMinY(), covered);
        double phaseU = axisU.phase;
        double phaseV = axisV.phase;
        boolean mixed = inks.stream().anyMatch(ink -> ink.argb != inks.getFirst().argb);
        int scale = mixed && sloped.stream().anyMatch(edge -> edge.interior(covered)) ? MAX_SCALE : Math.max(axisU.scale, axisV.scale);
        int startU = floor((bounds.getMinX() - phaseU) * scale);
        int startV = floor((bounds.getMinY() - phaseV) * scale);
        int endU = Math.max(startU + 1, ceil((bounds.getMaxX() - phaseU) * scale));
        int endV = Math.max(startV + 1, ceil((bounds.getMaxY() - phaseV) * scale));
        for (int y = startV; y < endV; y += TILE_SIZE) {
            for (int x = startU; x < endU; x += TILE_SIZE) {
                double left = phaseU + x / (double) scale;
                double top = phaseV + y / (double) scale;
                int width = Math.min(TILE_SIZE, endU - x);
                int height = Math.min(TILE_SIZE, endV - y);
                var tile = new Rectangle2D.Double(left, top, width / (double) scale, height / (double) scale);
                var fronts = StickerOutline.polygons(clip(covered, tile));
                if (!fronts.isEmpty()) {
                    var image = new StickerRaster(left, top, scale, width, height, new int[width * height], inks);
                    result.add(new Tile(plane, image, backs.keySet().iterator().next(), fronts, backTiles(backs, tile)));
                }
            }
        }
    }

    private static boolean aligned(List<Double> edges, double phase, int scale) {
        for (double edge : edges) {
            double pixel = (edge - phase) * scale;
            if (Math.abs(pixel - Math.rint(pixel)) > EPSILON * scale) {
                return false;
            }
        }
        return true;
    }

    static List<Back> backTiles(Map<Substrate, Area> substrates, Rectangle2D tile) {
        var result = new ArrayList<Back>();
        substrates.forEach((substrate, outline) -> {
            Area region = clip(outline, tile);
            var box = region.getBounds2D();
            for (int v = floor(box.getMinY()); v < ceil(box.getMaxY()); v++) {
                for (int u = floor(box.getMinX()); u < ceil(box.getMaxX()); u++) {
                    Area square = clip(region, new Rectangle2D.Double(u, v, 1, 1));
                    for (var ring : StickerOutline.polygons(square)) {
                        result.add(new Back(substrate, u, v, ring));
                    }
                }
            }
        });
        return result;
    }

    private static Area clip(Area source, Rectangle2D bounds) {
        if (bounds.contains(source.getBounds2D())) {
            return source;
        }
        Area cut = new Area(source);
        cut.intersect(new Area(bounds));
        return cut;
    }

    private static int floor(double value) {
        return (int) Math.floor(value + EPSILON);
    }

    private static int ceil(double value) {
        return (int) Math.ceil(value - EPSILON);
    }
}
