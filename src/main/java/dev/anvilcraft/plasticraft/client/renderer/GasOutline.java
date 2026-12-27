package dev.anvilcraft.plasticraft.client.renderer;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.awt.geom.Area;
import java.awt.geom.Path2D;
import java.awt.geom.PathIterator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** 在相机平面求外轮廓。投影点的第三个分量保存深度倒数，便于把雾带放回世界中参与遮挡。 */
record GasOutline(Vec3 eye, Vec3 right, Vec3 up, Vec3 forward) {
    private static final double NEAR = 0.05;
    private static final double EPSILON = 1e-9;

    GasOutline(Vec3 eye, Vec3 right, Vec3 up) {
        this(eye, right, up, up.cross(right).normalize());
    }

    Vec3 position(Vec3 point) {
        return this.forward.add(this.right.scale(point.x)).add(this.up.scale(point.y)).scale(1 / point.z);
    }

    List<List<Vec3>> rings(List<AABB> boxes) {
        var polygons = new ArrayList<List<Vec3>>();
        for (var box : boxes) {
            if (box.distanceToSqr(this.eye) == 0) {
                return List.of();
            }
            var hull = this.project(box);
            if (hull.size() >= 3) {
                polygons.add(hull);
            }
        }
        if (polygons.size() <= 1) {
            return polygons;
        }
        // 每个凸包绕向一致，非零绕数一次求并集，保留错位出口间的凹角。
        var path = new Path2D.Double();
        for (var hull : polygons) {
            path.moveTo(hull.getFirst().x, hull.getFirst().y);
            for (int i = 1; i < hull.size(); i++) {
                path.lineTo(hull.get(i).x, hull.get(i).y);
            }
            path.closePath();
        }
        var rings = new ArrayList<List<Vec3>>();
        var ring = new ArrayList<Vec3>();
        var xy = new double[2];
        for (var it = new Area(path).getPathIterator(null); !it.isDone(); it.next()) {
            if (it.currentSegment(xy) == PathIterator.SEG_CLOSE) {
                simplify(ring);
                double winding = 0;
                for (int i = 0; i < ring.size(); i++) {
                    var a = ring.get(i);
                    var b = ring.get((i + 1) % ring.size());
                    winding += a.x * b.y - a.y * b.x;
                }
                if (winding < -EPSILON) {
                    Collections.reverse(ring);
                    ring.replaceAll(p -> new Vec3(p.x, p.y, depth(polygons, p.x, p.y)));
                    rings.add(ring);
                }
                ring = new ArrayList<>();
            } else {
                ring.add(new Vec3(xy[0], xy[1], 0));
            }
        }
        return rings;
    }

    private List<Vec3> project(AABB box) {
        var corners = new Vec3[8];
        var points = new ArrayList<Vec3>(12);
        for (int i = 0; i < corners.length; i++) {
            var p = new Vec3((i & 1) == 0 ? box.minX : box.maxX, (i & 2) == 0 ? box.minY : box.maxY,
                (i & 4) == 0 ? box.minZ : box.maxZ).subtract(this.eye);
            var v = new Vec3(p.dot(this.right), p.dot(this.up), p.dot(this.forward));
            corners[i] = v;
            if (v.z >= NEAR) {
                points.add(new Vec3(v.x / v.z, v.y / v.z, 1 / v.z));
            }
            // 穿过近裁面的棱先截断，避免背后的角点翻转到画面中央。
            for (int bit = 1; bit <= 4; bit <<= 1) {
                if ((i & bit) == 0) {
                    continue;
                }
                var other = corners[i ^ bit];
                if ((v.z < NEAR) != (other.z < NEAR)) {
                    var hit = v.lerp(other, (NEAR - v.z) / (other.z - v.z));
                    points.add(new Vec3(hit.x / NEAR, hit.y / NEAR, 1 / NEAR));
                }
            }
        }
        if (points.size() < 3) {
            return List.of();
        }
        points.sort(Comparator.comparingDouble((Vec3 p) -> p.x).thenComparingDouble(p -> p.y));
        var hull = new ArrayList<Vec3>(8);
        for (int pass = 0; pass < 2; pass++) {
            int start = hull.size();
            for (var p : pass == 0 ? points : points.reversed()) {
                while (hull.size() >= start + 2 && turn(hull.get(hull.size() - 2), hull.getLast(), p) <= EPSILON) {
                    hull.removeLast();
                }
                hull.add(p);
            }
            hull.removeLast();
        }
        return hull;
    }

    private static double turn(Vec3 a, Vec3 b, Vec3 c) {
        return (b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x);
    }

    private static double distance(Vec3 a, Vec3 b) {
        return Math.hypot(b.x - a.x, b.y - a.y);
    }

    private static void simplify(List<Vec3> ring) {
        for (int i = ring.size() - 1; i >= 0 && ring.size() >= 3; i--) {
            var a = ring.get(Math.floorMod(i - 1, ring.size()));
            var b = ring.get(i);
            var c = ring.get((i + 1) % ring.size());
            if (Math.abs(turn(a, b, c)) <= EPSILON * distance(a, c)) {
                ring.remove(i);
            }
        }
    }

    private static double depth(List<List<Vec3>> polygons, double x, double y) {
        double nearest = Double.POSITIVE_INFINITY;
        double inverse = 0;
        for (var hull : polygons) {
            var a = hull.getLast();
            for (var b : hull) {
                double dx = b.x - a.x;
                double dy = b.y - a.y;
                double t = Math.clamp(((x - a.x) * dx + (y - a.y) * dy) / (dx * dx + dy * dy), 0, 1);
                double error = Math.hypot(a.x + t * dx - x, a.y + t * dy - y);
                double z = a.z + t * (b.z - a.z);
                if (error < nearest - EPSILON || error <= EPSILON && z > inverse) {
                    inverse = z;
                    nearest = error;
                }
                a = b;
            }
        }
        return inverse;
    }

    private static double correction(double distance, double width) {
        double u = Math.max(0, 1 - distance / width);
        return width * u * u * u * (4 - u) / 16;
    }

    static List<Vec3> round(List<Vec3> ring) {
        int n = ring.size();
        var lengths = new double[n];
        var directions = new Vec3[n];
        double minX = ring.getFirst().x;
        double maxX = minX;
        double minY = ring.getFirst().y;
        double maxY = minY;
        for (int i = 0; i < n; i++) {
            var a = ring.get(i);
            var b = ring.get((i + 1) % n);
            double length = distance(a, b);
            lengths[i] = length;
            directions[i] = b.subtract(a).scale(1 / length);
            minX = Math.min(minX, a.x);
            maxX = Math.max(maxX, a.x);
            minY = Math.min(minY, a.y);
            maxY = Math.max(maxY, a.y);
        }
        double radius = Math.min(0.65, Math.min(maxX - minX, maxY - minY) * 0.38);
        var widths = new double[n];
        var turns = new Vec3[n];
        for (int i = 0; i < n; i++) {
            var before = directions[Math.floorMod(i - 1, n)];
            var after = directions[i];
            turns[i] = after.subtract(before);
            double cosine = before.x * after.x + before.y * after.y;
            widths[i] = radius * Math.clamp(1 - cosine, 0.38, 1);
        }
        // 沿闭合折线的弧长做抛物核卷积。转角修正项在两端的一、二阶导数均为零，
        // 与直线达到 G2 连续。短边两头的圆角可以自然重叠，视角切换时不会冒出尖角。
        var curve = new ArrayList<Vec3>();
        for (int i = 0; i < n; i++) {
            double length = lengths[i];
            int steps = Math.clamp((int) Math.ceil(length * 10 / Math.min(widths[i], widths[(i + 1) % n])), 1, 80);
            for (int step = 0; step < steps; step++) {
                double offset = length * step / steps;
                var point = ring.get(i).add(directions[i].scale(offset));
                for (int side = -1; side <= 1; side += 2) {
                    int j = side < 0 ? i : (i + 1) % n;
                    double delta = side < 0 ? offset : length - offset;
                    while (delta < radius) {
                        // 深度始终用同一核宽，避免短边两端不同的缩放使逆深度超出原始区间。
                        double offsetXY = correction(delta, widths[j]);
                        double offsetZ = correction(delta, radius);
                        var turn = turns[j];
                        point = point.add(turn.x * offsetXY, turn.y * offsetXY, turn.z * offsetZ);
                        int edge = side < 0 ? Math.floorMod(j - 1, n) : j;
                        delta += lengths[edge];
                        j = Math.floorMod(j + side, n);
                    }
                }
                curve.add(point);
            }
        }
        return curve;
    }
}
