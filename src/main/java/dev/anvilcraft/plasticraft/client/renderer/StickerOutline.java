package dev.anvilcraft.plasticraft.client.renderer;

import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker.Point;

import java.awt.geom.Area;
import java.awt.geom.Path2D;
import java.awt.geom.PathIterator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.TreeMap;

/** 从平面并集的外轮廓与孔洞生成凸片，像素色差不会引入几何棱线。 */
final class StickerOutline {
    private static final double EPSILON = 1e-9;

    private StickerOutline() {
    }

    static Path2D.Double path(List<Point> points) {
        Path2D.Double path = new Path2D.Double();
        path.moveTo(points.getFirst().u(), points.getFirst().v());
        for (int i = 1; i < points.size(); i++) {
            path.lineTo(points.get(i).u(), points.get(i).v());
        }
        path.closePath();
        return path;
    }

    static List<List<Point>> polygons(Area area) {
        var rings = new ArrayList<List<Point>>();
        var ring = new ArrayList<Point>();
        var xy = new double[2];
        for (var path = area.getPathIterator(null); !path.isDone(); path.next()) {
            switch (path.currentSegment(xy)) {
                case PathIterator.SEG_MOVETO, PathIterator.SEG_LINETO -> ring.add(new Point(xy[0], xy[1]));
                case PathIterator.SEG_CLOSE -> {
                    simplify(ring);
                    if (ring.size() >= 3) {
                        rings.add(ring);
                    }
                    ring = new ArrayList<>();
                }
                default -> throw new IllegalStateException("Unexpected curved sticker contour");
            }
        }
        if (rings.stream().allMatch(StickerOutline::convexExterior)) {
            return rings;
        }
        return slabs(rings);
    }

    private static void simplify(List<Point> ring) {
        // 相邻裁片沿同一斜边裁出的交点可能有浮点误差。
        int index = 0;
        int consecutive = 0;
        while (ring.size() >= 3 && consecutive < ring.size()) {
            index = Math.floorMod(index, ring.size());
            var first = ring.get(Math.floorMod(index - 1, ring.size()));
            var middle = ring.get(index);
            var last = ring.get((index + 1) % ring.size());
            double span = Math.hypot(last.u() - first.u(), last.v() - first.v());
            if (Math.abs(turn(first, middle, last)) <= EPSILON * span
                && (middle.u() - first.u()) * (middle.u() - last.u())
                    + (middle.v() - first.v()) * (middle.v() - last.v()) <= EPSILON * EPSILON) {
                ring.remove(index);
                index--;
                consecutive = 0;
            } else {
                index++;
                consecutive++;
            }
        }
    }

    private static boolean convexExterior(List<Point> ring) {
        for (int i = 0; i < ring.size(); i++) {
            if (turn(ring.get(i), ring.get((i + 1) % ring.size()), ring.get((i + 2) % ring.size())) >= 0) {
                return false;
            }
        }
        return true;
    }

    private static double turn(Point first, Point middle, Point last) {
        return (middle.u() - first.u()) * (last.v() - first.v()) - (middle.v() - first.v()) * (last.u() - first.u());
    }

    private record Edge(Point left, Point right) {
        double at(double u) {
            if (u == right.u()) {
                return right.v();
            }
            return left.v() + (right.v() - left.v()) * ((u - left.u()) / (right.u() - left.u()));
        }
    }

    private static List<List<Point>> slabs(List<List<Point>> rings) {
        var starts = new TreeMap<Double, List<Edge>>();
        for (var ring : rings) {
            for (int i = 0; i < ring.size(); i++) {
                var a = ring.get(i);
                var b = ring.get((i + 1) % ring.size());
                if (a.u() == b.u()) {
                    continue;
                }
                var edge = a.u() < b.u() ? new Edge(a, b) : new Edge(b, a);
                starts.computeIfAbsent(edge.left.u(), ignored -> new ArrayList<>()).add(edge);
                starts.computeIfAbsent(edge.right.u(), ignored -> new ArrayList<>());
            }
        }
        var result = new ArrayList<List<Point>>();
        var active = new ArrayList<Edge>();
        for (var entry : starts.entrySet()) {
            double left = entry.getKey();
            Double right = starts.higherKey(left);
            if (right == null) {
                break;
            }
            active.removeIf(edge -> edge.right.u() <= left);
            active.addAll(entry.getValue());
            if (right - left <= EPSILON) {
                continue;
            }
            double mid = left + (right - left) / 2;
            active.sort(Comparator.comparingDouble(edge -> edge.at(mid)));
            for (int i = 0; i + 1 < active.size(); i += 2) {
                var low = active.get(i);
                var high = active.get(i + 1);
                if (high.at(mid) - low.at(mid) <= EPSILON) {
                    continue;
                }
                var cell = new ArrayList<>(List.of(new Point(left, low.at(left)), new Point(left, high.at(left)),
                    new Point(right, high.at(right)), new Point(right, low.at(right))));
                simplify(cell);
                if (cell.size() >= 3) {
                    result.add(cell);
                }
            }
        }
        return result;
    }
}
