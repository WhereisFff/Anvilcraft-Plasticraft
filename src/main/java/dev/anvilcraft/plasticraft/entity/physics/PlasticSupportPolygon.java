package dev.anvilcraft.plasticraft.entity.physics;

import dev.anvilcraft.plasticraft.entity.collision.PlasticConvexShape;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.awt.geom.Area;
import java.awt.geom.Path2D;
import java.awt.geom.PathIterator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.DoubleUnaryOperator;
import java.util.stream.DoubleStream;

/** 以局部 XZ 坐标表示单个凸体面的二维投影。 */
record PlasticSupportPolygon(List<Vec3> vertices) {
    double height() {
        return this.vertices.getFirst().y;
    }

    static Area section(PlasticConvexShape shape, Direction side, double plane) {
        List<Vec3> points = new ArrayList<>();
        for (PlasticConvexShape.Edge edge : shape.edges()) {
            Vec3 start = edge.start();
            Vec3 end = edge.end();
            double from = PlasticSupportFaces.normal(side, start.x, start.y, start.z);
            double to = PlasticSupportFaces.normal(side, end.x, end.y, end.z);
            if (from == plane) {
                points.add(start);
            }
            if (to == plane) {
                points.add(end);
            }
            if (from < plane && to > plane || from > plane && to < plane) {
                points.add(start.lerp(end, (plane - from) / (to - from)));
            }
        }
        if (points.size() < 3) {
            return new Area();
        }
        double centerU = points.stream().mapToDouble(p -> PlasticSupportFaces.across(side, p.x, p.y)).average().orElseThrow();
        double centerV = points.stream().mapToDouble(p -> PlasticSupportFaces.along(side, p.y, p.z)).average().orElseThrow();
        points.sort(Comparator.comparingDouble(p -> Math.atan2(PlasticSupportFaces.along(side, p.y, p.z) - centerV,
            PlasticSupportFaces.across(side, p.x, p.y) - centerU)));
        Path2D.Double path = new Path2D.Double();
        for (int i = 0; i < points.size(); i++) {
            Vec3 p = points.get(i);
            double u = PlasticSupportFaces.across(side, p.x, p.y);
            double v = PlasticSupportFaces.along(side, p.y, p.z);
            if (i == 0) {
                path.moveTo(u, v);
            } else {
                path.lineTo(u, v);
            }
        }
        path.closePath();
        return new Area(path);
    }

    static Area union(List<PlasticSupportPolygon> polygons, List<AABB> boxes) {
        boolean shared = polygons.size() > 1 || !boxes.isEmpty();
        DoubleUnaryOperator xs = shared ? new Coordinates(polygons, boxes, true) : DoubleUnaryOperator.identity();
        DoubleUnaryOperator zs = shared ? new Coordinates(polygons, boxes, false) : DoubleUnaryOperator.identity();
        Area union = new Area();
        Path2D.Double path = new Path2D.Double();
        for (PlasticSupportPolygon polygon : polygons) {
            Vec3 first = polygon.vertices.getFirst();
            path.moveTo(xs.applyAsDouble(first.x), zs.applyAsDouble(first.z));
            for (int index = 1; index < polygon.vertices.size(); index++) {
                Vec3 point = polygon.vertices.get(index);
                path.lineTo(xs.applyAsDouble(point.x), zs.applyAsDouble(point.z));
            }
            path.closePath();
            union.add(new Area(path));
            path.reset();
        }
        for (AABB box : boxes) {
            double left = xs.applyAsDouble(box.minX);
            double right = xs.applyAsDouble(box.maxX);
            double near = zs.applyAsDouble(box.minZ);
            double far = zs.applyAsDouble(box.maxZ);
            path.moveTo(left, near);
            path.lineTo(right, near);
            path.lineTo(right, far);
            path.lineTo(left, far);
            path.closePath();
            union.add(new Area(path));
            path.reset();
        }
        return union;
    }

    private static final class Coordinates implements DoubleUnaryOperator {
        private final double[] values;
        private final double[] representatives;

        Coordinates(List<PlasticSupportPolygon> polygons, List<AABB> boxes, boolean alongX) {
            this.values = DoubleStream.concat(
                polygons.stream().flatMap(polygon -> polygon.vertices.stream()).mapToDouble(p -> alongX ? p.x : p.z),
                boxes.stream().flatMapToDouble(b -> alongX ? DoubleStream.of(b.minX, b.maxX) : DoubleStream.of(b.minZ, b.maxZ))
            ).sorted().toArray();
            this.representatives = new double[this.values.length];
            double extent = Math.max(Math.abs(this.values[0]), Math.abs(this.values[this.values.length - 1]));
            double tolerance = 4 * Math.ulp(extent);
            for (int first = 0; first < this.values.length;) {
                int end = first + 1;
                double representative = this.values[first];
                // 以组首限制跨度，避免一串相邻坐标将真实缝隙逐步合并。
                while (end < this.values.length && this.values[end] - this.values[first] <= tolerance) {
                    double next = this.values[end++];
                    // 尾零较多的原始坐标可保留整数等精确模型边界，也不会引入新的坐标。
                    if (Long.numberOfTrailingZeros(Double.doubleToRawLongBits(next))
                        > Long.numberOfTrailingZeros(Double.doubleToRawLongBits(representative))) {
                        representative = next;
                    }
                }
                Arrays.fill(this.representatives, first, end, representative);
                first = end;
            }
        }

        @Override
        public double applyAsDouble(double value) {
            return this.representatives[Arrays.binarySearch(this.values, value)];
        }
    }

    /** 仅保留合并后的轮廓，内部共享的棱不参与支撑边界计算。 */
    static final class Coverage {
        private final List<Segment> boundary = new ArrayList<>();
        private final List<Segment> contacts = new ArrayList<>();
        private final BitSet supported = new BitSet();

        Coverage(Area area) {
            Set<Segment> candidates = new LinkedHashSet<>();
            double[] coordinates = new double[6];
            double startX = 0;
            double startZ = 0;
            double x = 0;
            double z = 0;
            for (PathIterator path = area.getPathIterator(null); !path.isDone(); path.next()) {
                int type = path.currentSegment(coordinates);
                if (type == PathIterator.SEG_MOVETO) {
                    startX = x = coordinates[0];
                    startZ = z = coordinates[1];
                } else {
                    double nextX = type == PathIterator.SEG_CLOSE ? startX : coordinates[0];
                    double nextZ = type == PathIterator.SEG_CLOSE ? startZ : coordinates[1];
                    if (x != nextX || z != nextZ) {
                        this.boundary.add(new Segment(x, z, nextX - x, nextZ - z));
                        addCandidates(candidates, x, z, nextX, nextZ);
                    }
                    x = nextX;
                    z = nextZ;
                }
            }
            Interval[] intervals = new Interval[this.boundary.size()];
            Arrays.setAll(intervals, ignored -> new Interval());
            for (Segment candidate : candidates) {
                this.trim(candidate, intervals);
            }
        }

        private void trim(Segment candidate, Interval[] intervals) {
            int count = 0;
            for (int index = 0; index < this.boundary.size(); index++) {
                if (this.boundary.get(index).blocks(candidate, intervals[count])) {
                    count++;
                }
            }
            Arrays.sort(intervals, 0, count, Comparator.comparingDouble(interval -> interval.start));
            double start = 0;
            // 开区间内有轮廓边穿过方格内部，两段禁区仅在端点相接时须保留该孤立点。
            for (int index = 0; index < count; index++) {
                Interval interval = intervals[index];
                if (interval.start >= start) {
                    this.keep(candidate, start, interval.start);
                }
                start = Math.max(start, interval.end);
                if (start > 1) {
                    return;
                }
            }
            this.keep(candidate, start, 1);
        }

        private void keep(Segment candidate, double start, double end) {
            double middle = (start + end) * 0.5;
            if (this.centerInside(candidate.x + candidate.dx * middle, candidate.z + candidate.dz * middle)) {
                this.contacts.add(new Segment(candidate.x + candidate.dx * start, candidate.z + candidate.dz * start,
                    candidate.dx * (end - start), candidate.dz * (end - start)));
            }
        }

        private static void addCandidates(Set<Segment> candidates, double x, double z, double nextX, double nextZ) {
            // 方格角触及轮廓边或轮廓顶点触及方格边时，单位方格的覆盖状态才可能改变。
            for (int i = 0; i <= 1; i++) {
                for (int j = 0; j <= 1; j++) {
                    candidates.add(new Segment(x - i, z - j, nextX - x, nextZ - z));
                }
                candidates.add(new Segment(x - 1, z - i, 1, 0));
                candidates.add(new Segment(x - i, z - 1, 0, 1));
            }
        }

        boolean contains(int bit) {
            return this.supported.get(bit);
        }

        boolean update(int firstX, int lastX, int firstZ, int lastZ, double dx, double dz, double tolerance) {
            boolean changed = false;
            int bit = 0;
            for (int x = firstX; x <= lastX; x++) {
                for (int z = firstZ; z <= lastZ; z++, bit++) {
                    boolean value = this.fits(x - dx, z - dz, tolerance);
                    if (value != this.supported.get(bit)) {
                        changed = true;
                        this.supported.set(bit, value);
                    }
                }
            }
            return changed;
        }

        boolean fits(double x, double z, double tolerance) {
            for (int index = 0; index < this.contacts.size(); index++) {
                if (this.contacts.get(index).intersects(x, z, tolerance)) {
                    return true;
                }
            }
            if (!this.centerInside(x, z)) {
                return false;
            }
            for (int index = 0; index < this.boundary.size(); index++) {
                if (this.boundary.get(index).entersSquare(x, z)) {
                    return false;
                }
            }
            return true;
        }

        private boolean centerInside(double x, double z) {
            double middleX = x + 0.5;
            double middleZ = z + 0.5;
            boolean inside = false;
            for (int index = 0; index < this.boundary.size(); index++) {
                Segment edge = this.boundary.get(index);
                if ((edge.z > middleZ) != (edge.z + edge.dz > middleZ)
                    && edge.x + (middleZ - edge.z) * edge.dx / edge.dz > middleX) {
                    inside = !inside;
                }
            }
            return inside;
        }
    }

    private static final class Interval {
        private double start;
        private double end;

        private boolean clip(double origin, double delta, double min, double max) {
            if (delta == 0) {
                return origin > min && origin < max;
            }
            this.start = Math.max(this.start, ((delta > 0 ? min : max) - origin) / delta);
            this.end = Math.min(this.end, ((delta > 0 ? max : min) - origin) / delta);
            return this.start < this.end && this.start < 1 && this.end > 0;
        }
    }

    private record Segment(double x, double z, double dx, double dz) {
        // 线段与开方格的分离轴只有 X、Z 和线段法线。平移期间，每条轴都裁出一个开区间。
        private boolean blocks(Segment candidate, Interval interval) {
            interval.start = Double.NEGATIVE_INFINITY;
            interval.end = Double.POSITIVE_INFINITY;
            return interval.clip(candidate.x - this.x, candidate.dx, Math.min(0, this.dx) - 1, Math.max(0, this.dx))
                && interval.clip(candidate.z - this.z, candidate.dz, Math.min(0, this.dz) - 1, Math.max(0, this.dz))
                && interval.clip((candidate.x - this.x) * this.dz - (candidate.z - this.z) * this.dx,
                    candidate.dx * this.dz - candidate.dz * this.dx,
                    Math.min(0, -this.dz) + Math.min(0, this.dx), Math.max(0, -this.dz) + Math.max(0, this.dx));
        }

        private boolean entersSquare(double left, double near) {
            double offsetX = left - this.x;
            double offsetZ = near - this.z;
            double normal = offsetX * this.dz - offsetZ * this.dx;
            return offsetX > Math.min(0, this.dx) - 1 && offsetX < Math.max(0, this.dx)
                && offsetZ > Math.min(0, this.dz) - 1 && offsetZ < Math.max(0, this.dz)
                && normal > Math.min(0, -this.dz) + Math.min(0, this.dx)
                && normal < Math.max(0, -this.dz) + Math.max(0, this.dx);
        }

        private boolean intersects(double centerX, double centerZ, double tolerance) {
            double offsetX = centerX - this.x;
            double offsetZ = centerZ - this.z;
            // 窗口与可行线段相切也算覆盖，三个投影均取闭区间。
            return offsetX >= Math.min(0, this.dx) - tolerance && offsetX <= Math.max(0, this.dx) + tolerance
                && offsetZ >= Math.min(0, this.dz) - tolerance && offsetZ <= Math.max(0, this.dz) + tolerance
                && Math.abs(offsetX * this.dz - offsetZ * this.dx) <= tolerance * (Math.abs(this.dx) + Math.abs(this.dz));
        }
    }
}
