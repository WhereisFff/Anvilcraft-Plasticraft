package dev.anvilcraft.plasticraft.client.renderer;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintGrid;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintTile;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintTile.Area;
import it.unimi.dsi.fastutil.doubles.Double2ObjectAVLTreeMap;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

final class ImprintRim {
    private static final Cache<List<Area>, Outline> OUTLINES = CacheBuilder.newBuilder().weakKeys().maximumSize(64).build();

    private ImprintRim() {
    }

    private record Outline(List<Edge> edges, Map<Area, List<Vec3>> junctions) {
    }

    // 未裁切的整图不受邻格影响，区段重建时可复用已抵消的边和接点。
    static List<Edge> whole(List<Area> image, boolean pixels, Map<Area, List<Vec3>> junctions) {
        var outline = OUTLINES.asMap().computeIfAbsent(image, areas -> {
            if (pixels || areas.size() == 1) {
                return new Outline(pixelEdges(areas, List.of(), null), Map.of());
            }
            var nodes = new IdentityHashMap<Area, List<Vec3>>();
            return new Outline(polygonEdges(areas, List.of(), null, nodes), nodes);
        });
        junctions.putAll(outline.junctions);
        return outline.edges;
    }

    static List<Edge> boundaries(List<Area> areas, List<Neighbor> neighbors, @Nullable NodeConsumer nodes) {
        return boundaries(areas, neighbors, nodes, null);
    }

    static List<Edge> boundaries(List<Area> areas, List<Neighbor> neighbors, @Nullable NodeConsumer nodes,
                                 @Nullable Map<Area, List<Vec3>> junctions) {
        if (areas.isEmpty()) {
            return List.of();
        }
        if (areas instanceof ImprintGrid grid && grid.cells() == 1 && neighbors.isEmpty() && junctions != null) {
            return whole(areas, grid.unitPixels(), junctions);
        }
        if (areas instanceof ImprintGrid grid && grid.unitPixels()
            && neighbors.stream().allMatch(part -> part.areas instanceof ImprintGrid)) {
            return pixelEdges(grid, neighbors, nodes);
        }
        if (areas.stream().anyMatch(area -> !area.polygon().isEmpty())
            || neighbors.stream().anyMatch(part -> part.areas.stream().anyMatch(area -> !area.polygon().isEmpty()))) {
            return polygonEdges(areas, neighbors, nodes, junctions);
        }
        if (areas.size() == 1 && neighbors.isEmpty()) {
            var area = areas.getFirst();
            var edges = List.of(new Edge(Side.LEFT, area.x(), area.y(), area.endY(), area.color()),
                new Edge(Side.RIGHT, area.endX(), area.y(), area.endY(), area.color()),
                new Edge(Side.TOP, area.y(), area.x(), area.endX(), area.color()),
                new Edge(Side.BOTTOM, area.endY(), area.x(), area.endX(), area.color()));
            if (nodes != null) {
                for (var edge : edges) {
                    var orientation = edge.side == Side.LEFT || edge.side == Side.RIGHT ? Side.LEFT : Side.TOP;
                    nodes.accept(orientation, edge.line, edge.start);
                    nodes.accept(orientation, edge.line, edge.end);
                }
            }
            return edges;
        }
        if (neighbors.isEmpty() && areas.size() >= ImprintTile.SIZE && areas.size() <= ImprintTile.SIZE * ImprintTile.SIZE) {
            var pixels = pixelBoundaries(areas, nodes);
            if (pixels != null) {
                return pixels;
            }
        }
        Map<Double, Double2ObjectAVLTreeMap<Transition>> vertical = new TreeMap<>();
        Map<Double, Double2ObjectAVLTreeMap<Transition>> horizontal = new TreeMap<>();
        for (Area area : areas) {
            add(vertical, area.x(), area.y(), area.endY(), -1, area.color(), true);
            add(vertical, area.endX(), area.y(), area.endY(), 1, area.color(), true);
            add(horizontal, area.y(), area.x(), area.endX(), -1, area.color(), true);
            add(horizontal, area.endY(), area.x(), area.endX(), 1, area.color(), true);
        }
        // 同张墙纸在格界两侧的边方向相反，相互抵消。孔洞和没有相邻裁片的部分留下侧面。
        for (Neighbor neighbor : neighbors) {
            for (Area area : neighbor.areas) {
                switch (neighbor.side) {
                    case LEFT -> {
                        if (area.endX() == ImprintTile.SIZE) {
                            add(vertical, 0, area.y(), area.endY(), 1, area.color(), false);
                        }
                    }
                    case RIGHT -> {
                        if (area.x() == 0) {
                            add(vertical, ImprintTile.SIZE, area.y(), area.endY(), -1, area.color(), false);
                        }
                    }
                    case TOP -> {
                        if (area.endY() == ImprintTile.SIZE) {
                            add(horizontal, 0, area.x(), area.endX(), 1, area.color(), false);
                        }
                    }
                    case BOTTOM -> {
                        if (area.y() == 0) {
                            add(horizontal, ImprintTile.SIZE, area.x(), area.endX(), -1, area.color(), false);
                        }
                    }
                    default -> throw new IllegalStateException("未知裁片边缘 " + neighbor.side);
                }
            }
        }
        List<Edge> result = new ArrayList<>();
        collect(result, vertical, Side.LEFT, Side.RIGHT, nodes);
        collect(result, horizontal, Side.TOP, Side.BOTTOM, nodes);
        return result;
    }

    private record Segment(Vec3 from, Vec3 to) {
        Edge edge(int color) {
            double dx = this.to.x - this.from.x;
            double dy = this.to.y - this.from.y;
            if (Math.abs(dy) > Math.abs(dx)) {
                return dy > 0 ? new Edge(Side.RIGHT, this.from.x, this.from.y, this.to.y, color, this.to.x)
                    : new Edge(Side.LEFT, this.to.x, this.to.y, this.from.y, color, this.from.x);
            }
            return dx > 0 ? new Edge(Side.TOP, this.from.y, this.from.x, this.to.x, color, this.to.y)
                : new Edge(Side.BOTTOM, this.to.y, this.to.x, this.from.x, color, this.from.y);
        }
    }

    // 等大的原像素只有整边相接。用同一量化坐标抵消共享边，省去逐点搜索共线顶点。
    private static List<Edge> pixelEdges(List<Area> grid, List<Neighbor> neighbors, @Nullable NodeConsumer nodes) {
        var boundary = new LinkedHashMap<Segment, Integer>();
        for (var area : grid) {
            var points = area.polygon();
            var previous = points.getLast();
            Vec3 from = vertex(previous.u(), previous.v());
            for (var point : points) {
                Vec3 to = vertex(point.u(), point.v());
                if (boundary.remove(new Segment(to, from)) == null) {
                    boundary.put(new Segment(from, to), area.color());
                }
                from = to;
            }
        }
        var result = new ArrayList<Edge>(boundary.size());
        boundary.forEach((segment, color) -> {
            var edge = segment.edge(color);
            if (!edge.slanted()) {
                for (var neighbor : neighbors) {
                    if (neighbor.side == edge.side) {
                        return;
                    }
                }
                if (nodes != null) {
                    var axis = edge.side == Side.LEFT || edge.side == Side.RIGHT ? Side.LEFT : Side.TOP;
                    nodes.accept(axis, edge.line, edge.start);
                    nodes.accept(axis, edge.line, edge.end);
                }
            }
            result.add(edge);
        });
        return result;
    }

    private static Vec3 vertex(double u, double v) {
        return new Vec3(Math.rint(u * 1e9) / 1e9, Math.rint(v * 1e9) / 1e9, 0);
    }

    // 先按共线顶点拆边，长边才能与多个短边抵消。邻格只参与消除格界上的侧壁。
    private static List<Edge> polygonEdges(List<Area> areas, List<Neighbor> neighbors, @Nullable NodeConsumer nodes,
                                          @Nullable Map<Area, List<Vec3>> junctions) {
        var vertices = new StickerEdges();
        var rings = new ArrayList<List<Vec3>>();
        for (var area : areas) {
            rings.add(area.vertices().stream().map(p -> new Vec3(p.u(), p.v(), 0)).toList());
        }
        for (var neighbor : neighbors) {
            int x = neighbor.side == Side.LEFT ? -ImprintTile.SIZE : neighbor.side == Side.RIGHT ? ImprintTile.SIZE : 0;
            int y = neighbor.side == Side.TOP ? -ImprintTile.SIZE : neighbor.side == Side.BOTTOM ? ImprintTile.SIZE : 0;
            for (var area : neighbor.areas) {
                var seam = area.vertices().stream().map(p -> new Vec3(x + p.u(), y + p.v(), 0))
                    .filter(p -> p.x >= 0 && p.x <= ImprintTile.SIZE && p.y >= 0 && p.y <= ImprintTile.SIZE).toList();
                if (seam.size() >= 2) {
                    rings.add(seam);
                }
            }
        }
        rings.forEach(vertices::index);
        var boundary = new LinkedHashMap<Segment, Integer>();
        for (int i = 0; i < rings.size(); i++) {
            var ring = vertices.split(rings.get(i));
            if (junctions != null && i < areas.size() && ring.size() > rings.get(i).size()) {
                junctions.put(areas.get(i), ring);
            }
            for (int j = 0; j < ring.size(); j++) {
                var from = ring.get(j);
                var to = ring.get((j + 1) % ring.size());
                if (boundary.remove(new Segment(to, from)) == null && i < areas.size()) {
                    boundary.put(new Segment(from, to), areas.get(i).color());
                }
            }
        }
        var result = new ArrayList<Edge>(boundary.size());
        boundary.forEach((segment, color) -> {
            var edge = segment.edge(color);
            result.add(edge);
            if (nodes != null && !edge.slanted()) {
                var axis = edge.side == Side.LEFT || edge.side == Side.RIGHT ? Side.LEFT : Side.TOP;
                nodes.accept(axis, edge.line, edge.start);
                nodes.accept(axis, edge.line, edge.end);
            }
        });
        return result;
    }

    private static @Nullable List<Edge> pixelBoundaries(List<Area> areas, @Nullable NodeConsumer nodes) {
        int size = ImprintTile.SIZE;
        int stride = size + 2;
        // 四周各保留一格空白，使孔洞和格界共用同一套相邻像素判定；空格由 null 表示，颜色可取任意整数。
        @Nullable Area[] pixels = new Area[stride * stride];
        for (Area area : areas) {
            int x = (int) area.x();
            int y = (int) area.y();
            if (x != area.x() || y != area.y() || x < 0 || x >= size || y < 0 || y >= size
                || area.endX() != x + 1 || area.endY() != y + 1) {
                return null;
            }
            int index = (y + 1) * stride + x + 1;
            if (pixels[index] != null) {
                return null;
            }
            pixels[index] = area;
        }
        var result = new ArrayList<Edge>();
        for (int line = 0; line <= size; line++) {
            scanPixels(pixels, stride + line, stride, 1, line, Side.LEFT, Side.RIGHT, result, nodes);
        }
        for (int line = 0; line <= size; line++) {
            scanPixels(pixels, line * stride + 1, 1, stride, line, Side.TOP, Side.BOTTOM, result, nodes);
        }
        return result;
    }

    private static void scanPixels(@Nullable Area[] pixels, int index, int step, int across, int line,
                                   Side negative, Side positive, List<Edge> result, @Nullable NodeConsumer nodes) {
        Side previous = null;
        int start = 0;
        int previousColor = 0;
        for (int at = 0; at <= ImprintTile.SIZE; at++, index += step) {
            Area before = pixels[index];
            Area after = pixels[index + across];
            Side side = null;
            int color = 0;
            if (before != null && after == null) {
                side = positive;
                color = before.color();
            } else if (after != null && before == null) {
                side = negative;
                color = after.color();
            }
            if (nodes != null && (previous != null || side != null)) {
                nodes.accept(negative, line, at);
            }
            if (side != previous || color != previousColor) {
                if (previous != null) {
                    result.add(new Edge(previous, line, start, at, previousColor));
                }
                start = at;
                previous = side;
                previousColor = color;
            }
        }
    }

    private static void add(Map<Double, Double2ObjectAVLTreeMap<Transition>> lines, double line, double start, double end,
                            int sign, int color, boolean local) {
        var vertices = lines.computeIfAbsent(line, ignored -> new Double2ObjectAVLTreeMap<>());
        vertices.computeIfAbsent(start, ignored -> new Transition()).add(sign, color, local, true);
        vertices.computeIfAbsent(end, ignored -> new Transition()).add(-sign, color, local, false);
    }

    private static void collect(List<Edge> result, Map<Double, Double2ObjectAVLTreeMap<Transition>> lines,
                                Side negative, Side positive, @Nullable NodeConsumer nodes) {
        lines.forEach((line, vertices) -> {
            double start = 0;
            int winding = 0;
            int active = 0;
            int localWinding = 0;
            int color = 0;
            for (var vertex : vertices.double2ObjectEntrySet()) {
                Transition transition = vertex.getValue();
                int nextWinding = localWinding + transition.localWinding;
                // 连续穿过端点的长边形成 T 接点。外轮廓和格界还需要与相邻裁片共享顶点。
                if (nodes != null && (active > transition.ends || localWinding != 0 || nextWinding != 0)) {
                    nodes.accept(negative, line, vertex.getDoubleKey());
                }
                active += transition.starts - transition.ends;
                localWinding = nextWinding;
                if (transition.winding == 0 && transition.colors == 0) {
                    continue;
                }
                if (winding < 0 && line != ImprintTile.SIZE) {
                    result.add(new Edge(negative, line, start, vertex.getDoubleKey(), color));
                } else if (winding > 0 && line != 0) {
                    result.add(new Edge(positive, line, start, vertex.getDoubleKey(), color));
                }
                winding += transition.winding;
                color ^= transition.colors;
                start = vertex.getDoubleKey();
            }
        });
    }

    interface NodeConsumer {
        void accept(Side side, double line, double coordinate);
    }

    private static final class Transition {
        private int winding;
        private int colors;
        private int localWinding;
        private int starts;
        private int ends;

        void add(int sign, int color, boolean local, boolean start) {
            this.winding += sign;
            this.colors ^= color;
            if (local) {
                this.localWinding += sign;
                if (start) {
                    this.starts++;
                } else {
                    this.ends++;
                }
            }
        }
    }

    record Neighbor(Side side, List<Area> areas) {
    }

    record Edge(Side side, double line, double start, double end, int color, double endLine) {
        Edge(Side side, double line, double start, double end, int color) {
            this(side, line, start, end, color, line);
        }

        boolean slanted() {
            return this.line != this.endLine;
        }

        Vec3 point(ImprintTile tile, double coordinate, double depth) {
            double at = coordinate == this.end ? this.endLine : this.line;
            return this.side == Side.LEFT || this.side == Side.RIGHT
                ? tile.point(at, coordinate, depth)
                : tile.point(coordinate, at, depth);
        }

        Vec3[] wall(ImprintTile tile, double top, double bottom) {
            Vec3 a = point(tile, this.start, top);
            Vec3 b = point(tile, this.end, top);
            Vec3 c = point(tile, this.end, bottom);
            Vec3 d = point(tile, this.start, bottom);
            if (this.side == Side.LEFT || this.side == Side.BOTTOM) {
                return new Vec3[]{d, c, b, a};
            }
            return new Vec3[]{a, b, c, d};
        }
    }

    enum Side {
        LEFT, RIGHT, TOP, BOTTOM;

        Direction direction(Direction face) {
            return switch (this) {
                case LEFT -> ImprintTile.right(face).getOpposite();
                case RIGHT -> ImprintTile.right(face);
                case TOP -> ImprintTile.down(face).getOpposite();
                case BOTTOM -> ImprintTile.down(face);
            };
        }
    }
}
