package dev.anvilcraft.plasticraft.entity.physics;

import dev.anvilcraft.plasticraft.entity.collision.PlasticConvexShape;
import dev.anvilcraft.plasticraft.entity.collision.PlasticEntityGeometry;
import it.unimi.dsi.fastutil.longs.Long2ByteMap;
import it.unimi.dsi.fastutil.longs.Long2ByteMaps;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.awt.geom.Area;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.stream.DoubleStream;

import static dev.anvilcraft.plasticraft.entity.physics.PlasticFaceSupport.GRID_TOLERANCE;

/** 将凸体的六向表面投影到各自的平面，缓存每个完整支撑面覆盖的网格。 */
final class PlasticSupportFaces {
    private static final double COPLANAR_TOLERANCE = 1e-3;
    private static final int[] EMPTY_RANGES = new int[0];
    // 此键的 X 坐标超出世界边界，不能代表一个可放置的导电格。
    private static final long UNALIGNED = Long.MAX_VALUE;
    private final @Nullable AABB unitBox;
    private final @Nullable AABB conductorBounds;
    private long lastConductor = UNALIGNED;
    private final List<Rectangle> rectangles;
    private final int[] ranges;
    private boolean initialized;

    PlasticSupportFaces(PlasticEntityGeometry.Oriented oriented, boolean conductive) {
        this.conductorBounds = conductive ? oriented.bounds() : null;
        List<PlasticConvexShape> shapes = oriented.convexShapes();
        if (shapes.size() == 1 && shapes.getFirst().isAxisAlignedBox()) {
            AABB bounds = shapes.getFirst().bounds();
            if (bounds.getXsize() == 1 && bounds.getYsize() == 1 && bounds.getZsize() == 1) {
                this.unitBox = bounds;
                this.rectangles = List.of();
                this.ranges = EMPTY_RANGES;
                return;
            }
        }
        this.unitBox = null;
        List<Rectangle> result = new ArrayList<>();
        for (Direction side : Direction.values()) {
            collect(shapes, side, result);
        }
        this.rectangles = List.copyOf(result);
        this.ranges = new int[5 * result.size()];
    }

    private static void collect(List<PlasticConvexShape> shapes, Direction side, List<Rectangle> result) {
        List<AABB> boxes = new ArrayList<>();
        List<PlasticSupportPolygon> polygons = new ArrayList<>();
        for (PlasticConvexShape shape : shapes) {
            if (shape.isAxisAlignedBox()) {
                AABB box = shape.bounds();
                boxes.add(side == Direction.UP ? box : new AABB(project(side, box.getMinPosition()), project(side, box.getMaxPosition())));
                continue;
            }
            for (PlasticConvexShape.Face face : shape.faces()) {
                Vec3 normal = face.normal();
                if (normal(side, normal.x, normal.y, normal.z) > 0
                    && Math.abs(across(side, normal.x, normal.y)) <= 1e-10
                    && Math.abs(along(side, normal.y, normal.z)) <= 1e-10) {
                    polygons.add(new PlasticSupportPolygon(side == Direction.UP ? face.vertices()
                        : face.vertices().stream().map(point -> project(side, point)).toList()));
                }
            }
        }
        double[] heights = DoubleStream.concat(
            boxes.stream().mapToDouble(box -> box.maxY), polygons.stream().mapToDouble(PlasticSupportPolygon::height)
        ).distinct().sorted().toArray();
        for (int start = 0; start < heights.length; start++) {
            for (int end = start; end < heights.length && heights[end] - heights[start] <= COPLANAR_TOLERANCE; end++) {
                double low = heights[start];
                double high = heights[end];
                List<AABB> layer = boxes.stream().filter(box -> box.maxY >= low && box.maxY <= high).toList();
                List<PlasticSupportPolygon> faces = polygons.stream()
                    .filter(polygon -> polygon.height() >= low && polygon.height() <= high).toList();
                Area covered = coveredAt(shapes, side, high);
                if (faces.isEmpty() && covered == null) {
                    if (!layer.isEmpty()) {
                        merge(layer, low, high, side, result);
                    }
                    continue;
                }
                Area union = PlasticSupportPolygon.union(faces, layer);
                if (covered != null) {
                    union.subtract(covered);
                }
                Rectangle2D bounds = union.getBounds2D();
                if (bounds.getWidth() >= 1 && bounds.getHeight() >= 1) {
                    result.add(new Rectangle(bounds.getMinX(), bounds.getMaxX(), bounds.getMinY(), bounds.getMaxY(),
                        low, high, side, union.isRectangular() ? null : new PlasticSupportPolygon.Coverage(union)));
                }
            }
        }
    }

    /** 切去从平面内侧延伸到外侧的实体截面，台阶下的内部接触面不能承托附件。 */
    private static @Nullable Area coveredAt(List<PlasticConvexShape> shapes, Direction side, double plane) {
        Area covered = null;
        for (PlasticConvexShape shape : shapes) {
            AABB bounds = shape.bounds();
            double first = normal(side, bounds.minX, bounds.minY, bounds.minZ);
            double last = normal(side, bounds.maxX, bounds.maxY, bounds.maxZ);
            double epsilon = 4 * Math.ulp(Math.max(Math.abs(plane), Math.max(Math.abs(first), Math.abs(last))));
            if (Math.min(first, last) > plane + epsilon || Math.max(first, last) <= plane + epsilon) {
                continue;
            }
            Area section;
            if (shape.isAxisAlignedBox()) {
                double u = across(side, bounds.minX, bounds.minY);
                double v = along(side, bounds.minY, bounds.minZ);
                section = new Area(new Rectangle2D.Double(u, v,
                    across(side, bounds.maxX, bounds.maxY) - u, along(side, bounds.maxY, bounds.maxZ) - v));
            } else {
                section = PlasticSupportPolygon.section(shape, side, plane);
            }
            if (!section.isEmpty()) {
                if (covered == null) {
                    covered = section;
                } else {
                    covered.add(section);
                }
            }
        }
        return covered;
    }

    private static void merge(List<AABB> boxes, double low, double high, Direction side, List<Rectangle> result) {
        if (boxes.size() == 1) {
            AABB box = boxes.getFirst();
            if (box.getXsize() >= 1 && box.getZsize() >= 1) {
                result.add(new Rectangle(box.minX, box.maxX, box.minZ, box.maxZ, low, high, side, null));
            }
            return;
        }

        double[] xs = edges(boxes, true);
        double[] zs = edges(boxes, false);
        if (xs[xs.length - 1] - xs[0] < 1 || zs[zs.length - 1] - zs[0] < 1) {
            return;
        }
        BitSet[] strips = new BitSet[xs.length - 1];
        Arrays.setAll(strips, ignored -> new BitSet(zs.length - 1));
        for (AABB box : boxes) {
            int first = Arrays.binarySearch(xs, box.minX);
            int last = Arrays.binarySearch(xs, box.maxX);
            int near = Arrays.binarySearch(zs, box.minZ);
            int far = Arrays.binarySearch(zs, box.maxZ);
            for (int strip = first; strip < last; strip++) {
                strips[strip].set(near, far);
            }
        }

        // 正方形跨过的每段横条必须共享连续的一格深度，孔洞会把这段深度截断。
        for (int left = 0; left < strips.length; left++) {
            BitSet common = (BitSet) strips[left].clone();
            for (int right = left; right < strips.length; right++) {
                common.and(strips[right]);
                if (common.isEmpty()) {
                    break;
                }
                if (xs[right + 1] - xs[left] < 1) {
                    continue;
                }
                for (int near = common.nextSetBit(0); near >= 0;) {
                    int far = common.nextClearBit(near);
                    if (zs[far] - zs[near] >= 1
                        && (left == 0 || strips[left - 1].nextClearBit(near) < far)
                        && (right + 1 == strips.length || strips[right + 1].nextClearBit(near) < far)) {
                        result.add(new Rectangle(xs[left], xs[right + 1], zs[near], zs[far], low, high, side, null));
                    }
                    near = common.nextSetBit(far);
                }
            }
        }
    }

    private static double[] edges(List<AABB> boxes, boolean alongX) {
        double[] coordinates = new double[2 * boxes.size()];
        int index = 0;
        for (AABB box : boxes) {
            coordinates[index++] = alongX ? box.minX : box.minZ;
            coordinates[index++] = alongX ? box.maxX : box.maxZ;
        }
        return Arrays.stream(coordinates).sorted().distinct().toArray();
    }

    private static Vec3 project(Direction side, Vec3 point) {
        return new Vec3(across(side, point.x, point.y), normal(side, point.x, point.y, point.z), along(side, point.y, point.z));
    }

    static double across(Direction side, double x, double y) {
        return side.getAxis() == Direction.Axis.X ? y : x;
    }

    static double along(Direction side, double y, double z) {
        return side.getAxis() == Direction.Axis.Z ? y : z;
    }

    static double normal(Direction side, double x, double y, double z) {
        return side.getAxis().choose(x, y, z) * side.getAxisDirection().getStep();
    }

    static long cellKey(Direction side, int u, int plane, int v) {
        int inside = side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? plane - 1 : -plane;
        return switch (side.getAxis()) {
            case X -> BlockPos.asLong(inside, u, v);
            case Y -> BlockPos.asLong(u, inside, v);
            case Z -> BlockPos.asLong(u, v, inside);
        };
    }

    boolean hasFullPatch(Direction side, double x, double y, double z) {
        if (this.unitBox != null) {
            return true;
        }
        double n = normal(side, x, y, z);
        double u = across(side, x, y);
        double v = along(side, y, z);
        for (Rectangle patch : this.rectangles) {
            if (patch.side == side && n >= patch.low - COPLANAR_TOLERANCE && n <= patch.high + COPLANAR_TOLERANCE
                && u >= patch.minX && u <= patch.maxX && v >= patch.minZ && v <= patch.maxZ
                && (patch.coverage == null || patch.coverage.fits(u - 0.5, v - 0.5, 0.5))) {
                return true;
            }
        }
        return false;
    }

    private static long alignedCell(AABB box, double dx, double dy, double dz) {
        double x = box.minX + dx;
        double y = box.minY + dy;
        double z = box.minZ + dz;
        int col = Mth.floor(x + 0.5);
        int row = Mth.floor(y + 0.5);
        int depth = Mth.floor(z + 0.5);
        if (Math.abs(x - col) > GRID_TOLERANCE || Math.abs(y - row) > GRID_TOLERANCE || Math.abs(z - depth) > GRID_TOLERANCE) {
            return UNALIGNED;
        }
        return BlockPos.asLong(col, row, depth);
    }

    Long2ByteMap cells(double dx, double dy, double dz, Long2ByteMap previous) {
        if (this.unitBox != null) {
            long key = alignedCell(this.unitBox, dx, dy, dz);
            if (key == UNALIGNED) {
                return Long2ByteMaps.EMPTY_MAP;
            }
            byte flags = (byte) (PlasticFaceSupport.ALL | (this.conductorBounds == null ? 0 : PlasticFaceSupport.CONDUCTOR));
            return previous.get(key) == flags && previous.size() == 1 ? previous : Long2ByteMaps.singleton(key, flags);
        }
        long conductor = this.conductorBounds == null ? UNALIGNED : alignedCell(this.conductorBounds, dx, dy, dz);
        boolean changed = !this.initialized || this.lastConductor != conductor;
        this.lastConductor = conductor;
        for (int index = 0; index < this.rectangles.size(); index++) {
            Rectangle face = this.rectangles.get(index);
            double u = across(face.side, dx, dy);
            double n = normal(face.side, dx, dy, dz);
            double v = along(face.side, dy, dz);
            int top = Mth.floor(face.low + n + 0.5);
            int firstX = Mth.ceil(face.minX + u - GRID_TOLERANCE);
            int lastX = Mth.floor(face.maxX + u - 1 + GRID_TOLERANCE);
            int firstZ = Mth.ceil(face.minZ + v - GRID_TOLERANCE);
            int lastZ = Mth.floor(face.maxZ + v - 1 + GRID_TOLERANCE);
            if (face.high + n > top + GRID_TOLERANCE || face.low + n < top - GRID_TOLERANCE
                || firstX > lastX || firstZ > lastZ) {
                firstX = 0;
                lastX = -1;
                firstZ = 0;
                lastZ = -1;
                top = 0;
            }
            int offset = 5 * index;
            if (this.ranges[offset] != firstX || this.ranges[offset + 1] != lastX
                || this.ranges[offset + 2] != firstZ || this.ranges[offset + 3] != lastZ
                || this.ranges[offset + 4] != top) {
                changed = true;
                this.ranges[offset] = firstX;
                this.ranges[offset + 1] = lastX;
                this.ranges[offset + 2] = firstZ;
                this.ranges[offset + 3] = lastZ;
                this.ranges[offset + 4] = top;
            }
            if (face.coverage != null && firstX <= lastX) {
                changed |= face.coverage.update(firstX, lastX, firstZ, lastZ, u, v, GRID_TOLERANCE);
            }
        }
        this.initialized = true;
        if (!changed) {
            return previous;
        }
        Long2ByteOpenHashMap cells = null;
        for (int index = 0; index < this.rectangles.size(); index++) {
            int offset = 5 * index;
            int bit = 0;
            Rectangle face = this.rectangles.get(index);
            for (int x = this.ranges[offset]; x <= this.ranges[offset + 1]; x++) {
                for (int z = this.ranges[offset + 2]; z <= this.ranges[offset + 3]; z++, bit++) {
                    if (face.coverage != null && !face.coverage.contains(bit)) {
                        continue;
                    }
                    long key = cellKey(face.side, x, this.ranges[offset + 4], z);
                    if (cells == null) {
                        cells = new Long2ByteOpenHashMap(4);
                    }
                    cells.put(key, (byte) (cells.get(key) | PlasticFaceSupport.bit(face.side)));
                }
            }
        }
        if (cells == null) {
            return Long2ByteMaps.EMPTY_MAP;
        }
        if (conductor != UNALIGNED && cells.containsKey(conductor)) {
            cells.put(conductor, (byte) (cells.get(conductor) | PlasticFaceSupport.CONDUCTOR));
        }
        return cells.equals(previous) ? previous : cells;
    }

    private record Rectangle(
        double minX, double maxX, double minZ, double maxZ, double low, double high, Direction side,
        PlasticSupportPolygon.@Nullable Coverage coverage
    ) {
    }
}
