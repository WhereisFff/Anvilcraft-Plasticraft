package dev.anvilcraft.plasticraft.molding.imprint;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import dev.anvilcraft.plasticraft.entity.collision.PlasticConvexShape;
import dev.anvilcraft.plasticraft.entity.collision.PlasticEntityGeometry;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker.Patch;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker.Plane;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker.Point;
import dev.anvilcraft.plasticraft.molding.imprint.StickerPatchIndex.Bounds;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

/** 以同一组凸面求交和裁切，选择与贴放都使用模型的真实表面。 */
public final class StickerSurface {
    private static final double EPSILON = 1e-9;
    private static final Map<PlasticEntityGeometry, StickerSurface> MODELS = new WeakHashMap<>();
    private final List<PlasticConvexShape> solids;
    private final Map<Plane, List<List<Point>>> visible = new ConcurrentHashMap<>();
    private final Cache<Plane, StickerPatchIndex<List<Point>>> exposedFaces = CacheBuilder.newBuilder().maximumSize(64).build();
    private final List<Face> faces = new ArrayList<>();

    private StickerSurface(PlasticEntityGeometry geometry) {
        this.solids = new ArrayList<>(geometry.convexShapes());
        geometry.interactionVolumes().toAabbs().stream().map(PlasticConvexShape::box).forEach(this.solids::add);
        for (var solid : this.solids) {
            for (var face : solid.faces()) {
                addFace(face, face.normal());
            }
        }
        for (var face : geometry.sheetFaces()) {
            addFace(face, face.normal());
            addFace(face, face.normal().scale(-1));
        }
    }

    public static synchronized StickerSurface of(PlasticEntityGeometry geometry) {
        return MODELS.computeIfAbsent(geometry, StickerSurface::new);
    }

    private void addFace(PlasticConvexShape.Face face, Vec3 normal) {
        Plane plane = new Plane(normal, normal.dot(face.vertices().getFirst()));
        List<Point> polygon = new ArrayList<>(face.vertices().stream().distinct().map(plane::project).toList());
        if (signedArea(polygon) < 0) {
            Collections.reverse(polygon);
        }
        this.faces.add(new Face(plane, List.copyOf(polygon)));
    }

    public record Hit(Plane plane, Point point, double fraction) {
    }

    private record Face(Plane plane, List<Point> polygon) {
    }

    public boolean inside(Vec3 point) {
        for (var solid : this.solids) {
            if (solid.bounds().contains(point) && solid.faces().stream().allMatch(face -> face.signedDistance(point) < -EPSILON)) {
                return true;
            }
        }
        return false;
    }

    public @Nullable Hit clip(Vec3 start, Vec3 end) {
        Hit closest = null;
        Vec3 delta = end.subtract(start);
        for (var face : this.faces) {
            Plane plane = face.plane;
            double speed = plane.normal().dot(delta);
            if (speed >= -EPSILON) {
                continue;
            }
            double fraction = (plane.depth() - plane.normal().dot(start)) / speed;
            if (fraction < 0 || fraction > 1 || closest != null && fraction >= closest.fraction) {
                continue;
            }
            Point point = plane.project(start.add(delta.scale(fraction)));
            if (contains(face.polygon, point)) {
                closest = new Hit(plane, point, fraction);
            }
        }
        return closest;
    }

    public static boolean contains(List<Point> polygon, Point point) {
        for (int index = 0; index < polygon.size(); index++) {
            if (side(polygon.get(index), polygon.get((index + 1) % polygon.size()), point) < -EPSILON) {
                return false;
            }
        }
        return true;
    }

    private static boolean encloses(List<Point> boundary, List<Point> polygon) {
        for (int i = 0; i < boundary.size(); i++) {
            Point a = boundary.get(i);
            Point b = boundary.get((i + 1) % boundary.size());
            for (Point point : polygon) {
                if (side(a, b, point) < 0) {
                    return false;
                }
            }
        }
        return true;
    }

    public List<Patch> paint(Plane plane, Point center, ImprintPattern pattern) {
        return this.paint(plane, center, new ImprintPlacement.Print(pattern, 0));
    }

    EntitySticker place(Plane plane, Point center, ImprintPlacement.Print print, PlasticMaterial material, DyeColor color) {
        if (print.angle() == 0) {
            return new EntitySticker(UUID.randomUUID(), material, color, plane, this.paint(plane, center, print));
        }
        var oriented = plane.oriented(print.angle());
        var point = oriented.project(plane.point(center.u(), center.v()));
        var origin = new Point(point.u() - print.pattern().width() / 32d, point.v() - print.pattern().height() / 32d);
        return new EntitySticker(UUID.randomUUID(), material, color, oriented, this.coverage(plane, center, print),
            Optional.of(new EntitySticker.Ink(origin, print.pattern())));
    }

    public List<Patch> paint(Plane plane, Point center, ImprintPlacement.Print print) {
        return this.cut(plane, center, print, ImprintTile.rectangles(print.pattern()), false);
    }

    public List<Patch> coverage(Plane plane, Point center, ImprintPattern pattern) {
        return this.coverage(plane, center, new ImprintPlacement.Print(pattern, 0));
    }

    List<Patch> coverage(Plane plane, Point center, ImprintPlacement.Print print) {
        return this.cut(plane, center, print, ImprintTile.coverage(print.pattern()), false);
    }

    boolean touches(Plane plane, Point center, ImprintPlacement.Print print) {
        return !this.cut(plane, center, print, ImprintTile.coverage(print.pattern()), true).isEmpty();
    }

    private List<Patch> cut(Plane plane, Point center, ImprintPlacement.Print print, List<ImprintTile.Area> areas, boolean firstOnly) {
        Plane oriented = plane.oriented(print.angle());
        if (oriented != plane) {
            center = oriented.project(plane.point(center.u(), center.v()));
        }
        var surface = this.exposedFaces.asMap().computeIfAbsent(oriented, key -> {
            var index = new StickerPatchIndex<List<Point>>();
            for (var face : this.visible.computeIfAbsent(plane, this::exposed)) {
                var points = key == plane ? face
                    : face.stream().map(p -> key.project(plane.point(p.u(), p.v()))).toList();
                index.add(points, points);
            }
            return index;
        });
        List<Patch> result = new ArrayList<>();
        double left = center.u() - print.pattern().width() / 32d;
        double top = center.v() - print.pattern().height() / 32d;
        for (var area : areas) {
            double low = left + area.x() / 16;
            double high = left + area.endX() / 16;
            double first = top + area.y() / 16;
            double last = top + area.endY() / 16;
            var rect = List.of(new Point(low, first), new Point(high, first), new Point(high, last), new Point(low, last));
            for (var entry : surface.overlapping(new Bounds(low, first, high, last))) {
                var polygon = entry.polygon();
                var part = encloses(polygon, rect) ? rect : intersect(polygon, rect);
                appendPatch(result, area.color(), part);
                if (firstOnly && !result.isEmpty()) {
                    return result;
                }
            }
        }
        return List.copyOf(result);
    }

    /** 遮罩已按新图的非透明区域裁到宿主表面，覆盖处的旧墨随贴放永久移除。 */
    public static List<EntitySticker> overpaint(List<EntitySticker> previous, EntitySticker placed, List<Patch> coverage) {
        Map<Plane, StickerPatchIndex<Patch>> masks = new HashMap<>();
        var result = new ArrayList<EntitySticker>(previous.size() + 1);
        for (var old : previous) {
            if (!old.plane().matches(placed.plane())) {
                result.add(old);
                continue;
            }
            var mask = masks.computeIfAbsent(old.plane(), plane -> {
                var index = new StickerPatchIndex<Patch>();
                for (var patch : coverage) {
                    var ring = patch.vertices();
                    if (!plane.equals(placed.plane())) {
                        ring = ring.stream().map(point -> plane.project(placed.plane().point(point.u(), point.v()))).toList();
                    }
                    index.add(patch, ring);
                }
                return index;
            });
            var remaining = trim(old, mask);
            if (remaining != null) {
                result.add(remaining);
            }
        }
        result.add(placed);
        return List.copyOf(result);
    }

    private static @Nullable EntitySticker trim(EntitySticker old, StickerPatchIndex<Patch> mask) {
        List<Patch> remaining = null;
        for (int i = 0; i < old.patches().size(); i++) {
            var patch = old.patches().get(i);
            var original = patch.vertices();
            List<List<Point>> polygons = List.of(original);
            for (var entry : mask.overlapping(Bounds.of(original))) {
                if (encloses(entry.polygon(), original)) {
                    polygons = List.of();
                    break;
                }
                polygons = subtract(polygons, entry.polygon());
                if (polygons.isEmpty()) {
                    break;
                }
            }
            if (polygons.size() == 1 && polygons.getFirst() == original) {
                if (remaining != null) {
                    remaining.add(patch);
                }
            } else {
                if (remaining == null) {
                    remaining = new ArrayList<>(old.patches().subList(0, i));
                }
                for (var polygon : polygons) {
                    appendPatch(remaining, patch.color(), polygon);
                }
            }
        }
        if (remaining == null) {
            return old;
        }
        return remaining.isEmpty() ? null
            : new EntitySticker(old.sheetId(), old.material(), old.color(), old.plane(), remaining, old.ink());
    }

    private static void appendPatch(List<Patch> patches, int color, List<Point> polygon) {
        if (polygon.size() < 3) {
            return;
        }
        if (polygon.size() <= 4) {
            patches.add(new Patch(color, polygon));
            return;
        }
        for (int index = 1; index + 1 < polygon.size(); index++) {
            var triangle = List.of(polygon.getFirst(), polygon.get(index), polygon.get(index + 1));
            if (signedArea(triangle) > EPSILON * EPSILON) {
                patches.add(new Patch(color, triangle));
            }
        }
    }

    private List<List<Point>> exposed(Plane plane) {
        List<List<Point>> visible = new ArrayList<>();
        for (var face : this.faces) {
            if (face.plane.matches(plane)) {
                // 共面部件可能部分重合，重合区的半透明像素只应绘制一次。
                List<List<Point>> parts = List.of(face.polygon);
                for (var other : visible) {
                    parts = subtract(parts, other);
                }
                visible.addAll(parts);
            }
        }
        for (var solid : this.solids) {
            var section = section(solid, plane);
            if (section.size() >= 3) {
                visible = subtract(visible, section);
            }
        }
        return visible;
    }

    private static List<Point> section(PlasticConvexShape solid, Plane plane) {
        var range = solid.project(plane.normal());
        if (range.maximum() <= plane.depth() + EPSILON || range.minimum() > plane.depth() + EPSILON) {
            return List.of();
        }
        List<Point> ring = new ArrayList<>();
        for (var edge : solid.edges()) {
            double first = plane.normal().dot(edge.start()) - plane.depth();
            double last = plane.normal().dot(edge.end()) - plane.depth();
            if (Math.abs(first) < EPSILON) {
                addDistinct(ring, plane.project(edge.start()));
            }
            if (Math.abs(last) < EPSILON) {
                addDistinct(ring, plane.project(edge.end()));
            }
            if (first * last < 0) {
                addDistinct(ring, plane.project(edge.start().lerp(edge.end(), first / (first - last))));
            }
        }
        if (ring.size() < 3) {
            return List.of();
        }
        double centerU = ring.stream().mapToDouble(Point::u).average().orElseThrow();
        double centerV = ring.stream().mapToDouble(Point::v).average().orElseThrow();
        ring.sort(Comparator.comparingDouble(p -> Math.atan2(p.v() - centerV, p.u() - centerU)));
        return signedArea(ring) > EPSILON * EPSILON ? ring : List.of();
    }

    static List<List<Point>> subtract(List<List<Point>> polygons, List<Point> mask) {
        List<List<Point>> result = new ArrayList<>();
        for (var polygon : polygons) {
            if (intersect(polygon, mask).isEmpty()) {
                result.add(polygon);
                continue;
            }
            List<Point> remainder = polygon;
            for (int index = 0; index < mask.size() && !remainder.isEmpty(); index++) {
                Point start = mask.get(index);
                Point end = mask.get((index + 1) % mask.size());
                List<Point> outside = half(remainder, end, start);
                if (!outside.isEmpty()) {
                    result.add(outside);
                }
                remainder = half(remainder, start, end);
            }
        }
        return result;
    }

    static List<Point> intersect(List<Point> polygon, List<Point> mask) {
        for (int index = 0; index < mask.size() && !polygon.isEmpty(); index++) {
            polygon = half(polygon, mask.get(index), mask.get((index + 1) % mask.size()));
        }
        return polygon;
    }

    private static List<Point> half(List<Point> polygon, Point start, Point end) {
        int inside = 0;
        for (Point point : polygon) {
            if (side(start, end, point) >= 0) {
                inside++;
            }
        }
        if (inside == polygon.size()) {
            return polygon;
        }
        if (inside == 0) {
            return List.of();
        }
        List<Point> result = new ArrayList<>();
        Point previous = polygon.getLast();
        double before = side(start, end, previous);
        for (Point current : polygon) {
            double after = side(start, end, current);
            if ((before < 0) != (after < 0)) {
                double fraction = before / (before - after);
                addDistinct(result, new Point(previous.u() + (current.u() - previous.u()) * fraction,
                    previous.v() + (current.v() - previous.v()) * fraction));
            }
            if (after >= 0) {
                addDistinct(result, current);
            }
            previous = current;
            before = after;
        }
        return result.size() >= 3 && signedArea(result) > EPSILON * EPSILON ? result : List.of();
    }

    private static void addDistinct(List<Point> points, Point point) {
        for (Point other : points) {
            if (Math.abs(point.u() - other.u()) < EPSILON && Math.abs(point.v() - other.v()) < EPSILON) {
                return;
            }
        }
        points.add(point);
    }

    private static double side(Point start, Point end, Point point) {
        return (end.u() - start.u()) * (point.v() - start.v()) - (end.v() - start.v()) * (point.u() - start.u());
    }

    static double signedArea(List<Point> ring) {
        double area = 0;
        for (int index = 1; index + 1 < ring.size(); index++) {
            area += side(ring.getFirst(), ring.get(index), ring.get(index + 1));
        }
        return area / 2;
    }
}
