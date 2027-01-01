package dev.anvilcraft.plasticraft.molding.bake;

import dev.anvilcraft.plasticraft.molding.bake.MoldingModelBaker.BakeLimitException;
import dev.anvilcraft.plasticraft.molding.bake.MoldingModelBaker.ElementGeometry;
import dev.anvilcraft.plasticraft.molding.bake.MoldingModelBaker.FacePolygon;
import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.FaceUv;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticSurfaceAdapter;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 在源面上裁出可见轮廓，另按切割平面拆分凸碰撞体。拆分产生的封口只参与碰撞。 */
final class MoldingCuts {
    private static final double EPSILON = 1e-7;
    private final Map<UUID, Solid> solids = new LinkedHashMap<>();
    private final Set<UUID> removed = new HashSet<>();
    private int visits = MoldingModelBaker.MAX_CELL_VISITS;
    private int coreQuads;

    static @Nullable MoldingCuts resolve(
        EditableMoldingModel model, BakedMoldingModel baked, List<ElementGeometry> elements, double cutY
    ) {
        if (elements.stream().noneMatch(e -> e.source().hasVolume() && MoldingModelBaker.hasNegativeOrientation(e.vertices()))) {
            return null;
        }
        var result = new MoldingCuts();
        var bodies = new ArrayList<Solid>();
        var candidates = new ArrayList<Solid>();
        for (var element : elements) {
            if (element.source().hasVolume()) {
                var solid = new Solid(element, MoldingModelBaker.orientedCubeFaces(element.vertices()));
                (MoldingModelBaker.hasNegativeOrientation(element.vertices()) ? candidates : bodies).add(solid);
            }
        }
        if (bodies.isEmpty()) {
            return null;
        }
        // 独立的反向件仍可用作墙。贴合墙壁但不与墙重叠的填充块由已有容器内腔判定决定。
        for (var candidate : candidates) {
            if (bodies.stream().anyMatch(body -> body.intersects(candidate))) {
                result.removed.add(candidate.id);
            }
        }
        if (result.removed.size() < candidates.size()) {
            var analysis = MoldingProductTypes.functionalAnalysis(model.requestedType(), model, baked);
            var cavity = MoldingProductTypes.cavityMask(model.requestedType(), analysis);
            if (!cavity.isEmpty()) {
                MoldingModelBaker.negativeMasksById(model, e -> !result.removed.contains(e.id()))
                    .filter(entry -> cavity.intersects(entry.getValue()))
                    .forEach(entry -> result.removed.add(entry.getKey()));
            }
        }
        if (result.removed.isEmpty()) {
            return null;
        }
        // 欠料时正负形共用同一截面，负形的封口与正形的封口相抵。
        for (var element : elements) {
            if (element.source().hasVolume()) {
                var faces = MoldingModelBaker.clipCube(element.vertices(), cutY);
                if (!faces.isEmpty()) {
                    result.solids.put(element.source().id(), new Solid(element, faces));
                }
            }
        }
        return result;
    }

    Set<UUID> removed() {
        return this.removed;
    }

    void append(ElementGeometry element, List<MoldingQuad> surface, List<MoldingConvexHull> hulls, List<FaceUv> mapping, boolean textured) {
        Solid solid = this.solids.get(element.source().id());
        if (solid == null) {
            return;
        }
        boolean inward = this.removed.contains(solid.id);
        if (!inward) {
            this.appendCollision(solid, hulls);
        }
        for (int index = 0; index < solid.faces.size(); index++) {
            this.appendFace(solid, inward, element, index, surface, mapping, textured);
        }
    }

    private void appendCollision(Solid solid, List<MoldingConvexHull> hulls) {
        var pieces = List.of(solid.faces);
        for (var other : this.solids.values()) {
            if (this.removed.contains(other.id) && solid.touches(other)) {
                List<List<FacePolygon>> next = new ArrayList<>();
                for (var piece : pieces) {
                    this.visit(piece.size());
                    other.subtract(piece, next);
                    if (next.size() + hulls.size() > EditableMoldingModel.MAX_ELEMENTS) {
                        throw new BakeLimitException("Too many cut collision hulls");
                    }
                }
                pieces = next;
            }
        }
        for (var piece : pieces) {
            for (var face : piece) {
                int size = face.vertices().size();
                this.coreQuads += size == 4 ? 1 : size - 2;
            }
            if (hulls.size() >= EditableMoldingModel.MAX_ELEMENTS || this.coreQuads > MoldedPlasticSurfaceAdapter.MAX_SURFACES) {
                throw new BakeLimitException("Cut exceeds collision or elastic core budget");
            }
            hulls.add(MoldingModelBaker.createConvexHull(piece));
        }
    }

    private void appendFace(
        Solid solid, boolean inward, ElementGeometry element, int index, List<MoldingQuad> surface, List<FaceUv> mapping, boolean textured
    ) {
        var face = solid.faces.get(index);
        var normal = inward ? face.normal().scale(-1) : face.normal();
        List<List<MoldingVec3>> parts = List.of(face.vertices());
        if (inward) {
            // 内壁必须有实体衬底。与外壳齐平和伸出外壳的部分均不输出。
            List<List<MoldingVec3>> walls = new ArrayList<>();
            for (var body : this.solids.values()) {
                if (this.removed.contains(body.id) || !body.touches(solid)) {
                    continue;
                }
                var rest = new ArrayList<List<MoldingVec3>>();
                for (var part : parts) {
                    this.visit(part.size());
                    var inside = body.split(part, normal, rest, true, false);
                    if (rest.size() + walls.size() > MoldedPlasticSurfaceAdapter.MAX_SURFACES) {
                        throw new BakeLimitException("Too many cut fragments");
                    }
                    if (!inside.isEmpty()) {
                        walls.add(inside);
                    }
                }
                parts = rest;
            }
            parts = walls;
        }
        boolean earlier = true;
        for (var other : this.solids.values()) {
            if (other == solid) {
                earlier = false;
                continue;
            }
            boolean cutter = this.removed.contains(other.id);
            if ((inward && !cutter) || !solid.touches(other) || parts.isEmpty()) {
                continue;
            }
            var next = new ArrayList<List<MoldingVec3>>();
            for (var part : parts) {
                this.visit(part.size());
                // 同向重叠的面只保留第一份，相向贴合的内面同时移除。
                boolean removeSame = cutter || earlier;
                boolean removeOpposite = !inward || earlier;
                other.split(part, normal, next, removeSame, removeOpposite);
                if (next.size() > MoldedPlasticSurfaceAdapter.MAX_SURFACES) {
                    throw new BakeLimitException("Too many cut fragments");
                }
            }
            parts = next;
        }
        for (var part : parts) {
            int start = surface.size();
            MoldingModelBaker.addPolygonSurfaces(surface, new FacePolygon(part, normal), false);
            // 裁切可能让侧壁从竖边开始，贴图宽度取第一条边，先把矩形的横边转到首位再投影印花。
            if (part.size() == 4 && Math.abs(normal.y()) < EPSILON) {
                var quad = surface.get(start);
                var edge = quad.second().subtract(quad.first());
                if (Math.abs(edge.x()) < EPSILON && Math.abs(edge.z()) < EPSILON
                    && Math.abs(quad.second().y() - quad.third().y()) < EPSILON
                    && quad.third().subtract(quad.fourth()).subtract(edge).lengthSquared() < EPSILON * EPSILON) {
                    surface.set(start, new MoldingQuad(quad.second(), quad.third(), quad.fourth(), quad.first(), quad.normal(), false));
                }
            }
            if (surface.size() > MoldedPlasticSurfaceAdapter.MAX_SURFACES) {
                throw new BakeLimitException("Too many cut surfaces");
            }
            if (textured) {
                var uv = element.source().faces().get(index);
                if (MoldingModelBaker.hasNegativeOrientation(element.vertices())) {
                    uv = uv.reversed();
                }
                for (int i = start; i < surface.size(); i++) {
                    mapping.add(project(uv, face.vertices(), surface.get(i)));
                }
            }
        }
    }

    private void visit(int size) {
        this.visits -= size;
        if (this.visits < 0) {
            throw new BakeLimitException("Cut processing budget exceeded");
        }
    }

    private static FaceUv project(FaceUv source, List<MoldingVec3> vertices, MoldingQuad quad) {
        if (source.texture() < 0) {
            return source;
        }
        if (quad.first().equals(vertices.getFirst()) && quad.second().equals(vertices.get(1))
            && quad.third().equals(vertices.get(2)) && quad.fourth().equals(vertices.getLast())) {
            return source;
        }
        var origin = vertices.getFirst();
        var x = vertices.get(1).subtract(origin);
        var y = vertices.getLast().subtract(origin);
        var normal = x.cross(y);
        var u = y.cross(normal).scale(1 / normal.lengthSquared());
        var v = normal.cross(x).scale(1 / normal.lengthSquared());
        var a = quad.first().subtract(origin);
        var b = quad.second().subtract(origin);
        var c = quad.third().subtract(origin);
        var d = quad.fourth().subtract(origin);
        var corners = new FaceUv.CutCorners(
            source.u((float) b.dot(u), (float) b.dot(v)), source.v((float) b.dot(u), (float) b.dot(v)),
            source.u((float) d.dot(u), (float) d.dot(v)), source.v((float) d.dot(u), (float) d.dot(v))
        );
        return new FaceUv(source.texture(), source.u((float) a.dot(u), (float) a.dot(v)), source.v((float) a.dot(u), (float) a.dot(v)),
            source.u((float) c.dot(u), (float) c.dot(v)), source.v((float) c.dot(u), (float) c.dot(v)), 0, corners);
    }

    private static final class Solid {
        private final UUID id;
        private final List<FacePolygon> faces;
        private final MoldingVec3 min;
        private final MoldingVec3 max;

        Solid(ElementGeometry element, List<FacePolygon> faces) {
            this.id = element.source().id();
            this.faces = faces;
            this.min = element.vertices().stream().reduce(MoldingVec3::min).orElseThrow();
            this.max = element.vertices().stream().reduce(MoldingVec3::max).orElseThrow();
        }

        boolean touches(Solid other) {
            var span = this.max.min(other.max).subtract(this.min.max(other.min));
            return span.x() >= -EPSILON && span.y() >= -EPSILON && span.z() >= -EPSILON;
        }

        boolean intersects(Solid other) {
            var span = this.max.min(other.max).subtract(this.min.max(other.min));
            if (span.x() <= EPSILON || span.y() <= EPSILON || span.z() <= EPSILON) {
                return false;
            }
            var inside = this.faces;
            for (var plane : other.faces) {
                inside = clip(inside, plane.vertices().getFirst(), plane.normal());
                if (inside.isEmpty()) {
                    return false;
                }
            }
            return MoldingModelBaker.hasPositiveVolume(inside);
        }

        List<MoldingVec3> split(
            List<MoldingVec3> polygon, MoldingVec3 normal, List<List<MoldingVec3>> outside, boolean same, boolean opposite
        ) {
            var inside = polygon;
            int start = outside.size();
            for (var plane : this.faces) {
                var origin = plane.vertices().getFirst();
                double low = Double.POSITIVE_INFINITY;
                double high = Double.NEGATIVE_INFINITY;
                for (var point : inside) {
                    double distance = point.subtract(origin).dot(plane.normal());
                    low = Math.min(low, distance);
                    high = Math.max(high, distance);
                }
                if (low >= -EPSILON && (high > EPSILON || !(normal.dot(plane.normal()) > 0 ? same : opposite))) {
                    outside.subList(start, outside.size()).clear();
                    outside.add(polygon);
                    return List.of();
                }
                if (high > EPSILON) {
                    var part = MoldingModelBaker.clipPolygonByPlane(inside, origin, plane.normal().scale(-1));
                    if (part.size() >= 3 && MoldingModelBaker.polygonAreaSquared(part) > EPSILON * EPSILON) {
                        outside.add(part);
                    }
                    inside = MoldingModelBaker.clipPolygonByPlane(inside, origin, plane.normal());
                    if (inside.size() < 3) {
                        outside.subList(start, outside.size()).clear();
                        outside.add(polygon);
                        return List.of();
                    }
                }
            }
            return inside;
        }

        void subtract(List<FacePolygon> piece, List<List<FacePolygon>> result) {
            var inside = piece;
            int start = result.size();
            for (var plane : this.faces) {
                var origin = plane.vertices().getFirst();
                var outside = clip(inside, origin, plane.normal().scale(-1));
                inside = clip(inside, origin, plane.normal());
                if (inside.isEmpty()) {
                    result.subList(start, result.size()).clear();
                    result.add(piece);
                    return;
                }
                if (!outside.isEmpty()) {
                    result.add(outside);
                }
            }
        }
    }

    private static List<FacePolygon> clip(List<FacePolygon> faces, MoldingVec3 origin, MoldingVec3 normal) {
        double low = Double.POSITIVE_INFINITY;
        double high = Double.NEGATIVE_INFINITY;
        for (var face : faces) {
            for (var point : face.vertices()) {
                double d = point.subtract(origin).dot(normal);
                low = Math.min(low, d);
                high = Math.max(high, d);
            }
        }
        if (high <= EPSILON) {
            return faces;
        }
        if (low >= -EPSILON) {
            return List.of();
        }
        List<FacePolygon> result = new ArrayList<>();
        List<MoldingVec3> cap = new ArrayList<>();
        for (var face : faces) {
            var part = MoldingModelBaker.clipPolygonByPlane(face.vertices(), origin, normal);
            if (part.size() < 3 || MoldingModelBaker.polygonAreaSquared(part) <= EPSILON * EPSILON) {
                continue;
            }
            result.add(new FacePolygon(part, face.normal()));
            for (var point : part) {
                if (Math.abs(point.subtract(origin).dot(normal)) <= EPSILON) {
                    MoldingModelBaker.addDistinct(cap, point);
                }
            }
        }
        if (cap.size() < 3 || result.size() < 3) {
            return List.of();
        }
        var center = cap.stream().reduce(MoldingVec3.ZERO, MoldingVec3::add).scale(1d / cap.size());
        var u = cap.getFirst().subtract(center);
        var v = normal.cross(u);
        cap.sort(Comparator.comparingDouble(point -> Math.atan2(point.subtract(center).dot(v), point.subtract(center).dot(u))));
        result.add(new FacePolygon(cap, normal));
        return result;
    }
}
