package dev.anvilcraft.plasticraft.molding.bake;

import dev.anvilcraft.plasticraft.molding.bake.MoldingModelBaker.ElementGeometry;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.DoubleStream;

/** 斜管和小数尺寸的管壁按相邻端面划分区间，避免制造网格的阶梯多算开口或改变间距。 */
final class ChutePlanes {
    private static final double EPSILON = 1e-7;
    private static final Frame AXES = new Frame(Direction.EAST.getUnitVec3(), Direction.UP.getUnitVec3(), Direction.SOUTH.getUnitVec3());

    private ChutePlanes() {
    }

    static Optional<List<ChutePort>> exact(List<ElementGeometry> elements, List<ChutePort> grid) {
        if (elements.stream().allMatch(element -> Frame.of(element) == AXES && element.vertices().stream()
            .allMatch(p -> p.x() == Math.rint(p.x()) && p.y() == Math.rint(p.y()) && p.z() == Math.rint(p.z())))) {
            return Optional.empty();
        }
        var whole = Frame.of(elements.getFirst()).measure(elements);
        if (whole.isPresent()) {
            return whole;
        }
        // 不同朝向的独立装饰不应改变管口，只有坐标系不一致才按接触关系拆分。
        var boxes = elements.stream().map(element -> bounds(element.vertices().stream().map(ChutePlanes::point).toList())).toList();
        BitSet pending = new BitSet();
        pending.set(0, elements.size());
        List<ChutePort> ports = List.of();
        while (!pending.isEmpty()) {
            var group = connected(boxes, pending).stream().map(elements::get).toList();
            if (group.size() < 2) {
                continue;
            }
            var measured = group.size() == elements.size() ? whole : Frame.of(group.getFirst()).measure(group);
            if (measured.isEmpty()) {
                return refine(elements, grid);
            }
            if (!measured.get().isEmpty()) {
                if (!ports.isEmpty()) {
                    return Optional.of(List.of());
                }
                ports = measured.get();
            }
        }
        return Optional.of(ports);
    }

    /** 分段转弯时只校正已连通的外口，禁止把两段交叠处的内部端面当作额外管口。 */
    private static Optional<List<ChutePort>> refine(List<ElementGeometry> elements, List<ChutePort> grid) {
        if (grid.isEmpty()) {
            return Optional.empty();
        }
        var families = new LinkedHashMap<Frame, List<ElementGeometry>>();
        for (var element : elements) {
            var axes = Frame.of(element);
            var basis = families.keySet().stream().filter(frame -> frame.parallel(axes.horizontal) && frame.parallel(axes.vertical))
                .findFirst().orElse(axes);
            families.computeIfAbsent(basis, ignored -> new ArrayList<>()).add(element);
        }
        if (families.size() < 2) {
            return Optional.empty();
        }
        var candidates = new ArrayList<ChutePort>();
        for (var entry : families.entrySet()) {
            if (entry.getValue().size() >= 2) {
                entry.getKey().measure(entry.getValue()).ifPresent(candidates::addAll);
            }
        }
        var ports = new LinkedHashSet<ChutePort>();
        for (var step : grid) {
            ChutePort match = step;
            double distance = Double.POSITIVE_INFINITY;
            for (var port : candidates) {
                if (port.normal().dot(step.normal()) <= EPSILON
                    || !port.opening().inflate(1 / 16d).intersects(step.opening())) {
                    continue;
                }
                double separation = port.center().distanceToSqr(step.center());
                if (separation < distance) {
                    match = port;
                    distance = separation;
                }
            }
            ports.add(match);
        }
        return ports.size() >= 2 ? Optional.of(List.copyOf(ports)) : Optional.empty();
    }

    private static List<Integer> connected(List<AABB> boxes, BitSet pending) {
        var group = new ArrayList<Integer>();
        int first = pending.nextSetBit(0);
        group.add(first);
        pending.clear(first);
        for (int i = 0; i < group.size(); i++) {
            var box = boxes.get(group.get(i)).inflate(EPSILON);
            for (int j = pending.nextSetBit(0); j >= 0; j = pending.nextSetBit(j + 1)) {
                if (box.intersects(boxes.get(j))) {
                    group.add(j);
                    pending.clear(j);
                }
            }
        }
        return group;
    }

    private static AABB bounds(List<Vec3> points) {
        var box = new AABB(points.getFirst(), points.getFirst());
        for (var p : points) {
            box = box.minmax(new AABB(p, p));
        }
        return box;
    }

    private static Vec3 point(MoldingVec3 value) {
        return new Vec3(value.x(), value.y(), value.z());
    }

    private record Frame(Vec3 horizontal, Vec3 vertical, Vec3 depth) {
        private static Frame of(ElementGeometry element) {
            var vertices = element.vertices();
            Vec3 origin = point(vertices.getFirst());
            Vec3 first = point(vertices.get(1)).subtract(origin).normalize();
            Vec3 third = first.cross(point(vertices.get(2)).subtract(origin)).normalize();
            if (cardinal(first) && cardinal(third)) {
                return AXES;
            }
            return new Frame(first, third.cross(first), third);
        }

        private boolean parallel(Vec3 axis) {
            return Math.abs(axis.dot(this.horizontal)) > 1 - EPSILON || Math.abs(axis.dot(this.vertical)) > 1 - EPSILON
                || Math.abs(axis.dot(this.depth)) > 1 - EPSILON;
        }

        private static boolean cardinal(Vec3 axis) {
            return axis.distanceToSqr(Direction.getApproximateNearest(axis).getUnitVec3()) < EPSILON * EPSILON;
        }

        private Vec3 local(MoldingVec3 vertex) {
            Vec3 p = point(vertex);
            return new Vec3(snap(p.dot(this.horizontal)), snap(p.dot(this.vertical)), snap(p.dot(this.depth)));
        }

        private static double snap(double coordinate) {
            return Math.rint(coordinate / EPSILON) * EPSILON + 0d;
        }

        private Vec3 world(Vec3 p) {
            return this.horizontal.scale(p.x).add(this.vertical.scale(p.y)).add(this.depth.scale(p.z));
        }

        private Optional<List<ChutePort>> measure(List<ElementGeometry> elements) {
            List<AABB> boxes = new ArrayList<>();
            for (var element : elements) {
                var corners = element.vertices().stream().map(this::local).toList();
                var box = bounds(corners);
                // 各段独立转向时没有统一的正交基，沿用制造网格的三维连通结果。
                for (var p : corners) {
                    if ((p.x != box.minX && p.x != box.maxX) || (p.y != box.minY && p.y != box.maxY)
                        || (p.z != box.minZ && p.z != box.maxZ)) {
                        return Optional.empty();
                    }
                }
                boxes.add(box);
            }
            var cuts = new Cuts(planes(boxes, Direction.Axis.X), planes(boxes, Direction.Axis.Y), planes(boxes, Direction.Axis.Z));
            if (!cuts.fits()) {
                return Optional.empty();
            }
            var openings = cuts.openings(elements, boxes);
            if (openings.isEmpty()) {
                return Optional.empty();
            }
            List<ChutePort> ports = new ArrayList<>();
            for (var port : openings.get()) {
                Direction face = Direction.getApproximateNearest(this.world(port.face().getUnitVec3()));
                var mapped = new ArrayList<ChutePort.Section>();
                for (var section : port.sections()) {
                    AABB box = section.bounds();
                    var area = new AABB(cuts.point(box.getMinPosition()), cuts.point(box.getMaxPosition()));
                    var flat = new ChutePort(port.face(), area);
                    mapped.add(flat.transform(face, this::world).sections().getFirst());
                }
                ports.add(new ChutePort(face, mapped));
            }
            return Optional.of(List.copyOf(ports));
        }
    }

    private static double[] planes(List<AABB> boxes, Direction.Axis axis) {
        return boxes.stream().flatMapToDouble(box -> DoubleStream.of(box.min(axis), box.max(axis))).distinct().sorted().toArray();
    }

    private record Cuts(double[] east, double[] up, double[] south) {
        private boolean fits() {
            int max = MoldingVolumeMask.MAX_SIZE + 1;
            return this.east.length <= max && this.up.length <= max && this.south.length <= max
                && (long) (this.east.length - 1) * (this.up.length - 1) * (this.south.length - 1) <= MoldingModelBaker.MAX_WORKSPACE_CELLS;
        }

        private Optional<List<ChutePort>> openings(List<ElementGeometry> elements, List<AABB> boxes) {
            if (this.east.length < 2 || this.up.length < 2 || this.south.length < 2) {
                return Optional.of(List.of());
            }
            // 只分配实际出现的平面之间的单元，避免为了精确管口再次烘焙整个模型。
            var walls = new MoldingVolumeMask(this.east.length - 1, this.up.length - 1, this.south.length - 1);
            var negative = new MoldingVolumeMask(walls.sizeX(), walls.sizeY(), walls.sizeZ());
            Set<MoldingBarrierFace> barriers = new HashSet<>();
            long visits = 0;
            for (int i = 0; i < boxes.size(); i++) {
                var box = boxes.get(i);
                int x = Arrays.binarySearch(this.east, box.minX);
                int y = Arrays.binarySearch(this.up, box.minY);
                int z = Arrays.binarySearch(this.south, box.minZ);
                int endX = Arrays.binarySearch(this.east, box.maxX);
                int endY = Arrays.binarySearch(this.up, box.maxY);
                int endZ = Arrays.binarySearch(this.south, box.maxZ);
                visits += (long) (endX - x + 1) * (endY - y + 1) * (endZ - z + 1);
                if (visits > MoldingModelBaker.MAX_CELL_VISITS) {
                    return Optional.empty();
                }
                if (x == endX || y == endY || z == endZ) {
                    if (x == endX) {
                        sheet(barriers, MoldingFaceDirection.Axis.X, x, y, endY, z, endZ);
                    } else if (y == endY) {
                        sheet(barriers, MoldingFaceDirection.Axis.Y, y, x, endX, z, endZ);
                    } else {
                        sheet(barriers, MoldingFaceDirection.Axis.Z, z, x, endX, y, endY);
                    }
                    if (barriers.size() > MoldingModelBaker.MAX_BARRIER_FACES) {
                        return Optional.empty();
                    }
                } else {
                    walls.fillBox(x, y, z, endX, endY, endZ);
                    if (MoldingModelBaker.hasNegativeOrientation(elements.get(i).vertices())) {
                        negative.fillBox(x, y, z, endX, endY, endZ);
                    }
                }
            }
            var result = MoldingChuteShapeAnalyzer.channel(walls, barriers);
            if (result.ports().isEmpty() && !negative.isEmpty()) {
                result = MoldingChuteShapeAnalyzer.channel(walls.without(negative), barriers);
            }
            return Optional.of(result.ports());
        }

        private static void sheet(
            Set<MoldingBarrierFace> barriers, MoldingFaceDirection.Axis axis, int plane, int u, int endU, int v, int endV
        ) {
            for (int i = u; i < endU; i++) {
                for (int j = v; j < endV; j++) {
                    barriers.add(new MoldingBarrierFace(axis, plane, i, j));
                }
            }
        }

        private Vec3 point(Vec3 grid) {
            return new Vec3(this.east[(int) Math.round(grid.x * 16)], this.up[(int) Math.round(grid.y * 16)],
                this.south[(int) Math.round(grid.z * 16)]).scale(1 / 16d);
        }
    }
}
