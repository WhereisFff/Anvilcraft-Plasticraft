package dev.anvilcraft.plasticraft.molding.imprint;

import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker.Point;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** 平面小区格保留贴放次序，点选和遮罩裁切只检查覆盖同一位置的凸片。 */
final class StickerPatchIndex<T> {
    private static final int CELLS = 4;
    private final Map<Long, List<Entry<T>>> buckets = new HashMap<>();

    record Entry<T>(T value, List<Point> polygon, Bounds bounds) {
    }

    record Bounds(double minU, double minV, double maxU, double maxV) {
        static Bounds of(List<Point> ring) {
            double minU = Double.POSITIVE_INFINITY;
            double minV = Double.POSITIVE_INFINITY;
            double maxU = Double.NEGATIVE_INFINITY;
            double maxV = Double.NEGATIVE_INFINITY;
            for (var point : ring) {
                minU = Math.min(minU, point.u());
                minV = Math.min(minV, point.v());
                maxU = Math.max(maxU, point.u());
                maxV = Math.max(maxV, point.v());
            }
            return new Bounds(minU, minV, maxU, maxV);
        }

        boolean overlaps(Bounds other) {
            return maxU > other.minU && minU < other.maxU && maxV > other.minV && minV < other.maxV;
        }
    }

    void add(T value, List<Point> polygon) {
        var bounds = Bounds.of(polygon);
        var entry = new Entry<>(value, polygon, bounds);
        for (int v = cell(bounds.minV); v <= cell(bounds.maxV); v++) {
            for (int u = cell(bounds.minU); u <= cell(bounds.maxU); u++) {
                buckets.computeIfAbsent(key(u, v), ignored -> new ArrayList<>()).add(entry);
            }
        }
    }

    @Nullable T at(Point point) {
        var bucket = buckets.get(key(cell(point.u()), cell(point.v())));
        if (bucket != null) {
            for (var entry : bucket.reversed()) {
                if (StickerSurface.contains(entry.polygon, point)) {
                    return entry.value;
                }
            }
        }
        return null;
    }

    List<Entry<T>> overlapping(Bounds box) {
        int firstU = cell(box.minU);
        int firstV = cell(box.minV);
        int lastU = cell(Math.nextDown(box.maxU));
        int lastV = cell(Math.nextDown(box.maxV));
        var result = new ArrayList<Entry<T>>();
        var seen = firstU == lastU && firstV == lastV ? null : Collections.newSetFromMap(new IdentityHashMap<Entry<T>, Boolean>());
        for (int v = firstV; v <= lastV; v++) {
            for (int u = firstU; u <= lastU; u++) {
                var bucket = buckets.get(key(u, v));
                if (bucket != null) {
                    for (var entry : bucket) {
                        if (entry.bounds.overlaps(box) && (seen == null || seen.add(entry))) {
                            result.add(entry);
                        }
                    }
                }
            }
        }
        return result;
    }

    private static int cell(double position) {
        return (int) Math.floor(position * CELLS);
    }

    private static long key(int u, int v) {
        return (long) u << 32 | v & 0xFFFFFFFFL;
    }
}
