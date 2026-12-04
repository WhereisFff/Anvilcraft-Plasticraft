package dev.anvilcraft.plasticraft.client.renderer;

import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker.Point;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 一个宿主的贴纸共用棱线和角帽；所有顶点都保存在模型局部空间。 */
final class StickerMesh {
    static final double BIAS = 1d / 512;
    private final List<Paint> paints = new ArrayList<>();
    private final List<Face> surface = new ArrayList<>();
    private final Map<Segment, List<Edge>> edges = new LinkedHashMap<>();
    private final Map<EntitySticker.Plane, Set<EntitySticker.Plane>> folds = new HashMap<>();

    record Paint(int index, EntitySticker.Plane plane, StickerRaster image, StickerRaster.Substrate substrate, List<Vec3> ring) {
        PlasticMaterial material() {
            return substrate.material();
        }

        DyeColor color() {
            return substrate.color();
        }

        Paint withImage(StickerRaster texture) {
            return new Paint(index, plane, texture, substrate, ring);
        }

        Vec3 normal() {
            return plane.normal();
        }
    }

    record Face(Paint paint, boolean back, Vec3 normal, List<Vec3> ring, Projection mapping) {
        boolean solid() {
            return back ? !paint.material().isTransparent() : paint.image.solid();
        }

        Point uv(Vec3 point) {
            return mapping.uv(point);
        }

        Face withRing(List<Vec3> vertices) {
            return new Face(paint, back, normal, vertices, mapping);
        }
    }

    @FunctionalInterface
    private interface Projection {
        Point uv(Vec3 point);
    }

    private record Edge(Paint paint, Vec3 start, Vec3 end) {
        Projection mapping() {
            Vec3 delta = end.subtract(start);
            double length = delta.length();
            Vec3 axis = delta.scale(1 / length);
            // 沿棱投影让整条倒角沿厚度共用同一排墨色，端点退入本面的内侧纹素。
            double inset = Math.min(length / 8, paint.image.texel() / 256);
            Vec3 interior = mean(paint.ring);
            return point -> {
                double distance = Math.clamp(point.subtract(start).dot(axis), inset, length - inset);
                Vec3 sample = start.add(axis.scale(distance));
                return paint.image.uv(paint.plane.project(inset(sample, interior, inset)));
            };
        }
    }

    private record Segment(Vec3 low, Vec3 high) {
        static Segment of(Vec3 start, Vec3 end) {
            int order = Double.compare(start.x, end.x);
            if (order == 0) {
                order = Double.compare(start.y, end.y);
            }
            if (order == 0) {
                order = Double.compare(start.z, end.z);
            }
            return order < 0 ? new Segment(start, end) : new Segment(end, start);
        }
    }

    private record Arc(Vec3 from, Vec3 to, Face face) {
    }

    static List<Face> bake(List<EntitySticker> stickers) {
        return fromTiles(StickerRaster.bake(stickers));
    }

    static List<Face> fromTiles(List<StickerRaster.Tile> tiles) {
        var mesh = new StickerMesh();
        mesh.index(tiles);
        mesh.join();
        return mesh.finish();
    }

    private void index(List<StickerRaster.Tile> tiles) {
        var lines = new StickerEdges();
        for (var tile : tiles) {
            var plane = tile.plane();
            Vec3 right = plane.right();
            Vec3 down = plane.down();
            Vec3 origin = plane.normal().scale(plane.depth());
            for (var outline : tile.fronts()) {
                var ring = outline.stream().map(point -> origin.add(right.scale(point.u())).add(down.scale(point.v()))).toList();
                lines.index(ring);
                paints.add(new Paint(paints.size(), plane, tile.image(), tile.substrate(), ring));
            }
            for (var back : tile.backs()) {
                var ring = back.ring().reversed().stream()
                    .map(point -> origin.add(right.scale(point.u())).add(down.scale(point.v()))).toList();
                var paint = new Paint(-1, plane, tile.image(), back.substrate(), ring);
                surface.add(new Face(paint, true, plane.normal().scale(-1), ring,
                    point -> new Point(Math.clamp(right.dot(point) - back.u(), 0, 1), Math.clamp(down.dot(point) - back.v(), 0, 1))));
            }
        }
        for (var paint : paints) {
            List<Vec3> base = lines.split(paint.ring);
            if (base.size() < 3) {
                continue;
            }
            Vec3 shift = paint.normal().scale(BIAS);
            surface.add(new Face(paint, false, paint.normal(), base.stream().map(point -> point.add(shift)).toList(),
                point -> paint.image.uv(paint.plane.project(point))));
            for (int index = 0; index < base.size(); index++) {
                Vec3 start = base.get(index);
                Vec3 end = base.get((index + 1) % base.size());
                edges.computeIfAbsent(Segment.of(start, end), ignored -> new ArrayList<>()).add(new Edge(paint, start, end));
            }
        }
    }

    private void join() {
        for (var incident : edges.values()) {
            // 先抵消平面内部的边，同一直线上相接的不同颜色也不应生成侧壁。
            for (int index = incident.size() - 1; index >= 0; index--) {
                var edge = incident.get(index);
                for (int other = index - 1; other >= 0; other--) {
                    var candidate = incident.get(other);
                    if (edge.start.equals(candidate.end) && edge.paint.plane.matches(candidate.paint.plane)) {
                        incident.remove(index);
                        incident.remove(other);
                        index--;
                        break;
                    }
                }
            }
            while (!incident.isEmpty()) {
                Edge edge = incident.removeLast();
                Edge neighbor = neighbor(edge, incident);
                if (neighbor == null) {
                    strip(edge, Vec3.ZERO);
                    continue;
                }
                incident.remove(neighbor);
                Vec3 normal = edge.paint.normal();
                Vec3 other = neighbor.paint.normal();
                Vec3 inside = normal.cross(edge.end.subtract(edge.start));
                if (inside.dot(other) > 0) {
                    fold(edge.paint.plane, neighbor.paint.plane);
                    fold(neighbor.paint.plane, edge.paint.plane);
                } else {
                    bevel(edge, neighbor);
                }
            }
        }
    }

    private void bevel(Edge first, Edge second) {
        Vec3 delta = first.end.subtract(first.start);
        Vec3 top = first.paint.normal().scale(BIAS);
        Vec3 across = second.paint.normal().scale(BIAS).subtract(top);
        Vec3 origin = first.start.add(top);
        var ring = List.of(first.end.add(top), origin, second.end.add(second.paint.normal().scale(BIAS)),
            second.start.add(second.paint.normal().scale(BIAS)));
        var firstUv = first.mapping();
        var secondUv = second.mapping();
        int width = Math.min(1022, Math.max(edgePixels(first), edgePixels(second)));
        int[] pixels = new int[2 * width];
        for (int x = 0; x < width; x++) {
            Vec3 point = first.start.lerp(first.end, (x + 0.5) / width);
            pixels[x] = first.paint.image.sample(firstUv.uv(point));
            pixels[x + width] = second.paint.image.sample(secondUv.uv(point));
        }
        Vec3 area = areaVector(ring);
        var paint = first.paint.withImage(StickerRaster.detail(width, 2, pixels));
        double length = delta.lengthSqr();
        double span = across.lengthSqr();
        surface.add(new Face(paint, false, area.scale(1 / area.length()), ring, point -> {
            var relative = point.subtract(origin);
            return new Point(Math.clamp(relative.dot(delta) / length, 0, 1), 0.25 + 0.5 * Math.clamp(relative.dot(across) / span, 0, 1));
        }));
    }

    private static int edgePixels(Edge edge) {
        var a = edge.paint.plane.project(edge.start);
        var b = edge.paint.plane.project(edge.end);
        double du = Math.abs(a.u() - b.u()) / edge.paint.image.texel();
        double dv = Math.abs(a.v() - b.v()) / edge.paint.image.texel();
        double span = Math.max(du, dv);
        var start = edge.paint.image.uv(a);
        double phase = du > dv ? start.u() * edge.paint.image.width() : start.v() * edge.paint.image.height();
        // 斜边和落在半个纹素上的端点需要更细的边带，以保留各段实际经过的边色。
        if (Math.min(du, dv) > 1e-7 || Math.abs(span - Math.rint(span)) > 1e-7 || Math.abs(phase - Math.rint(phase)) > 1e-7) {
            span *= 8;
        }
        return Math.max(1, (int) Math.ceil(span - 1e-7));
    }

    private static @Nullable Edge neighbor(Edge edge, List<Edge> candidates) {
        Vec3 axis = edge.end.subtract(edge.start);
        axis = axis.scale(1 / axis.length());
        Vec3 inward = edge.paint.normal().cross(axis);
        @Nullable Edge adjacent = null;
        double nearest = Double.POSITIVE_INFINITY;
        for (var other : candidates) {
            if (!other.end.equals(edge.start) || Math.abs(edge.paint.normal().dot(other.paint.normal())) >= 1 - 1e-12) {
                continue;
            }
            // 多个部件共用一条棱时，沿外侧扇区寻找相邻面，贴放次序不应改变接缝。
            Vec3 next = axis.cross(other.paint.normal());
            double angle = Math.atan2(axis.dot(inward.cross(next)), inward.dot(next));
            if (angle < 0) {
                angle += 2 * Math.PI;
            }
            if (angle < nearest) {
                adjacent = other;
                nearest = angle;
            }
        }
        return adjacent;
    }

    private void fold(EntitySticker.Plane plane, EntitySticker.Plane neighbor) {
        folds.computeIfAbsent(plane, ignored -> new LinkedHashSet<>()).add(neighbor);
    }

    private void strip(Edge edge, Vec3 bottom) {
        Vec3 top = edge.paint.normal().scale(BIAS);
        Vec3 upperStart = edge.start.add(top);
        Vec3 upperEnd = edge.end.add(top);
        Vec3 lowerStart = edge.start.add(bottom);
        Vec3 lowerEnd = edge.end.add(bottom);
        addFace(edge, List.of(upperEnd, upperStart, lowerStart, lowerEnd));
    }

    private void addFace(Edge edge, List<Vec3> ring) {
        Vec3 area = areaVector(ring);
        if (area.lengthSqr() > 1e-28) {
            surface.add(new Face(edge.paint, false, area.scale(1 / area.length()), ring, edge.mapping()));
        }
    }

    private List<Face> finish() {
        List<Face> visible = trimFolds();
        var lines = new StickerEdges();
        visible.forEach(face -> lines.index(face.ring));
        Map<Segment, List<Arc>> boundary = new LinkedHashMap<>();
        List<Face> result = new ArrayList<>();
        for (var face : visible) {
            var ring = lines.split(face.ring);
            if (ring.size() < 3 || areaVector(ring).dot(face.normal) <= 1e-14) {
                continue;
            }
            for (int index = 0; index < ring.size(); index++) {
                Vec3 start = ring.get(index);
                Vec3 end = ring.get((index + 1) % ring.size());
                Segment segment = Segment.of(start, end);
                var arcs = boundary.computeIfAbsent(segment, ignored -> new ArrayList<>());
                var opposite = arcs.stream().filter(arc -> arc.from.equals(start)).findFirst();
                if (opposite.isPresent()) {
                    arcs.remove(opposite.get());
                    if (arcs.isEmpty()) {
                        boundary.remove(segment);
                    }
                } else {
                    arcs.add(new Arc(end, start, face));
                }
            }
            subdivide(face, ring, result);
        }
        // 正面、底面和侧壁两两抵消后，剩下的有向边恰好围出倒角末端及多面交点的角帽。
        Map<Vec3, List<Arc>> outgoing = new LinkedHashMap<>();
        boundary.values().forEach(arcs -> arcs.forEach(arc -> outgoing.computeIfAbsent(arc.from, ignored -> new ArrayList<>()).add(arc)));
        while (!outgoing.isEmpty()) {
            Vec3 start = outgoing.keySet().iterator().next();
            Vec3 point = start;
            List<Arc> loop = new ArrayList<>();
            do {
                var arcs = outgoing.get(point);
                Arc next = arcs.removeLast();
                if (arcs.isEmpty()) {
                    outgoing.remove(point);
                }
                loop.add(next);
                point = next.to;
            } while (!point.equals(start));
            cap(loop, result);
        }
        return List.copyOf(result);
    }

    private static void cap(List<Arc> loop, List<Face> result) {
        if (loop.size() < 3) {
            return;
        }
        if (loop.size() == 3) {
            corner(loop, result);
            return;
        }
        Vec3 center = mean(loop.stream().map(Arc::from).toList());
        for (var arc : loop) {
            var ring = List.of(center, arc.from, arc.to);
            Vec3 area = areaVector(ring);
            if (area.lengthSqr() > 1e-28) {
                var face = arc.face;
                var midpoint = arc.from.lerp(arc.to, 0.5);
                Point uv = face.back ? face.paint.image.uv(face.paint.plane.project(
                    inset(midpoint, mean(face.paint.ring), face.paint.image.texel() / 256))) : face.uv(midpoint);
                result.add(new Face(face.paint, false, area.scale(1 / area.length()), ring, ignored -> uv));
            }
        }
    }

    private static void corner(List<Arc> loop, List<Face> result) {
        Vec3 origin = loop.getFirst().from;
        Vec3 u = loop.get(1).from.subtract(origin);
        Vec3 v = loop.get(2).from.subtract(origin);
        Vec3 area = u.cross(v);
        double square = area.lengthSqr();
        if (square <= 1e-28) {
            return;
        }
        int size = 16;
        int[] colors = new int[3];
        for (int i = 0; i < colors.length; i++) {
            var arc = loop.get(i);
            var face = arc.face;
            Point uv = face.back ? face.paint.image.uv(face.paint.plane.project(
                inset(arc.from, mean(face.paint.ring), face.paint.image.texel() / 256))) : face.uv(arc.from);
            colors[i] = face.paint.image.sample(uv);
        }
        int[] pixels = new int[size * size];
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                double a = (x + 0.5) / size;
                double b = (y + 0.5) / size;
                double c = 1 - a - b;
                pixels[y * size + x] = c >= a && c >= b ? colors[0] : a >= b ? colors[1] : colors[2];
            }
        }
        var paint = loop.getFirst().face.paint.withImage(StickerRaster.detail(size, size, pixels));
        var ring = loop.stream().map(Arc::from).toList();
        Vec3 axisU = v.cross(area).scale(1 / square);
        Vec3 axisV = area.cross(u).scale(1 / square);
        result.add(new Face(paint, false, area.scale(1 / Math.sqrt(square)), ring, point -> {
            Vec3 relative = point.subtract(origin);
            return new Point(Math.clamp(relative.dot(axisU), 0, 1), Math.clamp(relative.dot(axisV), 0, 1));
        }));
    }

    private static void subdivide(Face face, List<Vec3> ring, List<Face> result) {
        if (ring.size() <= 4 && (ring.size() == 3 || strictlyConvex(ring, face.normal))) {
            result.add(face.withRing(ring));
        } else {
            Vec3 center = mean(ring);
            for (int index = 0; index < ring.size(); index++) {
                var triangle = List.of(center, ring.get(index), ring.get((index + 1) % ring.size()));
                if (areaVector(triangle).dot(face.normal) > 1e-14) {
                    result.add(face.withRing(triangle));
                }
            }
        }
    }

    private List<Face> trimFolds() {
        if (folds.isEmpty()) {
            return surface;
        }
        Map<EntitySticker.Plane, List<StickerCrease>> covers = new HashMap<>();
        for (var entry : folds.entrySet()) {
            List<StickerCrease> prisms = new ArrayList<>();
            for (var paint : paints) {
                if (entry.getValue().stream().anyMatch(plane -> plane.matches(paint.plane))) {
                    prisms.add(new StickerCrease(paint.index, paint.ring, paint.normal(), BIAS));
                }
            }
            covers.put(entry.getKey(), prisms);
        }
        List<Face> result = new ArrayList<>();
        for (var face : surface) {
            var prisms = covers.get(face.paint.plane);
            if (face.back || prisms == null) {
                result.add(face);
                continue;
            }
            var bounds = StickerCrease.bounds(face.ring);
            List<List<Vec3>> parts = List.of(face.ring);
            for (var prism : prisms) {
                if (prism.touches(bounds)) {
                    List<List<Vec3>> rest = new ArrayList<>();
                    parts.forEach(part -> prism.subtract(part, face.paint.index, rest));
                    parts = rest;
                }
            }
            for (var part : parts) {
                if (areaVector(part).dot(face.normal) > 1e-14) {
                    result.add(face.withRing(part));
                }
            }
        }
        return result;
    }

    private static boolean strictlyConvex(List<Vec3> ring, Vec3 normal) {
        for (int index = 0; index < ring.size(); index++) {
            Vec3 start = ring.get(index);
            Vec3 first = ring.get((index + 1) % ring.size()).subtract(start);
            Vec3 second = ring.get((index + 2) % ring.size()).subtract(start);
            if (first.cross(second).dot(normal) <= 1e-14) {
                return false;
            }
        }
        return true;
    }

    private static Vec3 areaVector(List<Vec3> ring) {
        Vec3 area = Vec3.ZERO;
        Vec3 start = ring.getFirst();
        for (int index = 1; index + 1 < ring.size(); index++) {
            area = area.add(ring.get(index).subtract(start).cross(ring.get(index + 1).subtract(start)));
        }
        return area;
    }

    private static Vec3 inset(Vec3 point, Vec3 interior, double step) {
        double distance = point.distanceTo(interior);
        return distance > step ? point.lerp(interior, step / distance) : interior;
    }

    private static Vec3 mean(List<Vec3> ring) {
        return ring.stream().reduce(Vec3.ZERO, Vec3::add).scale(1d / ring.size());
    }
}
