package dev.anvilcraft.plasticraft.client.renderer;

import dev.anvilcraft.plasticraft.molding.imprint.ImprintTile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableSet;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.function.Function;

/** 按原始棱线上的接触区间拼合外偏的图案表面；每个制品只绘制靠近自己的半个倒角。 */
final class ImprintCorners {
    // 以当前宿主为原点比较相交棱线，精度小于区块网格的浮点顶点间距。
    private static final long UNITS = 1L << 24;
    private final BlockPos origin;
    private final Map<Line, List<Span>> outlines = new HashMap<>();
    private final Map<GridLine, NavigableSet<Long>> splits = new HashMap<>();

    private ImprintCorners(BlockPos origin, List<ImprintTile> nearby, Function<ImprintTile, List<ImprintRim.Edge>> boundaries) {
        this.origin = origin;
        var firstAxis = nearby.getFirst().face().getAxis();
        if (nearby.stream().anyMatch(tile -> tile.face().getAxis() != firstAxis)) {
            for (ImprintTile tile : nearby) {
                index(tile, boundaries.apply(tile));
            }
            this.outlines.replaceAll((line, spans) -> merge(spans));
        }
        for (ImprintTile tile : nearby) {
            addSplits(tile);
        }
    }

    /** 区段网格编译期间共享裁片轮廓和同一宿主的接缝索引。编译结束后随本批数据释放。 */
    static final class Section {
        private final Map<BlockPos, List<ImprintTile>> tiles;
        private final Map<ImprintTile, List<ImprintRim.Edge>> rims = new IdentityHashMap<>();
        private final Map<BlockPos, ImprintCorners> corners = new HashMap<>();

        Section(Map<BlockPos, List<ImprintTile>> tiles) {
            this.tiles = tiles;
        }

        List<ImprintRim.Edge> rim(ImprintTile tile) {
            return this.rims.computeIfAbsent(tile, part -> {
                List<ImprintRim.Neighbor> neighbors = new ArrayList<>();
                for (var side : ImprintRim.Side.values()) {
                    var adjacent = part.pos().relative(side.direction(part.face()));
                    for (var other : this.tiles.getOrDefault(adjacent, List.of())) {
                        if (part.sheetId().equals(other.sheetId()) && part.face() == other.face() && part.depth() == other.depth()) {
                            neighbors.add(new ImprintRim.Neighbor(side, other.areas()));
                        }
                    }
                }
                return ImprintRim.boundaries(part.areas(), neighbors);
            });
        }

        ImprintCorners at(BlockPos center) {
            return this.corners.computeIfAbsent(center, pos -> {
                List<ImprintTile> nearby = new ArrayList<>();
                for (BlockPos p : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
                    nearby.addAll(this.tiles.getOrDefault(p, List.of()));
                }
                return new ImprintCorners(pos, nearby, this::rim);
            });
        }
    }

    private void index(ImprintTile tile, List<ImprintRim.Edge> edges) {
        Vec3 offset = Vec3.atLowerCornerOf(tile.pos().subtract(this.origin));
        for (var edge : edges) {
            Vec3 start = edge.point(tile, edge.start(), tile.depth()).add(offset);
            Vec3 end = edge.point(tile, edge.end(), tile.depth()).add(offset);
            var line = Line.at(tile.face(), edge.side().direction(tile.face()), start);
            var axis = line.axis();
            var interval = Span.between(start.get(axis), end.get(axis));
            this.outlines.computeIfAbsent(line, ignored -> new ArrayList<>()).add(interval);
        }
    }

    private void addSplits(ImprintTile tile) {
        Vec3 offset = Vec3.atLowerCornerOf(tile.pos().subtract(this.origin));
        for (var area : tile.areas()) {
            Vec3 a = tile.point(area.x(), area.y(), tile.depth()).add(offset);
            Vec3 b = tile.point(area.x(), area.endY(), tile.depth()).add(offset);
            Vec3 c = tile.point(area.endX(), area.endY(), tile.depth()).add(offset);
            Vec3 d = tile.point(area.endX(), area.y(), tile.depth()).add(offset);
            Direction.Axis u = ImprintTile.right(tile.face()).getAxis();
            Direction.Axis v = ImprintTile.down(tile.face()).getAxis();
            addSplit(v, a, b);
            addSplit(u, b, c);
            addSplit(v, c, d);
            addSplit(u, d, a);
        }
    }

    private void addSplit(Direction.Axis axis, Vec3 a, Vec3 b) {
        var nodes = this.splits.computeIfAbsent(GridLine.at(axis, a), ignored -> new TreeSet<>());
        nodes.add(fixed(a.get(axis)));
        nodes.add(fixed(b.get(axis)));
    }

    void front(ImprintTile tile, Vec3[] face, double bias, Consumer<Vec3[]> output) {
        if (this.splits.isEmpty()) {
            output.accept(face);
            return;
        }
        Vec3 shift = vector(tile.face()).scale(bias);
        List<Vec3> ring = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            Vec3 a = face[i];
            Vec3 b = face[(i + 1) % 4];
            Direction.Axis axis = (i % 2 == 0 ? ImprintTile.down(tile.face()) : ImprintTile.right(tile.face())).getAxis();
            var nodes = this.splits.get(GridLine.at(axis, a.subtract(shift)));
            ring.add(a);
            if (nodes != null) {
                long first = fixed(a.get(axis));
                long last = fixed(b.get(axis));
                var middle = nodes.subSet(Math.min(first, last), false, Math.max(first, last), false);
                for (long node : first < last ? middle : middle.descendingSet()) {
                    ring.add(a.with(axis, (double) node / UNITS));
                }
            }
        }
        if (ring.size() == 4) {
            output.accept(face);
        } else {
            // 倒角与正面必须在相同位置分段，长边对短边的 T 接点在光栅化后会露出宿主像素。
            Vec3 center = face[0].add(face[2]).scale(0.5);
            for (int i = 0; i < ring.size(); i++) {
                Vec3 next = ring.get((i + 1) % ring.size());
                output.accept(new Vec3[]{center, ring.get(i), next, next});
            }
        }
    }

    private static List<Span> merge(List<Span> spans) {
        spans.sort(Comparator.comparingLong(Span::low));
        List<Span> result = new ArrayList<>();
        Span last = spans.getFirst();
        for (int i = 1; i < spans.size(); i++) {
            Span next = spans.get(i);
            if (next.low <= last.high) {
                last = new Span(last.low, Math.max(last.high, next.high));
            } else {
                result.add(last);
                last = next;
            }
        }
        result.add(last);
        return result;
    }

    void emit(ImprintTile tile, ImprintRim.Edge edge, double bias, Consumer<Vec3[]> output) {
        Vec3 a = edge.point(tile, edge.start(), tile.depth());
        var line = Line.at(tile.face(), edge.side().direction(tile.face()), a);
        List<Span> opposing = this.outlines.get(line.opposite());
        if (opposing == null) {
            output.accept(edge.wall(tile, tile.depth() + bias, tile.depth()));
            return;
        }
        var axis = line.axis();
        var span = Span.between(a.get(axis), edge.point(tile, edge.end(), tile.depth()).get(axis));
        long cursor = span.low;
        Vec3 front = vector(line.face).scale(bias);
        Vec3 across = vector(line.out);
        Vec3 middle = front.add(across.scale(bias)).scale(0.5);
        for (Span neighbor : opposing) {
            long low = Math.max(cursor, neighbor.low);
            long high = Math.min(span.high, neighbor.high);
            if (low >= high) {
                continue;
            }
            if (cursor < low) {
                strip(line, cursor, low, front, Vec3.ZERO, across, output);
            }
            strip(line, low, high, front, middle, middle, output);
            cap(line, low, false, front, middle, bias, output);
            cap(line, high, true, front, middle, bias, output);
            cursor = high;
        }
        if (cursor < span.high) {
            strip(line, cursor, span.high, front, Vec3.ZERO, across, output);
        }
    }

    private void strip(Line line, long low, long high, Vec3 top, Vec3 bottom, Vec3 normal, Consumer<Vec3[]> output) {
        Vec3 start = line.point(low);
        var nodes = this.splits.get(GridLine.at(line.axis(), start));
        if (nodes != null) {
            for (long node : nodes.subSet(low, false, high, false)) {
                Vec3 next = line.point(node);
                quad(start.add(top), next.add(top), next.add(bottom), start.add(bottom), normal, output);
                start = next;
            }
        }
        Vec3 end = line.point(high);
        quad(start.add(top), end.add(top), end.add(bottom), start.add(bottom), normal, output);
    }

    private void cap(Line line, long end, boolean high, Vec3 front, Vec3 middle, double bias, Consumer<Vec3[]> output) {
        if (continues(line, end, high) && continues(line.opposite(), end, high)) {
            return;
        }
        Direction last = Direction.fromAxisAndDirection(line.axis(),
            high ? Direction.AxisDirection.POSITIVE : Direction.AxisDirection.NEGATIVE);
        Vec3 point = line.point(end);
        var third = vector(last);
        if (cornerPair(line.face, last, line.out, point) && cornerPair(line.out, last, line.face, point)) {
            // 本面的两条相交边只需生成一片，另外两面各自负责三角角帽的其余部分。
            if (line.out.getAxis().ordinal() < last.getAxis().ordinal()) {
                Vec3 lastOffset = third.scale(bias);
                Vec3 normal = vector(line.face).add(vector(line.out)).add(third);
                Vec3 centerOffset = new Vec3(normal.x * bias / 2, normal.y * bias / 4, normal.z * bias / 4);
                quad(point.add(front), point.add(middle), point.add(centerOffset),
                    point.add(front.add(lastOffset).scale(0.5)), normal, output);
            }
        } else {
            Vec3 top = point.add(front);
            quad(point, top, point.add(middle), point, third, output);
        }
    }

    private boolean cornerPair(Direction face, Direction out, Direction third, Vec3 p) {
        var line = Line.at(face, out, p);
        long location = fixed(p.get(third.getAxis()));
        boolean insidePositive = third.getAxisDirection() == Direction.AxisDirection.NEGATIVE;
        return continues(line, location, insidePositive) && continues(line.opposite(), location, insidePositive);
    }

    private boolean continues(Line line, long position, boolean positive) {
        for (Span span : this.outlines.getOrDefault(line, List.of())) {
            if (positive ? span.low <= position && position < span.high : span.low < position && position <= span.high) {
                return true;
            }
        }
        return false;
    }

    private static void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, Vec3 normal, Consumer<Vec3[]> output) {
        if (b.subtract(a).cross(c.subtract(a)).dot(normal) < 0) {
            output.accept(new Vec3[]{d, c, b, a});
        } else {
            output.accept(new Vec3[]{a, b, c, d});
        }
    }

    private static Vec3 vector(Direction direction) {
        return new Vec3(direction.getStepX(), direction.getStepY(), direction.getStepZ());
    }

    private static long fixed(double value) {
        return Math.round(value * UNITS);
    }

    private record Span(long low, long high) {
        static Span between(double a, double b) {
            return new Span(fixed(Math.min(a, b)), fixed(Math.max(a, b)));
        }
    }

    private record GridLine(Direction.Axis axis, long x, long y, long z) {
        static GridLine at(Direction.Axis axis, Vec3 p) {
            return new GridLine(axis, axis == Direction.Axis.X ? 0 : fixed(p.x),
                axis == Direction.Axis.Y ? 0 : fixed(p.y), axis == Direction.Axis.Z ? 0 : fixed(p.z));
        }
    }

    private record Line(Direction face, Direction out, long plane, long edge) {
        static Line at(Direction face, Direction out, Vec3 p) {
            return new Line(face, out, fixed(p.get(face.getAxis())), fixed(p.get(out.getAxis())));
        }

        Line opposite() {
            return new Line(this.out, this.face, this.edge, this.plane);
        }

        Direction.Axis axis() {
            if (this.face.getAxis() != Direction.Axis.X && this.out.getAxis() != Direction.Axis.X) {
                return Direction.Axis.X;
            }
            return this.face.getAxis() != Direction.Axis.Y && this.out.getAxis() != Direction.Axis.Y ? Direction.Axis.Y : Direction.Axis.Z;
        }

        Vec3 point(long position) {
            return Vec3.ZERO.with(this.face.getAxis(), (double) this.plane / UNITS)
                .with(this.out.getAxis(), (double) this.edge / UNITS).with(axis(), (double) position / UNITS);
        }
    }
}
