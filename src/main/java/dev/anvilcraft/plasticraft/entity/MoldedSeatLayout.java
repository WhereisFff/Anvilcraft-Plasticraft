package dev.anvilcraft.plasticraft.entity;

import dev.anvilcraft.plasticraft.entity.collision.PlasticConvexShape;
import dev.anvilcraft.plasticraft.entity.collision.PlasticEntityGeometry;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 从朝上的可见表面划分坐面。坐点相对实体原点，移动时只需平移。 */
final class MoldedSeatLayout {
    private static final int PIXELS = 16;
    private static final int MIN_SUPPORT = 8;
    private static final int SEAT_PITCH = 14;
    private static final double EPSILON = 1e-6;
    private final Vec3 origin;
    private final int width;
    private final int depth;
    private final double[] heights;

    private MoldedSeatLayout(AABB bounds) {
        // 以制品像素网格为准，偏出半个像素的装饰不会平移整张坐板的采样点。
        double x = Math.floor(bounds.minX * PIXELS + EPSILON);
        double z = Math.floor(bounds.minZ * PIXELS + EPSILON);
        this.origin = new Vec3(x / PIXELS, 0, z / PIXELS);
        this.width = Math.max(1, (int) Math.ceil(bounds.maxX * PIXELS - x - EPSILON));
        this.depth = Math.max(1, (int) Math.ceil(bounds.maxZ * PIXELS - z - EPSILON));
        this.heights = new double[this.width * this.depth];
        Arrays.fill(this.heights, Double.NEGATIVE_INFINITY);
    }

    static List<Surface> analyze(PlasticEntityGeometry geometry, PlasticEntityOrientation orientation) {
        var box = geometry.collisionBoxAt(Vec3.ZERO, orientation);
        AABB bounds = box.bounds();
        var layout = new MoldedSeatLayout(bounds);
        for (PlasticConvexShape shape : box.convexComponents()) {
            for (var face : shape.faces()) {
                if (face.normal().y > EPSILON) {
                    layout.project(face.vertices());
                }
            }
        }
        for (var sheet : geometry.sheetFaces()) {
            layout.project(sheet.vertices().stream()
                .map(point -> geometry.worldPointAt(Vec3.ZERO, orientation, point)).toList());
        }
        return layout.surfaces(bounds);
    }

    private void project(List<Vec3> polygon) {
        Vec3 first = this.pixel(polygon.getFirst());
        for (int i = 2; i < polygon.size(); i++) {
            this.projectTriangle(first, this.pixel(polygon.get(i - 1)), this.pixel(polygon.get(i)));
        }
    }

    private Vec3 pixel(Vec3 point) {
        return point.subtract(this.origin).scale(PIXELS);
    }

    // 在像素中心插值真实面高，斜靠背的外接盒不能遮掉整个坐板。
    private void projectTriangle(Vec3 a, Vec3 b, Vec3 c) {
        Vec3 u = b.subtract(a);
        Vec3 v = c.subtract(a);
        double det = u.x * v.z - u.z * v.x;
        if (Math.abs(det) < EPSILON) {
            return;
        }
        int minX = Math.max(0, (int) Math.floor(Math.min(a.x, Math.min(b.x, c.x))));
        int minZ = Math.max(0, (int) Math.floor(Math.min(a.z, Math.min(b.z, c.z))));
        int endX = Math.min(this.width, (int) Math.ceil(Math.max(a.x, Math.max(b.x, c.x))));
        int endZ = Math.min(this.depth, (int) Math.ceil(Math.max(a.z, Math.max(b.z, c.z))));
        for (int z = minZ; z < endZ; z++) {
            for (int x = minX; x < endX; x++) {
                double dx = x + 0.5 - a.x;
                double dz = z + 0.5 - a.z;
                double s = (dx * v.z - dz * v.x) / det;
                double t = (dz * u.x - dx * u.z) / det;
                if (s >= -EPSILON && t >= -EPSILON && s + t <= 1 + EPSILON) {
                    int index = z * this.width + x;
                    this.heights[index] = Math.max(this.heights[index], a.y + s * u.y + t * v.y);
                }
            }
        }
    }

    private List<Surface> surfaces(AABB bounds) {
        // 只跨过两侧等高的一像素缝隙，保留扶手、靠背与坐面间的高度差。
        double[] samples = this.heights.clone();
        for (int i = 0; i < samples.length; i++) {
            if (i % this.width > 0 && i % this.width < this.width - 1) {
                this.bridge(samples, i, 1);
            }
            if (i >= this.width && i < samples.length - this.width) {
                this.bridge(samples, i, this.width);
            }
        }
        List<Surface> result = new ArrayList<>();
        int[] queue = new int[samples.length];
        boolean[] visited = new boolean[samples.length];
        for (int start = 0; start < samples.length; start++) {
            if (visited[start] || !Double.isFinite(this.heights[start])) {
                continue;
            }
            int size = 1;
            queue[0] = start;
            visited[start] = true;
            int left = this.width;
            int right = 0;
            int front = this.depth;
            int back = 0;
            for (int head = 0; head < size; head++) {
                int i = queue[head];
                int x = i % this.width;
                int z = i / this.width;
                left = Math.min(left, x);
                right = Math.max(right, x + 1);
                front = Math.min(front, z);
                back = Math.max(back, z + 1);
                if (x > 0) {
                    size = this.visit(start, i - 1, queue, size, visited);
                }
                if (x + 1 < this.width) {
                    size = this.visit(start, i + 1, queue, size, visited);
                }
                if (z > 0) {
                    size = this.visit(start, i - this.width, queue, size, visited);
                }
                if (z + 1 < this.depth) {
                    size = this.visit(start, i + this.width, queue, size, visited);
                }
            }
            this.addSurface(result, queue, size, left, front, right - left, back - front);
        }
        result.sort(Comparator.comparingInt((Surface surface) -> surface.support).reversed());
        if (result.isEmpty()) {
            // 竖直薄片、亚像素模型也允许作为单人座位。
            Vec3 top = new Vec3(bounds.getCenter().x, bounds.maxY, bounds.getCenter().z);
            return List.of(new Surface(top.add(-0.5 / PIXELS, 0, -0.5 / PIXELS), 1, 1, new int[]{1}, 1));
        }
        if (result.getFirst().support < MIN_SUPPORT) {
            return List.of(result.getFirst());
        }
        result.removeIf(surface -> surface.support < MIN_SUPPORT);
        return List.copyOf(result);
    }

    private void bridge(double[] samples, int i, int step) {
        double a = samples[i - step];
        double b = samples[i + step];
        if (Math.abs(a - b) < EPSILON && this.heights[i] < a) {
            this.heights[i] = a;
        }
    }

    private int visit(int start, int next, int[] queue, int size, boolean[] visited) {
        if (!visited[next] && Math.round(this.heights[next]) == Math.round(this.heights[start])) {
            visited[next] = true;
            queue[size++] = next;
        }
        return size;
    }

    private void addSurface(List<Surface> result, int[] queue, int size, int left, int front, int w, int d) {
        // 用最大内接正方形衡量支撑宽度，避免把中空框架或狭长扶手算作座位。
        int[] squares = new int[w * d];
        double y = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < size; i++) {
            int index = queue[i];
            squares[(index / this.width - front) * w + index % this.width - left] = 1;
            y = Math.max(y, this.heights[index]);
        }
        int best = 0;
        for (int i = 0; i < squares.length; i++) {
            if (squares[i] == 0) {
                continue;
            }
            if (i % w > 0 && i >= w) {
                squares[i] += Math.min(squares[i - w - 1], Math.min(squares[i - 1], squares[i - w]));
            }
            best = Math.max(best, squares[i]);
        }
        Vec3 corner = this.origin.add((double) left / PIXELS, y / PIXELS, (double) front / PIXELS);
        result.add(new Surface(corner, w, d, squares, best));
    }

    static final class Surface {
        private final Vec3 corner;
        private final int width;
        private final int depth;
        private final int[] squares;
        private final int support;
        private final Map<Integer, List<Vec3>> placesByWidth = new HashMap<>();

        private Surface(Vec3 corner, int width, int depth, int[] squares, int support) {
            this.corner = corner;
            this.width = width;
            this.depth = depth;
            this.squares = squares;
            this.support = support;
        }

        List<Vec3> places(double riderWidth) {
            // 最小模型也能坐一名玩家。大型生物按实际体宽重新分格，不能挤在相邻两个小座之间。
            int diameter = (int) Math.ceil(riderWidth * PIXELS - EPSILON);
            if (diameter > Math.max(10, this.support)) {
                return List.of();
            }
            return this.placesByWidth.computeIfAbsent(diameter, this::divide);
        }

        private List<Vec3> divide(int diameter) {
            int pitch = this.support < MIN_SUPPORT ? Integer.MAX_VALUE : Math.max(SEAT_PITCH, diameter);
            int columns = Math.max(1, this.width / pitch);
            int rows = Math.max(1, this.depth / pitch);
            List<Vec3> points = new ArrayList<>(columns * rows);
            for (int z = 0; z < rows; z++) {
                for (int x = 0; x < columns; x++) {
                    this.addPlace(points, diameter, x * this.width / columns, z * this.depth / rows,
                        (x + 1) * this.width / columns, (z + 1) * this.depth / rows);
                }
            }
            if (points.isEmpty()) {
                this.addPlace(points, diameter, 0, 0, this.width, this.depth);
            }
            return List.copyOf(points);
        }

        // 每格分别寻找最宽且最靠近格心的支撑面，长凳缺角时仍保留其他坐点，L 形的空角不载人。
        private void addPlace(List<Vec3> points, int diameter, int left, int front, int right, int back) {
            int best = 0;
            double centerX = 0;
            double centerZ = 0;
            double distance = Double.MAX_VALUE;
            for (int z = front; z < back; z++) {
                for (int x = left; x < right; x++) {
                    int size = Math.min(this.squares[z * this.width + x], Math.min(x - left, z - front) + 1);
                    if (size < best) {
                        continue;
                    }
                    double cx = x + 1 - size * 0.5;
                    double cz = z + 1 - size * 0.5;
                    double offset = Math.abs(cx - (left + right) * 0.5) + Math.abs(cz - (front + back) * 0.5);
                    if (size > best || offset < distance) {
                        best = size;
                        centerX = cx;
                        centerZ = cz;
                        distance = offset;
                    }
                }
            }
            if (best >= Math.min(this.support, Math.max(MIN_SUPPORT, diameter))) {
                points.add(this.corner.add(centerX / PIXELS, 0, centerZ / PIXELS));
            }
        }
    }
}
