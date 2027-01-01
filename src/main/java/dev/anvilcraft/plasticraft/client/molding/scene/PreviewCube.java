package dev.anvilcraft.plasticraft.client.molding.scene;

import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.List;

/** 在成型舱的源模型坐标中裁面，保留每个裁片所属的元素和原面的贴图坐标。 */
final class PreviewCube {
    private static final double EPSILON = 1e-7;
    private static final int[][] FACES = {
        {0, 4, 6, 2}, {1, 3, 7, 5},
        {0, 1, 5, 4}, {2, 6, 7, 3},
        {0, 2, 3, 1}, {4, 5, 7, 6}
    };
    private final Vector3d min = new Vector3d(Double.POSITIVE_INFINITY);
    private final Vector3d max = new Vector3d(Double.NEGATIVE_INFINITY);
    private final List<Plane> planes = new ArrayList<>(6);
    private final List<Vector3d> edges = new ArrayList<>(3);
    final List<Face> faces = new ArrayList<>(6);
    final boolean inward;

    PreviewCube(List<Vector3d> vertices, boolean inward) {
        this.inward = inward;
        for (int i = 1; i <= 4; i *= 2) {
            this.edges.add(new Vector3d(vertices.get(i)).sub(vertices.getFirst()));
        }
        for (var vertex : vertices) {
            this.min.min(vertex);
            this.max.max(vertex);
        }
        for (int[] indices : FACES) {
            var corners = List.of(vertices.get(indices[0]), vertices.get(indices[1]), vertices.get(indices[2]), vertices.get(indices[3]));
            var face = new Face(corners);
            this.faces.add(face);
            var normal = new Vector3d(face.normal);
            if (inward) {
                normal.negate();
            }
            this.planes.add(new Plane(normal, normal.dot(corners.getFirst())));
        }
    }

    void cut(List<PreviewCube> bodies, List<PreviewCube> cuts) {
        if (cuts.isEmpty() || bodies.isEmpty()) {
            return;
        }
        if (this.inward) {
            var touching = bodies.stream().filter(this::overlaps).toList();
            if (touching.isEmpty()) {
                return;
            }
            // 刀口与外壳齐平时，只保留背后仍有实体的内壁，管口两端都不能留下盖面。
            for (var face : this.faces) {
                var walls = new ArrayList<List<Vector3d>>();
                for (var body : touching) {
                    var remaining = new ArrayList<List<Vector3d>>();
                    for (var polygon : face.parts) {
                        var inside = body.split(polygon, face.normal, remaining, false);
                        if (!inside.isEmpty()) {
                            walls.add(inside);
                        }
                    }
                    face.parts = remaining;
                    if (remaining.isEmpty()) {
                        break;
                    }
                }
                face.parts = walls;
            }
        }
        boolean earlier = this.inward;
        for (var cut : cuts) {
            if (cut == this) {
                earlier = false;
                continue;
            }
            if (!this.touches(cut)) {
                continue;
            }
            for (var face : this.faces) {
                var remaining = new ArrayList<List<Vector3d>>();
                for (var polygon : face.parts) {
                    cut.split(polygon, face.normal, remaining, earlier);
                }
                face.parts = remaining;
            }
        }
    }

    private boolean overlaps(PreviewCube other) {
        if (!this.touches(other)) {
            return false;
        }
        // 旋转后的外接盒可能互相穿过，仍需按两组面法线和棱的叉积排除分离的立方体。
        var delta = new Vector3d(this.min).add(this.max).sub(other.min).sub(other.max);
        for (int i = 0; i < 3; i++) {
            if (this.separated(other, delta, this.planes.get(2 * i).normal)
                || this.separated(other, delta, other.planes.get(2 * i).normal)) {
                return false;
            }
            for (var edge : other.edges) {
                var axis = new Vector3d(this.edges.get(i)).cross(edge);
                if (axis.lengthSquared() > EPSILON * EPSILON && this.separated(other, delta, axis.normalize())) {
                    return false;
                }
            }
        }
        return true;
    }

    private boolean separated(PreviewCube other, Vector3d delta, Vector3d axis) {
        double span = 0;
        for (int i = 0; i < 3; i++) {
            span += Math.abs(this.edges.get(i).dot(axis)) + Math.abs(other.edges.get(i).dot(axis));
        }
        return Math.abs(delta.dot(axis)) >= span - EPSILON;
    }

    private boolean touches(PreviewCube other) {
        return this.min.x <= other.max.x + EPSILON && this.max.x >= other.min.x - EPSILON
            && this.min.y <= other.max.y + EPSILON && this.max.y >= other.min.y - EPSILON
            && this.min.z <= other.max.z + EPSILON && this.max.z >= other.min.z - EPSILON;
    }

    // 逐平面留下外侧裁片，尚在所有半空间内的部分才属于交集。
    private List<Vector3d> split(List<Vector3d> polygon, Vector3d normal, List<List<Vector3d>> outside, boolean removeShared) {
        var inside = polygon;
        int start = outside.size();
        for (var plane : this.planes) {
            double low = Double.POSITIVE_INFINITY;
            double high = Double.NEGATIVE_INFINITY;
            for (var point : inside) {
                double distance = plane.distance(point);
                low = Math.min(low, distance);
                high = Math.max(high, distance);
            }
            // 同向的重叠内壁由第一个负形绘制，相向接通的内壁两侧都要移除。
            if (low >= 0 && (high > 0 || !removeShared && plane.normal.dot(normal) < 0)) {
                outside.subList(start, outside.size()).clear();
                outside.add(polygon);
                return List.of();
            }
            if (high <= 0) {
                continue;
            }
            var front = new ArrayList<Vector3d>();
            var back = new ArrayList<Vector3d>();
            var previous = inside.getLast();
            double before = plane.distance(previous);
            for (var point : inside) {
                double after = plane.distance(point);
                if (before * after < 0) {
                    var intersection = new Vector3d(previous).lerp(point, before / (before - after));
                    front.add(intersection);
                    back.add(intersection);
                }
                if (after >= 0) {
                    front.add(point);
                }
                if (after <= 0) {
                    back.add(point);
                }
                previous = point;
                before = after;
            }
            outside.add(front);
            inside = back;
        }
        return inside;
    }

    private record Plane(Vector3d normal, double offset) {
        double distance(Vector3d point) {
            double distance = this.normal.dot(point) - this.offset;
            return Math.abs(distance) <= EPSILON ? 0 : distance;
        }
    }

    static final class Face {
        final List<Vector3d> corners;
        final Vector3d normal;
        List<List<Vector3d>> parts;

        Face(List<Vector3d> corners) {
            this.corners = corners;
            this.parts = List.of(corners);
            Vector3d u = new Vector3d(corners.get(1)).sub(corners.getFirst());
            Vector3d v = new Vector3d(corners.getLast()).sub(corners.getFirst());
            this.normal = u.cross(v).normalize();
        }
    }
}
