package dev.anvilcraft.plasticraft.molding.imprint;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker.Point;
import it.unimi.dsi.fastutil.doubles.DoubleList;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntComparator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BitSetDiscreteVoxelShape;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableSet;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.IntStream;

/** 每个宿主格只保存裁到格内的墨迹，跨格像素在两侧保留原图连续坐标。 */
public final class ImprintTile {
    public static final int SIZE = 16;
    private static final int SUBPIXELS = 8;
    private static final int STEPS = SIZE * SUBPIXELS;
    private static final DoubleList GRID = DoubleList.of(IntStream.rangeClosed(0, STEPS).mapToDouble(i -> (double) i / STEPS).toArray());
    public static final double THICKNESS = 1d / 64;
    static final double EPSILON = 1.0E-6;
    static final Codec<PlasticMaterial> MATERIAL = Codec.STRING.comapFlatMap(key -> PlasticMaterial.fromKey(key)
        .map(DataResult::success).orElseGet(() -> DataResult.error(() -> "Unknown plastic material " + key)), PlasticMaterial::key);
    static final Codec<ImprintTile> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        BlockPos.CODEC.fieldOf("pos").forGetter(tile -> tile.pos),
        BlockPos.CODEC.fieldOf("anchor").forGetter(tile -> tile.anchor),
        UUIDUtil.CODEC.fieldOf("sheet").forGetter(tile -> tile.sheetId),
        Direction.CODEC.fieldOf("face").forGetter(tile -> tile.face),
        Codec.doubleRange(Math.nextUp(0d), 1 + THICKNESS).fieldOf("depth").forGetter(tile -> tile.depth),
        Codec.BOOL.fieldOf("wallpaper").forGetter(tile -> tile.wallpaper),
        MATERIAL.fieldOf("material").forGetter(tile -> tile.material),
        DyeColor.CODEC.fieldOf("color").forGetter(tile -> tile.color),
        ImprintAreaCodec.CODEC.fieldOf("areas").forGetter(tile -> tile.areas)
    ).apply(instance, ImprintTile::new));

    private static final Cache<ImprintPattern, List<Area>> INK = CacheBuilder.newBuilder().weakKeys().build();
    private static final Cache<ImprintPattern, List<Area>> MASKS = CacheBuilder.newBuilder().weakKeys().build();

    final BlockPos pos;
    final BlockPos anchor;
    final UUID sheetId;
    final Direction face;
    final double depth;
    final boolean wallpaper;
    private final PlasticMaterial material;
    private final DyeColor color;
    private final List<Area> areas;
    final boolean angled;
    private volatile @Nullable VoxelShape selection;
    private volatile @Nullable List<AABB> selectionBoxes;
    private volatile @Nullable List<Area> coverage;

    ImprintTile(BlockPos pos, BlockPos anchor, UUID sheetId, Direction face, double depth, boolean wallpaper,
                PlasticMaterial material, DyeColor color, List<Area> areas) {
        this.pos = pos.immutable();
        this.anchor = anchor.immutable();
        this.sheetId = sheetId;
        this.face = face;
        this.depth = depth;
        this.wallpaper = wallpaper;
        this.material = material;
        this.color = color;
        this.areas = areas instanceof ImprintGrid ? areas : List.copyOf(areas);
        this.angled = areas instanceof ImprintGrid || this.areas.stream().anyMatch(area -> !area.polygon.isEmpty());
    }

    private VoxelShape buildSelection() {
        if (this.angled) {
            return this.areas instanceof ImprintGrid grid ? grid.selection(this) : this.voxelMask();
        }
        List<Area> mask = coverageAreas();
        if (mask.isEmpty()) {
            return Shapes.empty();
        }
        if (mask.size() == 1) {
            return selectionBox(mask.getFirst());
        }
        VoxelShape[] boxes = new VoxelShape[mask.size()];
        int count = 0;
        for (Area area : mask) {
            boxes[count++] = selectionBox(area);
        }
        // 成对合并可避免每加入一个孔边都复制整片的体素网格。
        while (count > 1) {
            int merged = 0;
            for (int index = 0; index < count; index += 2) {
                boxes[merged++] = index + 1 < count ? Shapes.joinUnoptimized(boxes[index], boxes[index + 1], BooleanOp.OR) : boxes[index];
            }
            count = merged;
        }
        return boxes[0].optimize();
    }

    // 原版碰撞箱只支持轴对齐的面。仅在生成碰撞形状时按每像素八行取样，墨迹和裁切仍使用原始顶点。
    VoxelShape voxelMask() {
        int scale = SUBPIXELS;
        int stride = STEPS;
        var axis = this.face.getAxis();
        var pixels = new BitSetDiscreteVoxelShape(axis == Direction.Axis.X ? 1 : stride,
            axis == Direction.Axis.Y ? 1 : stride, axis == Direction.Axis.Z ? 1 : stride);
        for (var area : this.coverageAreas()) {
            var ring = area.vertices();
            for (int row = (int) (area.y * scale); row < Math.ceil(area.endY * scale); row++) {
                double y = (Math.max(area.y, (double) row / scale) + Math.min(area.endY, (row + 1d) / scale)) / 2;
                double left = SIZE;
                double right = 0;
                Point a = ring.getLast();
                for (Point b : ring) {
                    if ((a.v() > y) != (b.v() > y)) {
                        double x = a.u() + (b.u() - a.u()) * ((y - a.v()) / (b.v() - a.v()));
                        left = Math.min(left, x);
                        right = Math.max(right, x);
                    }
                    a = b;
                }
                int end = (int) Math.ceil(right * scale);
                for (int u = (int) (left * scale); u < end; u++) {
                    switch (this.face) {
                        case SOUTH -> pixels.fill(u, stride - 1 - row, 0);
                        case NORTH -> pixels.fill(stride - 1 - u, stride - 1 - row, 0);
                        case EAST -> pixels.fill(0, stride - 1 - row, stride - 1 - u);
                        case WEST -> pixels.fill(0, stride - 1 - row, u);
                        case UP -> pixels.fill(u, 0, row);
                        case DOWN -> pixels.fill(u, 0, stride - 1 - row);
                    }
                }
            }
        }
        double low = Math.max(0, this.backDepth());
        double high = Math.min(1, this.depth);
        var thickness = this.face.getAxisDirection() == Direction.AxisDirection.POSITIVE
            ? DoubleList.of(low, high) : DoubleList.of(1 - high, 1 - low);
        return new VoxelShape(pixels) {
            @Override
            public DoubleList getCoords(Direction.Axis direction) {
                return direction == axis ? thickness : GRID;
            }
        };
    }

    private VoxelShape selectionBox(Area area) {
        Vec3 a = point(area.x, area.y, Math.max(0, backDepth()));
        Vec3 b = point(area.endX, area.endY, Math.min(1, depth));
        return Shapes.box(
            Math.min(a.x, b.x), Math.min(a.y, b.y), Math.min(a.z, b.z),
            Math.max(a.x, b.x), Math.max(a.y, b.y), Math.max(a.z, b.z)
        );
    }

    public BlockPos pos() {
        return this.pos;
    }

    public UUID sheetId() {
        return this.sheetId;
    }

    public Direction face() {
        return this.face;
    }

    public double depth() {
        return this.depth;
    }

    public boolean matchesPlane(Direction direction, double planeDepth) {
        return this.face == direction && Math.abs(this.depth - planeDepth) <= EPSILON;
    }

    public double backDepth() {
        return depth - (wallpaper ? THICKNESS : 1d / 1024);
    }

    public boolean wallpaper() {
        return this.wallpaper;
    }

    public PlasticMaterial material() {
        return this.material;
    }

    public DyeColor color() {
        return this.color;
    }

    public List<Area> areas() {
        return this.areas;
    }

    /** 同一高度带内合并连续墨迹，保留分数像素边界与透明孔。 */
    public List<Area> coverageAreas() {
        List<Area> value = coverage;
        if (value == null) {
            value = this.areas instanceof ImprintGrid grid ? grid.mask() : coverageOf(this.areas);
            coverage = value;
        }
        return value;
    }

    static List<Area> coverageOf(List<Area> areas) {
        if (areas.isEmpty()) {
            return List.of();
        }
        if (areas.stream().anyMatch(area -> !area.polygon.isEmpty())) {
            return areas.stream().map(area -> new Area(area.x, area.y, area.endX, area.endY, -1, area.polygon)).toList();
        }
        if (areas.size() == 1) {
            Area area = areas.getFirst();
            return List.of(new Area(area.x, area.y, area.endX, area.endY, -1));
        }
        int[] rows = new int[SIZE];
        for (Area area : areas) {
            int x = (int) area.x;
            int y = (int) area.y;
            int endX = (int) area.endX;
            int endY = (int) area.endY;
            if (area.x != x || area.y != y || area.endX != endX || area.endY != endY
                || x < 0 || y < 0 || endX > SIZE || endY > SIZE) {
                return sweep(areas, null);
            }
            int run = (1 << endX) - (1 << x);
            for (int row = y; row < endY; row++) {
                rows[row] |= run;
            }
        }
        List<Area> result = new ArrayList<>();
        for (int y = 0; y < SIZE; y++) {
            while (rows[y] != 0) {
                int x = Integer.numberOfTrailingZeros(rows[y]);
                int endX = x + Integer.numberOfTrailingZeros(~(rows[y] >>> x));
                int run = (1 << endX) - (1 << x);
                int endY = y;
                while (endY < SIZE && (rows[endY] & run) == run) {
                    rows[endY++] &= ~run;
                }
                result.add(new Area(x, y, endX, endY, -1));
            }
        }
        return List.copyOf(result);
    }

    private static List<Area> sweep(List<Area> rectangles, @Nullable Area paint) {
        if (paint != null && (!paint.polygon.isEmpty() || rectangles.stream().anyMatch(area -> !area.polygon.isEmpty()))) {
            return Area.subtractAll(List.of(paint), rectangles);
        }
        var edges = new TreeMap<Double, List<Edge>>();
        if (paint != null) {
            addEdges(edges, paint, 1);
        }
        for (Area area : rectangles) {
            if (paint == null) {
                addEdges(edges, area, 1);
            } else {
                Area cut = paint.clip(area);
                if (cut != null) {
                    addEdges(edges, cut, -1);
                }
            }
        }
        if (paint != null) {
            // 顺序裁剪会舍弃小于容差的残边；临界坐标沿用同一套裁剪规则。
            var xs = new TreeSet<Double>();
            for (var row : edges.values()) {
                for (var edge : row) {
                    xs.add(edge.x);
                    xs.add(edge.endX);
                }
            }
            if (hasNarrowGap(edges.navigableKeySet()) || hasNarrowGap(xs)) {
                return Area.subtractAll(List.of(paint), rectangles);
            }
        }
        int color = paint == null ? -1 : paint.color;
        var counts = new TreeMap<Double, Integer>();
        List<Area> result = new ArrayList<>();
        Map<Span, Integer> previous = Map.of();
        for (var row : edges.entrySet()) {
            double y = row.getKey();
            Double endY = edges.higherKey(y);
            if (endY == null) {
                break;
            }
            for (Edge edge : row.getValue()) {
                updateEdge(counts, edge.x, edge.delta);
                updateEdge(counts, edge.endX, -edge.delta);
            }
            Map<Span, Integer> current = new HashMap<>();
            int depth = 0;
            double x = 0;
            for (var edge : counts.entrySet()) {
                int before = depth;
                depth += edge.getValue();
                if (before <= 0 && depth > 0) {
                    x = edge.getKey();
                } else if (before > 0 && depth <= 0) {
                    Span span = new Span(x, edge.getKey());
                    Integer index = previous.get(span);
                    if (index == null) {
                        current.put(span, result.size());
                        result.add(new Area(x, y, span.endX, endY, color));
                    } else {
                        Area upper = result.get(index);
                        result.set(index, new Area(x, upper.y, span.endX, endY, color));
                        current.put(span, index);
                    }
                }
            }
            previous = current;
        }
        return List.copyOf(result);
    }

    private static boolean hasNarrowGap(NavigableSet<Double> coordinates) {
        double previous = Double.NEGATIVE_INFINITY;
        for (double value : coordinates) {
            if (value - previous <= EPSILON) {
                return true;
            }
            previous = value;
        }
        return false;
    }

    private static void addEdges(Map<Double, List<Edge>> edges, Area area, int delta) {
        edges.computeIfAbsent(area.y, key -> new ArrayList<>()).add(new Edge(area.x, area.endX, delta));
        edges.computeIfAbsent(area.endY, key -> new ArrayList<>()).add(new Edge(area.x, area.endX, -delta));
    }

    private static void updateEdge(Map<Double, Integer> counts, double x, int delta) {
        if (counts.merge(x, delta, Integer::sum) == 0) {
            counts.remove(x);
        }
    }

    private record Edge(double x, double endX, int delta) {
    }

    private record Span(double x, double endX) {
    }

    boolean sameContents(ImprintTile other) {
        return pos.equals(other.pos) && anchor.equals(other.anchor) && sheetId.equals(other.sheetId)
            && face == other.face && depth == other.depth && wallpaper == other.wallpaper
            && material == other.material && color == other.color && areas.equals(other.areas);
    }

    ImprintTile withAreas(List<Area> remaining) {
        return new ImprintTile(this.pos, this.anchor, this.sheetId, this.face, this.depth, this.wallpaper,
            this.material, this.color, compactInk(remaining));
    }

    private static List<Area> compactInk(List<Area> areas) {
        if (areas.size() < 2 || areas.stream().anyMatch(area -> !area.polygon.isEmpty())) {
            return areas;
        }
        var counts = new Int2IntOpenHashMap();
        for (Area area : areas) {
            counts.addTo(area.color, 1);
        }
        if (counts.size() == areas.size()) {
            return areas;
        }
        var groups = new Int2ObjectOpenHashMap<List<Area>>();
        for (Area area : areas) {
            if (counts.get(area.color) > 1) {
                groups.computeIfAbsent(area.color, key -> new ArrayList<>(counts.get(key))).add(area);
            }
        }
        var entries = groups.int2ObjectEntrySet().iterator();
        while (entries.hasNext()) {
            var entry = entries.next();
            var group = entry.getValue();
            var merged = coverageOf(group);
            if (merged.size() >= group.size()) {
                entries.remove();
                continue;
            }
            group.clear();
            for (Area part : merged) {
                group.add(new Area(part.x, part.y, part.endX, part.endY, entry.getIntKey()));
            }
        }
        if (groups.isEmpty()) {
            return areas;
        }
        List<Area> result = new ArrayList<>(areas.size());
        for (Area area : areas) {
            var group = groups.get(area.color);
            if (group == null) {
                result.add(area);
            } else if (!group.isEmpty()) {
                result.addAll(group);
                group.clear();
            }
        }
        return result;
    }

    @Nullable BlockHitResult clipSelection(Vec3 from, Vec3 end) {
        if (areas.isEmpty()) {
            return null;
        }
        var axis = face.getAxis();
        double origin = pos.get(axis);
        double start = from.get(axis) - origin;
        double finish = end.get(axis) - origin;
        if (face.getAxisDirection() == Direction.AxisDirection.NEGATIVE) {
            start = 1 - start;
            finish = 1 - finish;
        }
        double low = Math.max(0, backDepth()) - EPSILON;
        double high = Math.min(1, depth) + EPSILON;
        if (Math.max(start, finish) < low || Math.min(start, finish) > high) {
            return null;
        }
        if (this.angled && (start > high || start < low)) {
            double plane = start > high ? Math.min(1, this.depth) : Math.max(0, this.backDepth());
            double t = (plane - start) / (finish - start);
            if (t >= 0 && t <= 1) {
                Vec3 point = from.lerp(end, t);
                if (this.containsFacePoint(point.subtract(Vec3.atLowerCornerOf(this.pos)))) {
                    return new BlockHitResult(point, start > high ? this.face : this.face.getOpposite(), this.pos, false);
                }
                return null;
            }
        }
        // VoxelShape.clip 将起点沿射线前移千分之一以判断 inside。远处射线的探测点仍在薄层外时，可直接复用同一组盒。
        double probe = start + (finish - start) * 0.001;
        if ((start < low - 1 && probe < low) || (start > high + 1 && probe > high)) {
            var boxes = this.selectionBoxes;
            if (boxes == null) {
                boxes = selectionShape().toAabbs();
                this.selectionBoxes = boxes;
            }
            return AABB.clip(boxes, from, end, pos);
        }
        return selectionShape().clip(from, end, pos);
    }

    public VoxelShape selectionShape() {
        VoxelShape value = selection;
        if (value == null) {
            value = buildSelection();
            selection = value;
        }
        return value;
    }

    boolean containsFacePoint(Vec3 point) {
        return this.contains(ImprintPlacement.along(right(this.face), point) * SIZE,
            ImprintPlacement.along(down(this.face), point) * SIZE);
    }

    public boolean contains(double u, double v) {
        return coverageAreas().stream().anyMatch(area -> u >= area.x - EPSILON && u <= area.endX + EPSILON
            && v >= area.y - EPSILON && v <= area.endY + EPSILON
            && (area.polygon.isEmpty() || StickerSurface.contains(area.polygon, new Point(u, v))));
    }

    public Vec3 point(double u, double v, double normal) {
        return point(this.face, u, v, normal);
    }

    public static Vec3 point(Direction face, double u, double v, double normal) {
        double x = u / SIZE;
        double y = v / SIZE;
        return switch (face) {
            case SOUTH -> new Vec3(x, 1 - y, normal);
            case NORTH -> new Vec3(1 - x, 1 - y, 1 - normal);
            case WEST -> new Vec3(1 - normal, 1 - y, x);
            case EAST -> new Vec3(normal, 1 - y, 1 - x);
            case UP -> new Vec3(x, normal, y);
            case DOWN -> new Vec3(x, 1 - normal, 1 - y);
        };
    }

    public static Direction right(Direction face) {
        return switch (face) {
            case NORTH -> Direction.WEST;
            case EAST -> Direction.NORTH;
            case WEST -> Direction.SOUTH;
            default -> Direction.EAST;
        };
    }

    public static Direction down(Direction face) {
        return switch (face) {
            case UP -> Direction.SOUTH;
            case DOWN -> Direction.NORTH;
            default -> Direction.DOWN;
        };
    }

    public static List<Area> rectangles(ImprintPattern pattern) {
        return INK.asMap().computeIfAbsent(pattern, key -> mergeRectangles(key, false));
    }

    static List<Area> coverage(ImprintPattern pattern) {
        return MASKS.asMap().computeIfAbsent(pattern, key -> mergeRectangles(key, true));
    }

    private static List<Area> mergeRectangles(ImprintPattern pattern, boolean mask) {
        List<Area> result = new ArrayList<>();
        int[] pixels = pattern.pixels();
        if (mask) {
            for (int index = 0; index < pixels.length; index++) {
                if (pixels[index] != 0) {
                    pixels[index] = -1;
                }
            }
        }
        int width = pattern.width();
        for (int y = 0; y < pattern.height(); y++) {
            for (int x = 0; x < width; x++) {
                int color = pixels[y * width + x];
                if (color == 0) {
                    continue;
                }
                int endX = x + 1;
                while (endX < width && pixels[y * width + endX] == color) {
                    endX++;
                }
                int endY = y;
                while (endY < pattern.height()) {
                    int u = x;
                    while (u < endX && pixels[endY * width + u] == color) {
                        u++;
                    }
                    if (u != endX) {
                        break;
                    }
                    Arrays.fill(pixels, endY * width + x, endY * width + endX, 0);
                    endY++;
                }
                result.add(new Area(x, y, endX, endY, color));
            }
        }
        return List.copyOf(result);
    }

    /** 桶只筛选候选矩形，最终的交集仍使用原始双精度坐标。 */
    private static final class AreaIndex {
        private final List<Area> areas;
        private final IntArrayList[] buckets = new IntArrayList[SIZE * SIZE];

        private AreaIndex(List<Area> areas) {
            this.areas = areas;
            for (int index = 0; index < areas.size(); index++) {
                Area area = areas.get(index);
                int endX = cell(Math.nextDown(area.endX));
                int endY = cell(Math.nextDown(area.endY));
                for (int y = cell(area.y); y <= endY; y++) {
                    for (int x = cell(area.x); x <= endX; x++) {
                        int bucket = y * SIZE + x;
                        if (buckets[bucket] == null) {
                            buckets[bucket] = new IntArrayList();
                        }
                        buckets[bucket].add(index);
                    }
                }
            }
        }

        private void find(Area query, IntArrayList result) {
            result.clear();
            int minX = cell(query.x);
            int minY = cell(query.y);
            int endX = cell(Math.nextDown(query.endX));
            int endY = cell(Math.nextDown(query.endY));
            for (int y = minY; y <= endY; y++) {
                for (int x = minX; x <= endX; x++) {
                    var bucket = buckets[y * SIZE + x];
                    if (bucket == null) {
                        continue;
                    }
                    for (int i = 0; i < bucket.size(); i++) {
                        int index = bucket.getInt(i);
                        Area area = areas.get(index);
                        if (x == Math.max(minX, cell(area.x)) && y == Math.max(minY, cell(area.y))
                            && query.overlaps(area)) {
                            result.add(index);
                        }
                    }
                }
            }
        }

        private static int cell(double coordinate) {
            return Math.clamp((int) Math.floor(coordinate), 0, SIZE - 1);
        }
    }

    /** 轴对齐墨迹只存边界，斜边墨迹另存按正面积顺序排列的凸多边形。 */
    public record Area(double x, double y, double endX, double endY, int color, List<Point> polygon) {
        public Area(double x, double y, double endX, double endY, int color) {
            this(x, y, endX, endY, color, List.of());
        }

        public Area {
            polygon = List.copyOf(polygon);
        }

        static Area polygon(List<Point> ring, int color) {
            var box = StickerPatchIndex.Bounds.of(ring);
            return new Area(box.minU(), box.minV(), box.maxU(), box.maxV(), color, ring);
        }

        public List<Point> vertices() {
            return this.polygon.isEmpty() ? List.of(new Point(this.x, this.y), new Point(this.endX, this.y),
                new Point(this.endX, this.endY), new Point(this.x, this.endY)) : this.polygon;
        }

        /** 面内纵坐标向下，反向输出凸片使正面朝向玩家，末尾的三角形重复最后一个顶点。 */
        public void forEachQuad(Quad output) {
            var ring = this.vertices();
            for (int i = ring.size() - 1; i > 1; i -= 2) {
                output.accept(ring.getFirst(), ring.get(i), ring.get(i - 1), ring.get(Math.max(1, i - 2)));
            }
        }

        /** 预览和区块网格共用裁片的顶点顺序。 */
        @FunctionalInterface
        public interface Quad {
            void accept(Point a, Point b, Point c, Point d);
        }

        Area move(double dx, double dy) {
            if (!this.polygon.isEmpty()) {
                var ring = new Point[this.polygon.size()];
                for (int i = 0; i < ring.length; i++) {
                    var point = this.polygon.get(i);
                    ring[i] = new Point(point.u() + dx, point.v() + dy);
                }
                return new Area(this.x + dx, this.y + dy, this.endX + dx, this.endY + dy, this.color, List.of(ring));
            }
            return new Area(x + dx, y + dy, endX + dx, endY + dy, color);
        }

        boolean overlaps(Area bounds) {
            return Math.min(endX, bounds.endX) - Math.max(x, bounds.x) > EPSILON
                && Math.min(endY, bounds.endY) - Math.max(y, bounds.y) > EPSILON
                && (this.polygon.isEmpty() && bounds.polygon.isEmpty() || this.clip(bounds) != null);
        }

        static boolean anyOverlap(List<Area> placed, List<Area> mask) {
            if (placed.isEmpty() || mask.isEmpty()) {
                return false;
            }
            if (placed.size() < SIZE || mask.size() < SIZE) {
                for (Area area : placed) {
                    for (Area other : mask) {
                        if (area.overlaps(other)) {
                            return true;
                        }
                    }
                }
                return false;
            }
            var index = new AreaIndex(mask);
            var nearby = new IntArrayList();
            for (Area area : placed) {
                index.find(area, nearby);
                if (!nearby.isEmpty()) {
                    return true;
                }
            }
            return false;
        }

        public @Nullable Area clip(Area bounds) {
            double startX = Math.max(x, bounds.x);
            double startY = Math.max(y, bounds.y);
            double maxX = Math.min(endX, bounds.endX);
            double maxY = Math.min(endY, bounds.endY);
            if (maxX - startX <= EPSILON || maxY - startY <= EPSILON) {
                return null;
            }
            if (bounds.polygon.isEmpty() && startX == this.x && startY == this.y && maxX == this.endX && maxY == this.endY) {
                return this;
            }
            if (this.polygon.isEmpty() && bounds.polygon.isEmpty()) {
                return new Area(startX, startY, maxX, maxY, this.color);
            }
            var ring = StickerSurface.intersect(this.vertices(), bounds.vertices());
            if (ring.isEmpty() || StickerSurface.signedArea(ring) <= EPSILON * EPSILON) {
                return null;
            }
            if (ring == this.polygon) {
                return this;
            }
            // 浮点求交可能把共用格界算成略小于 0 或略大于 16。
            return polygon(ring.stream().map(p -> new Point(Math.clamp(p.u(), startX, maxX),
                Math.clamp(p.v(), startY, maxY))).toList(), this.color);
        }

        public static List<Area> subtract(List<Area> placed, List<Area> obstacles) {
            if (placed.isEmpty() || obstacles.isEmpty()) {
                return placed;
            }
            if (obstacles.size() < SIZE) {
                return subtractAll(placed, obstacles);
            }
            if (placed.size() == 1) {
                return sweep(obstacles, placed.getFirst());
            }
            var index = new AreaIndex(obstacles);
            var result = new ArrayList<Area>();
            var nearby = new IntArrayList();
            for (Area area : placed) {
                index.find(area, nearby);
                if (nearby.isEmpty()) {
                    result.add(area);
                    continue;
                }
                nearby.sort((IntComparator) null);
                if (nearby.size() >= SIZE) {
                    List<Area> cuts = new ArrayList<>(nearby.size());
                    for (int i = 0; i < nearby.size(); i++) {
                        cuts.add(obstacles.get(nearby.getInt(i)));
                    }
                    result.addAll(sweep(cuts, area));
                    continue;
                }
                List<Area> parts = List.of(area);
                for (int i = 0; i < nearby.size() && !parts.isEmpty(); i++) {
                    parts = subtractAll(parts, List.of(obstacles.get(nearby.getInt(i))));
                }
                result.addAll(parts);
            }
            return result;
        }

        /** 仅保留遮罩内的着色部分，每个裁片保留原墨色。 */
        public static List<Area> intersect(List<Area> placed, List<Area> mask) {
            if (placed.isEmpty() || mask.isEmpty()) {
                return List.of();
            }
            var result = new ArrayList<Area>();
            if (mask.size() < SIZE || placed.size() == 1) {
                for (Area area : placed) {
                    for (Area obstacle : mask) {
                        Area part = area.clip(obstacle);
                        if (part != null) {
                            result.add(part);
                        }
                    }
                }
            } else {
                var index = new AreaIndex(mask);
                var nearby = new IntArrayList();
                for (Area area : placed) {
                    index.find(area, nearby);
                    for (int i = 0; i < nearby.size(); i++) {
                        Area part = area.clip(mask.get(nearby.getInt(i)));
                        if (part != null) {
                            result.add(part);
                        }
                    }
                }
            }
            return result;
        }

        private static List<Area> subtractAll(List<Area> placed, List<Area> obstacles) {
            for (Area obstacle : obstacles) {
                List<Area> visible = new ArrayList<>();
                for (Area part : placed) {
                    part.subtract(obstacle, visible);
                }
                if (visible.isEmpty()) {
                    return List.of();
                }
                placed = visible;
            }
            return placed;
        }

        void subtract(Area blocked, List<Area> output) {
            if (!this.polygon.isEmpty() || !blocked.polygon.isEmpty()) {
                if (!this.overlaps(blocked)) {
                    output.add(this);
                    return;
                }
                for (var part : StickerSurface.subtract(List.of(this.vertices()), blocked.vertices())) {
                    if (StickerSurface.signedArea(part) > EPSILON * EPSILON) {
                        output.add(polygon(part, this.color));
                    }
                }
                return;
            }
            Area cut = clip(blocked);
            if (cut == null) {
                output.add(this);
                return;
            }
            if (cut.y - y > EPSILON) {
                output.add(new Area(x, y, endX, cut.y, color));
            }
            if (endY - cut.endY > EPSILON) {
                output.add(new Area(x, cut.endY, endX, endY, color));
            }
            if (cut.x - x > EPSILON) {
                output.add(new Area(x, cut.y, cut.x, cut.endY, color));
            }
            if (endX - cut.endX > EPSILON) {
                output.add(new Area(cut.endX, cut.y, endX, cut.endY, color));
            }
        }
    }
}
