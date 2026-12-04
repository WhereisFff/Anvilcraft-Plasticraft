package dev.anvilcraft.plasticraft.client.renderer;

import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker.Plane;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker.Point;

import java.awt.geom.Area;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/** 同相位矩形可直接覆盖目标纹素，只在整理轮廓时进行多边形运算。 */
final class StickerPixelGrid {
    private static final int SCALE = 16;
    private static final int MAX_SIDE = 1022;
    private static final double EPSILON = 1e-9;

    private StickerPixelGrid() {
    }

    static boolean bake(Plane plane, List<EntitySticker> sheets, List<StickerRaster.Tile> output) {
        if (sheets.getFirst().patches().isEmpty()) {
            return false;
        }
        Point origin = sheets.getFirst().patches().getFirst().vertices().getFirst();
        double left = origin.u();
        double top = origin.v();
        double right = left;
        double bottom = top;
        for (var sheet : sheets) {
            if (!sheet.plane().equals(plane)) {
                return false;
            }
            for (var patch : sheet.patches()) {
                var ring = patch.vertices();
                if (ring.size() != 4) {
                    return false;
                }
                var first = ring.getFirst();
                var last = ring.get(2);
                if (!rectangle(first, ring.get(1), last, ring.getLast()) || !aligned(first, origin) || !aligned(last, origin)) {
                    return false;
                }
                left = Math.min(left, Math.min(first.u(), last.u()));
                right = Math.max(right, Math.max(first.u(), last.u()));
                top = Math.min(top, Math.min(first.v(), last.v()));
                bottom = Math.max(bottom, Math.max(first.v(), last.v()));
            }
        }
        long columns = Math.round((right - left) * SCALE);
        long rows = Math.round((bottom - top) * SCALE);
        if (columns < 1 || rows < 1 || columns > MAX_SIDE || rows > MAX_SIDE) {
            return false;
        }
        int width = (int) columns;
        int height = (int) rows;
        var pixels = new int[width * height];
        var backing = new int[pixels.length];
        var materials = new ArrayList<StickerRaster.Substrate>();
        int uncovered = pixels.length;
        int firstOwner = 0;
        boolean uniform = true;
        for (var sheet : sheets.reversed()) {
            var substrate = new StickerRaster.Substrate(sheet.material(), sheet.color());
            int owner = materials.indexOf(substrate) + 1;
            if (owner == 0) {
                materials.add(substrate);
                owner = materials.size();
            }
            for (var patch : sheet.patches().reversed()) {
                if (patch.color() >>> 24 == 0) {
                    continue;
                }
                var first = patch.vertices().getFirst();
                var last = patch.vertices().get(2);
                int startX = (int) Math.round((Math.min(first.u(), last.u()) - left) * SCALE);
                int endX = (int) Math.round((Math.max(first.u(), last.u()) - left) * SCALE);
                int startY = (int) Math.round((Math.min(first.v(), last.v()) - top) * SCALE);
                int endY = (int) Math.round((Math.max(first.v(), last.v()) - top) * SCALE);
                for (int row = startY; row < endY; row++) {
                    int end = row * width + endX;
                    for (int pixel = row * width + startX; pixel < end; pixel++) {
                        if (backing[pixel] == 0) {
                            backing[pixel] = owner;
                            pixels[pixel] = patch.color();
                            uncovered--;
                            if (firstOwner == 0) {
                                firstOwner = owner;
                            }
                            uniform &= firstOwner == owner;
                        }
                    }
                }
            }
            if (uncovered == 0) {
                break;
            }
        }
        if (uncovered == pixels.length) {
            return true;
        }
        var image = StickerRaster.grid(left, top, width, height, pixels);
        var bounds = new Rectangle2D.Double(left, top, width / (double) SCALE, height / (double) SCALE);
        var backs = new LinkedHashMap<StickerRaster.Substrate, Area>();
        if (uniform && uncovered == 0) {
            backs.put(materials.get(firstOwner - 1), new Area(bounds));
        } else {
            var paths = new Path2D.Double[materials.size()];
            for (int row = 0; row < height; row++) {
                for (int start = 0; start < width;) {
                    int owner = backing[row * width + start];
                    int end = start + 1;
                    while (end < width && backing[row * width + end] == owner) {
                        end++;
                    }
                    if (owner != 0) {
                        if (paths[owner - 1] == null) {
                            paths[owner - 1] = new Path2D.Double();
                        }
                        paths[owner - 1].append(new Rectangle2D.Double(left + start / (double) SCALE, top + row / (double) SCALE,
                            (end - start) / (double) SCALE, 1d / SCALE), false);
                    }
                    start = end;
                }
            }
            for (int index = 0; index < paths.length; index++) {
                if (paths[index] != null) {
                    backs.put(materials.get(index), new Area(paths[index]));
                }
            }
        }
        Area coverage = new Area();
        backs.values().forEach(coverage::add);
        output.add(new StickerRaster.Tile(plane, image, backs.keySet().iterator().next(), StickerOutline.polygons(coverage),
            StickerRaster.backTiles(backs, bounds)));
        return true;
    }

    private static boolean rectangle(Point first, Point next, Point last, Point previous) {
        return (first.u() == next.u() && next.v() == last.v() && last.u() == previous.u() && previous.v() == first.v())
            || (first.v() == next.v() && next.u() == last.u() && last.v() == previous.v() && previous.u() == first.u());
    }

    private static boolean aligned(Point point, Point origin) {
        double col = (point.u() - origin.u()) * SCALE;
        double row = (point.v() - origin.v()) * SCALE;
        return Math.abs(col - Math.rint(col)) <= EPSILON && Math.abs(row - Math.rint(row)) <= EPSILON;
    }
}
