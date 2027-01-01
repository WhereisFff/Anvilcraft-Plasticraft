package dev.anvilcraft.plasticraft.client.renderer;

import dev.anvilcraft.plasticraft.molding.imprint.ImprintGrid;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintTile;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.ToIntFunction;

/** 按原始棱线上的接触区间拼合外偏的图案表面；每个制品只绘制靠近自己的半个倒角。 */
final class ImprintCorners {
    // 先量化格内坐标再加整数格偏移，使远离原点的区段也能共享同一条棱线。
    private static final long UNITS = 1L << 24;
    private final BlockPos origin;
    private final Map<Line, List<Span>> outlines;
    private final Map<GridLine, long[]> splits;
    private final Map<ImprintTile.Area, List<Vec3>> junctions;
    private final boolean pixelAligned;

    private ImprintCorners(BlockPos origin, Section section) {
        this.outlines = section.outlines;
        this.origin = origin;
        this.splits = section.splits;
        this.junctions = section.junctions;
        this.pixelAligned = section.pixelAligned;
    }

    /** 编译区段时共用轮廓与接点，以世界定点坐标匹配区段边界两侧的裁片。 */
    static final class Section {
        private final Map<BlockPos, List<ImprintTile>> tiles;
        private final Map<ImprintTile, List<ImprintRim.Edge>> rims = new IdentityHashMap<>();
        private final Map<ImprintTile, List<ImprintRim.Edge>> materialRims = new IdentityHashMap<>();
        private final Map<ImprintTile, WallpaperParts> wallpaper = new IdentityHashMap<>();
        private final Map<ImprintTile, List<ImprintTile.Area>> joined = new IdentityHashMap<>();
        private final Map<BlockPos, ImprintCorners> corners = new HashMap<>();
        private final Map<GridLine, long[]> splits = new HashMap<>();
        private final Map<Line, List<Span>> outlines = new HashMap<>();
        private final Map<ImprintTile.Area, List<Vec3>> junctions = new IdentityHashMap<>();
        private boolean pixelAligned = true;

        Section(Map<BlockPos, List<ImprintTile>> tiles) {
            this(tiles, List.of(), tile -> -1);
        }

        Section(Map<BlockPos, List<ImprintTile>> tiles, List<ImprintTile> local, ToIntFunction<ImprintTile> light) {
            this.tiles = tiles;
            this.joinGrids(local, light);
            Map<GridLine, LongArrayList> nodes = new HashMap<>();
            int axes = 0;
            for (var parts : tiles.values()) {
                for (var tile : parts) {
                    if (this.joined.containsKey(tile)) {
                        continue;
                    }
                    axes |= 1 << tile.face().getAxis().ordinal();
                    ImprintRim.NodeConsumer collect = (side, line, coordinate) -> {
                        if (coordinate != (int) coordinate) {
                            this.pixelAligned = false;
                        }
                        boolean vertical = side == ImprintRim.Side.LEFT;
                        Direction.Axis axis = (vertical ? ImprintTile.down(tile.face()) : ImprintTile.right(tile.face())).getAxis();
                        Vec3 point = vertical ? tile.point(line, coordinate, tile.depth()) : tile.point(coordinate, line, tile.depth());
                        var edgeAxis = (vertical ? ImprintTile.right(tile.face()) : ImprintTile.down(tile.face())).getAxis();
                        var key = GridLine.at(tile.face(), axis, edgeAxis, point, tile.pos(), 0);
                        nodes.computeIfAbsent(key, ignored -> new LongArrayList()).add(fixed(point.get(axis)) + offset(tile.pos(), axis));
                    };
                    this.rims.put(tile, ImprintRim.boundaries(tile.areas(), neighbors(tile, false), collect, this.junctions));
                    if (tile.wallpaper()) {
                        indexWallpaper(tile, collect);
                    }
                }
            }
            nodes.forEach((line, values) -> this.splits.put(line, sortedNodes(values)));
            if (Integer.bitCount(axes) > 1) {
                this.rims.forEach((tile, edges) -> index(this.outlines, tile, edges));
                this.outlines.replaceAll((line, spans) -> merge(spans));
                shareBevelNodes();
            }
        }

        // 只合并同一区段内、背面被遮住且亮度一致的整张贴纸。缺格、裁切或叠贴后继续逐格绘制。
        private void joinGrids(List<ImprintTile> local, ToIntFunction<ImprintTile> light) {
            Map<UUID, List<ImprintTile>> groups = new HashMap<>();
            for (var tile : local) {
                if (!tile.wallpaper() && tile.areas() instanceof ImprintGrid grid && grid.cells() > 1) {
                    groups.computeIfAbsent(tile.sheetId(), ignored -> new ArrayList<>()).add(tile);
                }
            }
            for (var pieces : groups.values()) {
                var first = pieces.getFirst();
                var grid = (ImprintGrid) first.areas();
                int value = light.applyAsInt(first);
                if (pieces.size() != grid.cells() || value == -1 || pieces.stream().anyMatch(tile -> light.applyAsInt(tile) != value)) {
                    continue;
                }
                for (var tile : pieces) {
                    this.joined.put(tile, List.of());
                    this.rims.put(tile, List.of());
                }
                var image = grid.joined(pieces);
                boolean pixels = pieces.stream().allMatch(tile -> ((ImprintGrid) tile.areas()).unitPixels());
                this.joined.put(first, image);
                this.rims.put(first, ImprintRim.whole(image, pixels, this.junctions));
            }
        }

        private static long[] sortedNodes(LongArrayList values) {
            long[] sorted = values.toLongArray();
            Arrays.sort(sorted);
            int count = 1;
            for (int i = 1; i < sorted.length; i++) {
                if (sorted[i] != sorted[count - 1]) {
                    sorted[count++] = sorted[i];
                }
            }
            return count == sorted.length ? sorted : Arrays.copyOf(sorted, count);
        }

        private void shareBevelNodes() {
            Map<GridLine, LongArrayList> shared = new HashMap<>();
            this.outlines.forEach((line, own) -> {
                var opposite = line.opposite();
                var across = this.outlines.get(opposite);
                if (across == null) {
                    return;
                }
                long[] source = this.splits.get(line.grid());
                if (source == null) {
                    return;
                }
                var target = opposite.grid();
                long[] existing = this.splits.get(target);
                if (Arrays.equals(source, existing)) {
                    return;
                }
                int i = 0;
                int j = 0;
                while (i < own.size() && j < across.size()) {
                    Span a = own.get(i);
                    Span b = across.get(j);
                    long low = Math.max(a.low, b.low);
                    long high = Math.min(a.high, b.high);
                    if (low < high) {
                        for (int n = after(source, low - 1); n < source.length && source[n] <= high; n++) {
                            long node = source[n];
                            if (existing == null || Arrays.binarySearch(existing, node) < 0) {
                                shared.computeIfAbsent(target, ignored -> new LongArrayList()).add(node);
                            }
                        }
                    }
                    if (a.high <= b.high) {
                        i++;
                    }
                    if (b.high <= a.high) {
                        j++;
                    }
                }
            });
            shared.forEach((line, values) -> {
                long[] existing = this.splits.get(line);
                if (existing != null) {
                    values.addElements(values.size(), existing);
                }
                this.splits.put(line, sortedNodes(values));
            });
        }

        private void indexWallpaper(ImprintTile tile, ImprintRim.NodeConsumer nodes) {
            var cover = this.tiles.get(tile.pos()).stream()
                .filter(other -> !other.wallpaper() && other.matchesPlane(tile.face(), tile.depth()))
                .flatMap(other -> other.coverageAreas().stream()).toList();
            if (cover.isEmpty()) {
                return;
            }
            var covered = ImprintTile.Area.intersect(tile.areas(), cover);
            if (covered.isEmpty()) {
                return;
            }
            var visible = ImprintTile.Area.subtract(tile.areas(), cover);
            this.wallpaper.put(tile, new WallpaperParts(visible, covered));
            if (!covered.equals(tile.areas())) {
                var pieces = new ArrayList<>(visible);
                pieces.addAll(covered);
                ImprintRim.boundaries(pieces, List.of(), nodes, this.junctions);
            }
        }

        List<ImprintTile.Area> visibleWallpaper(ImprintTile tile) {
            var parts = this.wallpaper.get(tile);
            return parts == null ? this.joined.getOrDefault(tile, tile.areas()) : parts.visible;
        }

        List<ImprintTile.Area> coveredWallpaper(ImprintTile tile) {
            var parts = this.wallpaper.get(tile);
            return parts == null ? List.of() : parts.covered;
        }

        private record WallpaperParts(List<ImprintTile.Area> visible, List<ImprintTile.Area> covered) {
        }

        private List<ImprintRim.Neighbor> neighbors(ImprintTile part, boolean coverage) {
            List<ImprintRim.Neighbor> neighbors = new ArrayList<>();
            for (var side : ImprintRim.Side.values()) {
                var adjacent = part.pos().relative(side.direction(part.face()));
                for (var other : this.tiles.getOrDefault(adjacent, List.of())) {
                    if (part.sheetId().equals(other.sheetId()) && part.face() == other.face() && part.depth() == other.depth()) {
                        neighbors.add(new ImprintRim.Neighbor(side, coverage ? other.coverageAreas() : other.areas()));
                    }
                }
            }
            return neighbors;
        }

        List<ImprintRim.Edge> rim(ImprintTile tile) {
            return this.rims.get(tile);
        }

        List<ImprintRim.Edge> materialRim(ImprintTile tile) {
            return this.materialRims.computeIfAbsent(tile,
                part -> ImprintRim.boundaries(part.coverageAreas(), neighbors(part, true), null));
        }

        ImprintCorners at(BlockPos center) {
            return this.corners.computeIfAbsent(center, pos -> new ImprintCorners(pos, this));
        }
    }

    boolean isUnsplitPixel(ImprintTile.Area area) {
        // 区段内所有接点都在像素边界时，单个整像素的边上没有可插入的接点。
        return this.pixelAligned && area.polygon().isEmpty() && !this.junctions.containsKey(area)
            && area.x() == (int) area.x() && area.y() == (int) area.y()
            && area.endX() == area.x() + 1 && area.endY() == area.y() + 1;
    }

    void front(ImprintTile tile, ImprintTile.Area area, double bias, Consumer<Vec3[]> output) {
        double depth = tile.depth() + bias;
        var ring = this.junctions.get(area);
        if (ring == null) {
            faces(tile, area, depth, area.polygon().isEmpty() && !this.isUnsplitPixel(area)
                ? face -> this.front(tile, face, bias, output) : output);
            return;
        }
        // 斜边量化后不再严格共线，长边和短边必须使用同一组接点。
        Vec3 center = ring.stream().reduce(Vec3.ZERO, Vec3::add).scale(1d / ring.size());
        Vec3 pivot = tile.point(center.x, center.y, depth);
        Vec3 previous = tile.point(ring.getLast().x, ring.getLast().y, depth);
        for (var point : ring) {
            Vec3 current = tile.point(point.x, point.y, depth);
            output.accept(new Vec3[]{pivot, current, previous, previous});
            previous = current;
        }
    }

    static void faces(ImprintTile tile, ImprintTile.Area area, double depth, Consumer<Vec3[]> output) {
        if (area.polygon().isEmpty()) {
            output.accept(new Vec3[]{tile.point(area.x(), area.y(), depth), tile.point(area.x(), area.endY(), depth),
                tile.point(area.endX(), area.endY(), depth), tile.point(area.endX(), area.y(), depth)});
            return;
        }
        area.forEachQuad((a, b, c, d) -> output.accept(new Vec3[]{
            tile.point(a.u(), a.v(), depth), tile.point(b.u(), b.v(), depth),
            tile.point(c.u(), c.v(), depth), tile.point(d.u(), d.v(), depth)}));
    }

    private static void index(Map<Line, List<Span>> outlines, ImprintTile tile, List<ImprintRim.Edge> edges) {
        for (var edge : edges) {
            if (edge.slanted()) {
                continue;
            }
            Vec3 start = edge.point(tile, edge.start(), tile.depth());
            Vec3 end = edge.point(tile, edge.end(), tile.depth());
            var line = Line.at(tile.face(), edge.side().direction(tile.face()), start).translate(tile.pos());
            var axis = line.axis();
            long base = offset(tile.pos(), axis);
            var interval = Span.between(start.get(axis), end.get(axis));
            outlines.computeIfAbsent(line, ignored -> new ArrayList<>()).add(new Span(interval.low + base, interval.high + base));
        }
    }

    private static long offset(BlockPos pos, Direction.Axis axis) {
        return (long) axis.choose(pos.getX(), pos.getY(), pos.getZ()) * UNITS;
    }

    private static int after(long[] nodes, long coordinate) {
        int found = Arrays.binarySearch(nodes, coordinate);
        return found < 0 ? -found - 1 : found + 1;
    }

    private void front(ImprintTile tile, Vec3[] face, double bias, Consumer<Vec3[]> output) {
        Direction.Axis right = ImprintTile.right(tile.face()).getAxis();
        Direction.Axis down = ImprintTile.down(tile.face()).getAxis();
        List<Vec3> ring = null;
        int[] corners = null;
        int splitSides = 0;
        int splitSide = 0;
        for (int i = 0; i < 4; i++) {
            Vec3 a = face[i];
            Vec3 b = face[(i + 1) % 4];
            Direction.Axis axis = i % 2 == 0 ? down : right;
            Direction.Axis edgeAxis = i % 2 == 0 ? right : down;
            long[] nodes = this.splits.get(GridLine.at(tile.face(), axis, edgeAxis, a, this.origin, bias));
            if (ring != null) {
                corners[i] = ring.size();
                ring.add(a);
            }
            if (nodes == null) {
                continue;
            }
            long base = offset(this.origin, axis);
            long first = fixed(a.get(axis)) + base;
            long last = fixed(b.get(axis)) + base;
            int low = after(nodes, Math.min(first, last));
            int high = after(nodes, Math.max(first, last) - 1);
            if (low >= high) {
                continue;
            }
            splitSides++;
            splitSide = i;
            if (ring == null) {
                ring = new ArrayList<>();
                corners = new int[4];
                for (int previous = 0; previous <= i; previous++) {
                    corners[previous] = previous;
                    ring.add(face[previous]);
                }
            }
            for (int j = low; j < high; j++) {
                long node = nodes[first < last ? j : high - 1 - (j - low)];
                ring.add(a.with(axis, (double) (node - base) / UNITS));
            }
        }
        if (ring == null) {
            output.accept(face);
            return;
        }
        if (splitSides == 1) {
            int start = corners[splitSide];
            int end = splitSide == 3 ? ring.size() : corners[splitSide + 1];
            Vec3 across = face[(splitSide + 2) % 4];
            output.accept(new Vec3[]{face[splitSide], ring.get(start + 1), across, face[(splitSide + 3) % 4]});
            for (int i = start + 1; i < end; i++) {
                output.accept(new Vec3[]{ring.get(i), ring.get((i + 1) % ring.size()), across, across});
            }
            return;
        }
        // 以矩形对角线分开两半，从直角向对角线逐层拼接，两侧接点可合用一个四边形。
        wedge(ring, corners[0], corners[1], corners[2], output);
        wedge(ring, corners[2], corners[3], ring.size(), output);
    }

    private static void wedge(List<Vec3> ring, int begin, int corner, int end, Consumer<Vec3[]> output) {
        int left = corner - 1;
        int right = corner + 1;
        Vec3 a = ring.get(left);
        Vec3 b = ring.get(right % ring.size());
        output.accept(new Vec3[]{a, ring.get(corner), b, b});
        while (left > begin || right < end) {
            int nextLeft = Math.max(begin, left - 1);
            int nextRight = Math.min(end, right + 1);
            Vec3 c = ring.get(nextLeft);
            Vec3 d = ring.get(nextRight % ring.size());
            if (left == nextLeft) {
                output.accept(new Vec3[]{a, b, d, d});
            } else {
                output.accept(new Vec3[]{c, a, b, d});
            }
            left = nextLeft;
            right = nextRight;
            a = c;
            b = d;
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
        if (edge.slanted()) {
            output.accept(edge.wall(tile, tile.depth() + bias, tile.depth()));
            return;
        }
        Vec3 a = edge.point(tile, edge.start(), tile.depth());
        var line = Line.at(tile.face(), edge.side().direction(tile.face()), a);
        List<Span> opposing = this.outlines.get(line.opposite().translate(this.origin));
        if (opposing == null) {
            var span = Span.between(a.get(line.axis()), edge.point(tile, edge.end(), tile.depth()).get(line.axis()));
            strip(line, span.low, span.high, vector(line.face).scale(bias), Vec3.ZERO, vector(line.out), output);
            return;
        }
        var axis = line.axis();
        var span = Span.between(a.get(axis), edge.point(tile, edge.end(), tile.depth()).get(axis));
        long cursor = span.low;
        long base = offset(this.origin, axis);
        Vec3 front = vector(line.face).scale(bias);
        Vec3 across = vector(line.out);
        Vec3 middle = front.add(across.scale(bias)).scale(0.5);
        for (int i = firstEndingAfter(opposing, base + cursor); i < opposing.size(); i++) {
            Span neighbor = opposing.get(i);
            if (neighbor.low >= span.high + base) {
                break;
            }
            long low = Math.max(cursor, neighbor.low - base);
            long high = Math.min(span.high, neighbor.high - base);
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
        var nodes = this.splits.get(line.translate(this.origin).grid());
        if (nodes != null) {
            long base = offset(this.origin, line.axis());
            for (int i = after(nodes, low + base); i < nodes.length && nodes[i] < high + base; i++) {
                Vec3 next = line.point(nodes[i] - base);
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
        position += offset(this.origin, line.axis());
        List<Span> spans = this.outlines.get(line.translate(this.origin));
        if (spans == null) {
            return false;
        }
        int i = firstEndingAfter(spans, positive ? position : position - 1);
        return i < spans.size() && (positive ? spans.get(i).low <= position : spans.get(i).low < position);
    }

    private static int firstEndingAfter(List<Span> spans, long coordinate) {
        int start = 0;
        int end = spans.size();
        while (start < end) {
            int mid = (start + end) >>> 1;
            if (spans.get(mid).high <= coordinate) {
                start = mid + 1;
            } else {
                end = mid;
            }
        }
        return start;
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

    static float coordinate(double local, double offset) {
        // 原矩形与倒角插点在相同网格上取整，避免同一接点被写成两个相邻的 float。
        return (float) ((double) fixed(local) / UNITS + offset);
    }

    private record Span(long low, long high) {
        static Span between(double a, double b) {
            return new Span(fixed(Math.min(a, b)), fixed(Math.max(a, b)));
        }
    }

    private record GridLine(Direction face, Direction.Axis axis, long plane, long edge) {
        static GridLine at(Direction face, Direction.Axis axis, Direction.Axis edgeAxis, Vec3 point, BlockPos pos, double bias) {
            Direction.Axis normal = face.getAxis();
            long plane = fixed(point.get(normal) - face.getAxisDirection().getStep() * bias) + offset(pos, normal);
            return new GridLine(face, axis, plane, fixed(point.get(edgeAxis)) + offset(pos, edgeAxis));
        }
    }

    private record Line(Direction face, Direction out, long plane, long edge) {
        static Line at(Direction face, Direction out, Vec3 p) {
            return new Line(face, out, fixed(p.get(face.getAxis())), fixed(p.get(out.getAxis())));
        }

        GridLine grid() {
            return new GridLine(this.face, axis(), this.plane, this.edge);
        }

        Line translate(BlockPos pos) {
            return new Line(this.face, this.out, this.plane + offset(pos, this.face.getAxis()),
                this.edge + offset(pos, this.out.getAxis()));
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
