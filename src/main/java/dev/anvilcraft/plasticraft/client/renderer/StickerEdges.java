package dev.anvilcraft.plasticraft.client.renderer;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 在模型空间寻找棱线上的全部节点，长短边共用同一顶点，避免斜率舍入影响接缝。 */
final class StickerEdges {
    private static final double EPSILON = 1e-8;
    private final Map<Cell, Vec3> points = new HashMap<>();
    private @Nullable Nodes index;

    private record Cell(long x, long y, long z) {
        static Cell of(Vec3 point) {
            return new Cell((long) Math.floor(point.x / EPSILON), (long) Math.floor(point.y / EPSILON),
                (long) Math.floor(point.z / EPSILON));
        }
    }

    private Vec3 weld(Vec3 point) {
        var cell = Cell.of(point);
        Vec3 same = points.get(cell);
        if (same != null) {
            return same;
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    Vec3 nearby = points.get(new Cell(cell.x + dx, cell.y + dy, cell.z + dz));
                    if (nearby != null && nearby.distanceToSqr(point) <= EPSILON * EPSILON) {
                        return nearby;
                    }
                }
            }
        }
        points.put(cell, point);
        index = null;
        return point;
    }

    void index(List<Vec3> ring) {
        ring.forEach(this::weld);
    }

    List<Vec3> split(List<Vec3> ring) {
        Nodes tree = index;
        if (tree == null) {
            var vertices = points.values().toArray(Vec3[]::new);
            tree = new Nodes(vertices, 0, vertices.length);
            index = tree;
        }
        var result = new ArrayList<Vec3>(ring.size());
        for (int corner = 0; corner < ring.size(); corner++) {
            Vec3 start = weld(ring.get(corner));
            Vec3 end = weld(ring.get((corner + 1) % ring.size()));
            if (start.equals(end)) {
                continue;
            }
            result.add(start);
            Vec3 direction = end.subtract(start);
            List<Vec3> middle = new ArrayList<>();
            tree.collect(new AABB(start, end), start, end, direction, middle);
            middle.sort(Comparator.comparingDouble(point -> direction.dot(point.subtract(start))));
            result.addAll(middle);
        }
        return result;
    }

    /** 只检查与线段包围盒相交的点簇；节点是否共线由实际垂距决定。 */
    private static final class Nodes {
        private final AABB bounds;
        private final Vec3[] vertices;
        private final int first;
        private final int last;
        private final @Nullable Nodes left;
        private final @Nullable Nodes right;

        private Nodes(Vec3[] vertices, int first, int last) {
            this.vertices = vertices;
            this.first = first;
            this.last = last;
            AABB box = new AABB(vertices[first], vertices[first]);
            for (int index = first + 1; index < last; index++) {
                box = box.minmax(new AABB(vertices[index], vertices[index]));
            }
            this.bounds = box.inflate(EPSILON);
            if (last - first <= 12) {
                left = null;
                right = null;
            } else {
                double max = Math.max(box.getXsize(), Math.max(box.getYsize(), box.getZsize()));
                Comparator<Vec3> order = Comparator.comparingDouble(box.getXsize() == max ? point -> point.x
                    : box.getYsize() == max ? point -> point.y : point -> point.z);
                Arrays.sort(vertices, first, last, order);
                int pivot = first + (last - first) / 2;
                left = new Nodes(vertices, first, pivot);
                right = new Nodes(vertices, pivot, last);
            }
        }

        private void collect(AABB search, Vec3 start, Vec3 end, Vec3 direction, List<Vec3> output) {
            if (!bounds.intersects(search)) {
                return;
            }
            if (left != null && right != null) {
                left.collect(search, start, end, direction, output);
                right.collect(search, start, end, direction, output);
                return;
            }
            double length = direction.lengthSqr();
            for (int index = first; index < last; index++) {
                Vec3 point = vertices[index];
                Vec3 delta = point.subtract(start);
                double along = direction.dot(delta);
                if (point != start && point != end && along > 0 && along < length
                    && delta.cross(direction).lengthSqr() <= EPSILON * EPSILON * length) {
                    output.add(point);
                }
            }
        }
    }
}
