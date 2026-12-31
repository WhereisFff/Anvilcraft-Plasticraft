package dev.anvilcraft.plasticraft.client.renderer;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** 凹棱两侧外偏后会相穿，以相邻裁片在接缝厚度内的棱柱裁出公共交线。 */
final class StickerCrease {
    private static final double EPSILON = 1e-9;
    private final int owner;
    private final AABB bounds;
    private final List<Limit> limits = new ArrayList<>();

    StickerCrease(int owner, List<Vec3> ring, Vec3 normal, double bias) {
        this.owner = owner;
        this.bounds = bounds(ring).inflate(bias + EPSILON);
        double depth = normal.dot(ring.getFirst());
        limits.add(new Limit(normal, depth + bias));
        limits.add(new Limit(normal.scale(-1), -depth + bias));
        for (int index = 0; index < ring.size(); index++) {
            Vec3 start = ring.get(index);
            Vec3 edge = ring.get((index + 1) % ring.size()).subtract(start);
            Vec3 outward = edge.cross(normal);
            if (outward.lengthSqr() > EPSILON * EPSILON) {
                outward = outward.scale(1 / outward.length());
                limits.add(new Limit(outward, outward.dot(start)));
            }
        }
    }

    static AABB bounds(List<Vec3> ring) {
        Vec3 first = ring.getFirst();
        AABB box = new AABB(first, first);
        for (var point : ring) {
            box = box.minmax(new AABB(point, point));
        }
        return box;
    }

    boolean touches(AABB box) {
        return bounds.intersects(box);
    }

    void subtract(List<Vec3> polygon, int source, List<List<Vec3>> visible) {
        for (var limit : limits) {
            double minimum = Double.POSITIVE_INFINITY;
            double maximum = Double.NEGATIVE_INFINITY;
            for (var point : polygon) {
                double distance = limit.distance(point);
                minimum = Math.min(minimum, distance);
                maximum = Math.max(maximum, distance);
            }
            // 两片的端盖可能共面，保留一侧，防止出现空洞或重复混色。
            if (minimum > EPSILON || minimum >= -EPSILON && (maximum > EPSILON || source < owner)) {
                visible.add(polygon);
                return;
            }
        }
        List<Vec3> inside = polygon;
        for (var limit : limits) {
            List<Vec3> rest = new ArrayList<>();
            List<Vec3> outside = new ArrayList<>();
            var previous = inside.getLast();
            double before = limit.distance(previous);
            boolean cut = false;
            for (var point : inside) {
                double after = limit.distance(point);
                cut |= after > 0;
                if (before * after < 0) {
                    Vec3 split = previous.lerp(point, before / (before - after));
                    rest.add(split);
                    outside.add(split);
                }
                if (after <= 0) {
                    rest.add(point);
                }
                if (after >= 0) {
                    outside.add(point);
                }
                previous = point;
                before = after;
            }
            if (cut && outside.size() >= 3) {
                visible.add(outside);
            }
            if (rest.size() < 3) {
                break;
            }
            inside = rest;
        }
    }

    private record Limit(Vec3 normal, double depth) {
        double distance(Vec3 point) {
            double signed = normal.dot(point) - depth;
            return Math.abs(signed) < EPSILON ? 0 : signed;
        }
    }
}
