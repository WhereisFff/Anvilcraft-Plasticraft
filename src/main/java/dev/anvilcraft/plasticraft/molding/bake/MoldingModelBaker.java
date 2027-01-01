package dev.anvilcraft.plasticraft.molding.bake;

import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.FaceUv;
import dev.anvilcraft.plasticraft.molding.model.MoldingElement;
import dev.anvilcraft.plasticraft.molding.model.MoldingGroup;
import dev.anvilcraft.plasticraft.molding.model.MoldingTransform;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticSurfaceAdapter;
import dev.anvilcraft.plasticraft.molding.product.MoldedPrint;
import dev.anvilcraft.plasticraft.molding.type.MoldingBottleCap;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Stream;

/** 将精确源元素确定性地烘焙到 1 px 制造网格。 */
public final class MoldingModelBaker {
    public static final int BAKE_VERSION = 1;
    public static final int MAX_COLLISION_BOXES = 4096;
    private static final int BAKED_CACHE_LIMIT = 128;
    private static final long MAX_BAKED_CACHE_BYTES = 64L * 1024 * 1024;
    static final int MAX_WORKSPACE_CELLS = 8 * 1024 * 1024;
    static final int MAX_CELL_VISITS = 4 * MAX_WORKSPACE_CELLS;
    static final int MAX_BARRIER_FACES = 1024 * 1024;
    private static final int MAX_BAKED_QUADS = 128 * 1024;
    private static final int MANUFACTURED_CACHE_LIMIT = 256;
    private static final long MAX_MANUFACTURED_CACHE_BYTES = 64L * 1024 * 1024;
    private static final double EPSILON = 1.0E-7D;
    private static final double VOLUME_EPSILON = 1.0E-10D;
    private static final int[][] CUBE_FACES = {
        {0, 4, 6, 2}, {1, 3, 7, 5},
        {0, 1, 5, 4}, {2, 6, 7, 3},
        {0, 2, 3, 1}, {4, 5, 7, 6}
    };
    private static final MoldingFaceDirection[] DIRECTIONS = MoldingFaceDirection.values();
    private static final Map<EditableMoldingModel, ModelKey> MODEL_KEYS = new IdentityHashMap<>();
    private static final Deque<EditableMoldingModel> BAKED_IDENTITY_ORDER = new ArrayDeque<>();
    private static final Map<ModelKey, BakedMoldingModel> BAKED_CACHE = new LinkedHashMap<>(BAKED_CACHE_LIMIT, 0.75f, true);
    private static final LinkedHashMap<ManufacturedKey, ManufacturedMoldingGeometry> MANUFACTURED_CACHE =
        new LinkedHashMap<>(MANUFACTURED_CACHE_LIMIT, 0.75f, true);
    private static long bakedCacheBytes;
    private static long manufacturedCacheBytes;

    private MoldingModelBaker() {
    }

    public static BakedMoldingModel bake(EditableMoldingModel model) {
        ModelKey key;
        synchronized (BAKED_CACHE) {
            key = MODEL_KEYS.get(model);
            if (key == null) {
                key = new ModelKey(model, MoldingModelHasher.hash(model, BAKE_VERSION));
                if (MODEL_KEYS.size() >= BAKED_CACHE_LIMIT) {
                    MODEL_KEYS.remove(BAKED_IDENTITY_ORDER.removeFirst());
                }
                MODEL_KEYS.put(model, key);
                BAKED_IDENTITY_ORDER.addLast(model);
            }
            BakedMoldingModel cached = BAKED_CACHE.get(key);
            if (cached != null) {
                return cached;
            }
        }
        BakedMoldingModel baked;
        try {
            baked = bakeUncached(model, key.hash());
        } catch (BakeLimitException exception) {
            // 存档中的原始草稿仍可编辑，空分析会阻止机器为超预算模型开工。
            baked = BakedMoldingModel.empty(key.hash(), true);
        }
        synchronized (BAKED_CACHE) {
            BakedMoldingModel cached = BAKED_CACHE.get(key);
            if (cached != null) {
                return cached;
            }
            long bytes = baked.estimatedBytes() + key.sourceBytes();
            if (bytes <= MAX_BAKED_CACHE_BYTES) {
                while (BAKED_CACHE.size() >= BAKED_CACHE_LIMIT || bakedCacheBytes + bytes > MAX_BAKED_CACHE_BYTES) {
                    var iterator = BAKED_CACHE.entrySet().iterator();
                    var entry = iterator.next();
                    bakedCacheBytes -= entry.getValue().estimatedBytes() + entry.getKey().sourceBytes();
                    iterator.remove();
                }
                BAKED_CACHE.put(key, baked);
                bakedCacheBytes += bytes;
            }
        }
        return baked;
    }

    private static BakedMoldingModel bakeUncached(EditableMoldingModel model, String modelHash) {
        Map<UUID, MoldingGroup> groups = model.groupMap();
        BakeSpace space = spaceFor(model, groups);
        MoldingVolumeMask volume = new MoldingVolumeMask(space.sizeX(), space.sizeY(), space.sizeZ());
        Set<MoldingBarrierFace> barriers = new HashSet<>();
        List<MoldingQuad> zeroThicknessQuads = new ArrayList<>();
        List<MoldingVec3> modelVertices = new ArrayList<>();
        List<ElementGeometry> chuteWalls = new ArrayList<>();
        boolean chute = MoldingProductTypes.isChute(model.requestedType());
        boolean positive = false;
        boolean negative = false;

        for (MoldingElement element : model.elements()) {
            List<MoldingGroup> hierarchy = hierarchy(element, groups);
            if (!element.visible() || hierarchy.stream().anyMatch(group -> !group.visible())) continue;
            List<MoldingVec3> vertices = translatedVertices(element, hierarchy, space.offset());
            validateWorkspace(vertices, space);
            modelVertices.addAll(vertices);
            if (chute) {
                chuteWalls.add(new ElementGeometry(element, vertices));
            }
            if (element.hasVolume()) {
                boolean reversed = hasNegativeOrientation(vertices);
                positive |= !reversed;
                negative |= reversed;
                rasterizeCube(volume, element, hierarchy, vertices, space);
            } else {
                rasterizeZeroThicknessCube(barriers, zeroThicknessQuads, vertices, space);
            }
        }

        List<MoldingQuad> surface = createSurfaceMesh(volume);
        if (surface.size() + zeroThicknessQuads.size() > MAX_BAKED_QUADS) {
            throw new BakeLimitException("Molding mesh budget exceeded");
        }
        surface.addAll(zeroThicknessQuads);
        CollisionResult collision = createCollisionShape(volume);
        MoldingFunctionalAnalysis functionalAnalysis = MoldingShellAnalyzer.analyze(volume, barriers)
            .withSurfaceShapes(MoldingTrayShapeAnalyzer.analyze(volume, surface), MoldingBottleCap.fitsVertices(modelVertices));
        if (chute) {
            functionalAnalysis = MoldingChuteShapeAnalyzer.analyze(model, volume, barriers, functionalAnalysis, chuteWalls);
        }
        if (MoldingProductTypes.isAnvil(model.requestedType())) {
            functionalAnalysis = functionalAnalysis.withAnvilShape(MoldingAnvilShapeAnalyzer.analyze(model, volume));
        }
        boolean hasShape = !volume.isEmpty() || !barriers.isEmpty();
        int minimumMelt = hasShape ? Math.max((volume.volume() + 3) / 4, 250) : 0;
        int clayBalls = (volume.cellCount() - volume.volume() + 1023) / 1024;
        MoldingAnalysis analysis = new MoldingAnalysis(
            volume.volume(),
            barriers.size(),
            functionalAnalysis.cavityCount(),
            functionalAnalysis.cavityVolume(),
            surface.size(),
            collision.boxes().size(),
            collision.complexityExceeded(),
            minimumMelt,
            clayBalls
        );
        var baked = new BakedMoldingModel(
            BAKE_VERSION,
            volume,
            barriers,
            surface,
            collision.boxes(),
            functionalAnalysis,
            analysis,
            modelHash,
            false
        );
        if (positive && negative && manufacturedGeometry(model, baked, 1).surfaceMesh().isEmpty()) {
            return BakedMoldingModel.empty(modelHash, false);
        }
        return baked;
    }

    /** 构造仅供计量和分析使用的已支付体素掩码，不得把它用作制品表面或动态碰撞。 */
    public static MoldingVolumeMask createPaidVolumeMask(BakedMoldingModel baked, int maximumCells) {
        return baked.firstCells(maximumCells);
    }

    public static MoldingVolumeMask createPaidVolumeMask(
        MoldingVolumeMask source,
        int[] fillOrder,
        int maximumCells
    ) {
        if (maximumCells < 0) throw new IllegalArgumentException("Manufactured cell count must not be negative");
        int cellCount = Math.min(fillOrder.length, maximumCells);
        MoldingVolumeMask volume = new MoldingVolumeMask(source.sizeX(), source.sizeY(), source.sizeZ());
        for (int index = 0; index < cellCount; index++) {
            int cell = fillOrder[index];
            volume.set(source.xOf(cell), source.yOf(cell), source.zOf(cell));
        }
        return volume;
    }

    /** 生成旧式体素分析快照；实际制品改用按源 Cube 水平裁切的连续几何。 */
    public static ManufacturedMoldingShape manufacture(BakedMoldingModel baked, int maximumCells) {
        MoldingVolumeMask volume = createPaidVolumeMask(baked, maximumCells);
        int cellCount = volume.volume();

        List<MoldingQuad> allZeroThickness = baked.surfaceMesh().stream()
            .filter(MoldingQuad::doubleSided)
            .toList();
        List<MoldingQuad> selectedZeroThickness;
        if (cellCount == baked.analysis().volume()) {
            selectedZeroThickness = allZeroThickness;
        } else {
            selectedZeroThickness = allZeroThickness.stream()
                .filter(quad -> touchesFormedVolume(quad, volume))
                .toList();
        }
        return manufacture(volume, selectedZeroThickness);
    }

    /** 从持久化的实际形状重新建立派生网格与碰撞。 */
    public static ManufacturedMoldingShape manufacture(
        MoldingVolumeMask volume,
        List<MoldingQuad> zeroThicknessQuads
    ) {
        MoldingVolumeMask copiedVolume = volume.copy();
        List<MoldingQuad> copiedQuads = List.copyOf(zeroThicknessQuads);
        if (copiedQuads.stream().anyMatch(quad -> !quad.doubleSided())) {
            throw new IllegalArgumentException("Manufactured zero-thickness surfaces must be double-sided");
        }
        List<MoldingQuad> surface = createSurfaceMesh(copiedVolume);
        surface.addAll(copiedQuads);
        CollisionResult collision = createCollisionShape(copiedVolume);
        return new ManufacturedMoldingShape(
            copiedVolume,
            copiedQuads,
            surface,
            collision.boxes(),
            collision.complexityExceeded()
        );
    }

    /** 从持久化的零厚度表面恢复六邻接阻隔面，供内腔与液面算法共用。 */
    public static Set<MoldingBarrierFace> barrierFacesFromZeroThickness(
        List<MoldingQuad> zeroThicknessQuads
    ) {
        int sizeX = MoldingVolumeMask.SIZE;
        int sizeY = MoldingVolumeMask.SIZE;
        int sizeZ = MoldingVolumeMask.SIZE;
        for (MoldingQuad quad : zeroThicknessQuads) {
            for (MoldingVec3 point : List.of(quad.first(), quad.second(), quad.third(), quad.fourth())) {
                sizeX = Math.max(sizeX, (int) Math.ceil(point.x()));
                sizeY = Math.max(sizeY, (int) Math.ceil(point.y()));
                sizeZ = Math.max(sizeZ, (int) Math.ceil(point.z()));
            }
        }
        return barrierFacesFromZeroThickness(zeroThicknessQuads, sizeX, sizeY, sizeZ);
    }

    public static Set<MoldingBarrierFace> barrierFacesFromZeroThickness(
        List<MoldingQuad> zeroThicknessQuads,
        MoldingVolumeMask dimensions
    ) {
        return barrierFacesFromZeroThickness(
            zeroThicknessQuads,
            dimensions.sizeX(),
            dimensions.sizeY(),
            dimensions.sizeZ()
        );
    }

    private static Set<MoldingBarrierFace> barrierFacesFromZeroThickness(
        List<MoldingQuad> zeroThicknessQuads,
        int sizeX,
        int sizeY,
        int sizeZ
    ) {
        Set<MoldingBarrierFace> barriers = new HashSet<>();
        for (MoldingQuad quad : zeroThicknessQuads) {
            if (!quad.doubleSided()) {
                throw new IllegalArgumentException("Manufactured zero-thickness surfaces must be double-sided");
            }
            List<MoldingVec3> vertices = List.of(quad.first(), quad.second(), quad.third(), quad.fourth());
            Bounds bounds = Bounds.of(vertices);
            scanZeroThicknessAxis(barriers, vertices, bounds, MoldingFaceDirection.Axis.X, sizeX, sizeY, sizeZ);
            scanZeroThicknessAxis(barriers, vertices, bounds, MoldingFaceDirection.Axis.Y, sizeX, sizeY, sizeZ);
            scanZeroThicknessAxis(barriers, vertices, bounds, MoldingFaceDirection.Axis.Z, sizeX, sizeY, sizeZ);
        }
        return Set.copyOf(barriers);
    }

    private static boolean touchesFormedVolume(MoldingQuad quad, MoldingVolumeMask volume) {
        List<MoldingVec3> vertices = List.of(quad.first(), quad.second(), quad.third(), quad.fourth());
        Bounds bounds = Bounds.of(vertices);
        Set<MoldingBarrierFace> barriers = new HashSet<>();
        scanZeroThicknessAxis(
            barriers,
            vertices,
            bounds,
            MoldingFaceDirection.Axis.X,
            volume.sizeX(),
            volume.sizeY(),
            volume.sizeZ()
        );
        scanZeroThicknessAxis(
            barriers,
            vertices,
            bounds,
            MoldingFaceDirection.Axis.Y,
            volume.sizeX(),
            volume.sizeY(),
            volume.sizeZ()
        );
        scanZeroThicknessAxis(
            barriers,
            vertices,
            bounds,
            MoldingFaceDirection.Axis.Z,
            volume.sizeX(),
            volume.sizeY(),
            volume.sizeZ()
        );
        return barriers.stream().anyMatch(barrier -> hasFormedCellBeside(barrier, volume));
    }

    private static boolean hasFormedCellBeside(MoldingBarrierFace barrier, MoldingVolumeMask volume) {
        int plane = barrier.plane();
        int u = barrier.u();
        int v = barrier.v();
        return switch (barrier.axis()) {
            case X -> volume.get(plane - 1, u, v) || volume.get(plane, u, v);
            case Y -> volume.get(u, plane - 1, v) || volume.get(u, plane, v);
            case Z -> volume.get(u, v, plane - 1) || volume.get(u, v, plane);
        };
    }

    public static List<MoldingVec3> transformedVertices(
        EditableMoldingModel model,
        MoldingElement element
    ) {
        return transformedVertices(model.groupMap(), element);
    }

    /** 遍历同一份模型时复用分组索引，避免为每个元素复制全部分组。 */
    public static List<MoldingVec3> transformedVertices(
        Map<UUID, MoldingGroup> groups,
        MoldingElement element
    ) {
        return transformedVertices(element, hierarchy(element, groups));
    }

    public static MoldingVec3 transformedPoint(
        EditableMoldingModel model,
        MoldingElement element,
        MoldingVec3 point
    ) {
        return transformedPoint(model.groupMap(), element, point);
    }

    /** 批量编辑时复用分组索引，把局部坐标转换到建模空间。 */
    public static MoldingVec3 transformedPoint(
        Map<UUID, MoldingGroup> groups,
        MoldingElement element,
        MoldingVec3 point
    ) {
        return applyTransforms(point, element.transform(), hierarchy(element, groups));
    }

    public static MoldingVec3 inverseTransformedPoint(
        EditableMoldingModel model,
        MoldingElement element,
        MoldingVec3 point
    ) {
        return inverseTransformedPoint(model.groupMap(), element, point);
    }

    /** 批量编辑时复用分组索引，把建模空间坐标转换到元素局部空间。 */
    public static MoldingVec3 inverseTransformedPoint(
        Map<UUID, MoldingGroup> groups,
        MoldingElement element,
        MoldingVec3 point
    ) {
        return inverseTransforms(point, element.transform(), hierarchy(element, groups));
    }

    /** 逐个生成减材候选，避免为每个元素同时保留一份完整工作区位图。 */
    static Stream<MoldingVolumeMask> negativeVolumeMasks(EditableMoldingModel model) {
        return negativeMasksById(model, element -> true).map(Map.Entry::getValue);
    }

    static Stream<Map.Entry<UUID, MoldingVolumeMask>> negativeMasksById(
        EditableMoldingModel model, Predicate<MoldingElement> selected
    ) {
        Map<UUID, MoldingGroup> groups = model.groupMap();
        BakeSpace space = spaceFor(model, groups);
        return model.elements().stream().mapMulti((element, output) -> {
            if (!element.hasVolume() || !element.visible() || !selected.test(element)) {
                return;
            }
            List<MoldingGroup> hierarchy = hierarchy(element, groups);
            if (hierarchy.stream().anyMatch(group -> !group.visible())) {
                return;
            }
            List<MoldingVec3> vertices = translatedVertices(element, hierarchy, space.offset());
            if (!hasNegativeOrientation(vertices)) {
                return;
            }
            MoldingVolumeMask mask = new MoldingVolumeMask(space.sizeX(), space.sizeY(), space.sizeZ());
            rasterizeCube(mask, element, hierarchy, vertices, space);
            if (!mask.isEmpty()) {
                output.accept(Map.entry(element.id(), mask));
            }
        });
    }

    /** 计费体积仍按原始模型计算，打印路径和完整制品占用只保留切割后的实体。 */
    public static MoldingVolumeMask solidVolume(
        EditableMoldingModel model, MoldingVolumeMask volume, ManufacturedMoldingGeometry geometry
    ) {
        if (geometry.cuts().isEmpty()) {
            return volume;
        }
        var masks = negativeMasksById(model, element -> geometry.cuts().contains(element.id())).iterator();
        while (masks.hasNext()) {
            volume = volume.without(masks.next().getValue());
        }
        return volume;
    }

    /** 使用变换后各轴的有向体积，保证层级变换和编辑器镜像的绕序判定一致。 */
    public static boolean hasNegativeOrientation(List<MoldingVec3> vertices) {
        if (vertices.size() < 5) {
            return false;
        }
        return hasNegativeOrientation(vertices.get(0), vertices.get(1), vertices.get(2), vertices.get(4));
    }

    /** 负尺寸和任一级镜像都会翻转薄片的绕序，正反面的贴图仍以源模型的朝向为准。 */
    public static boolean mirroredSheet(MoldingElement element, Map<UUID, MoldingGroup> groups) {
        boolean mirrored = mirrored(element.to().subtract(element.from())) ^ mirrored(element.transform().scale());
        var parent = element.groupId();
        while (parent.isPresent()) {
            var group = groups.get(parent.orElseThrow());
            mirrored ^= mirrored(group.transform().scale());
            parent = group.parentId();
        }
        return mirrored;
    }

    private static boolean mirrored(MoldingVec3 size) {
        return (size.x() < 0) ^ (size.y() < 0) ^ (size.z() < 0);
    }

    private static boolean hasNegativeOrientation(MoldingVec3 origin, MoldingVec3 x, MoldingVec3 y, MoldingVec3 z) {
        return x.subtract(origin).cross(y.subtract(origin)).dot(z.subtract(origin)) < -EPSILON;
    }

    /** 保留每个可见源 Cube 的连续表面，完整成型制品不得显示制造体素的拟合轮廓。 */
    public static List<MoldingQuad> createExactSurfaceMesh(EditableMoldingModel model) {
        return createManufacturedGeometry(model, 1.0D).surfaceMesh();
    }

    /** 按熔体成型比例从模型底部向上水平裁切，并为每个被切开的源 Cube 生成平整封顶。 */
    public static ManufacturedMoldingGeometry createManufacturedGeometry(
        EditableMoldingModel model,
        double formedProportion
    ) {
        if (!Double.isFinite(formedProportion) || formedProportion < 0.0D || formedProportion > 1.0D) {
            throw new IllegalArgumentException("Manufactured proportion must be between zero and one");
        }
        BakedMoldingModel baked = bake(model);
        if (!baked.budgetExceeded()) {
            try {
                return manufacturedGeometry(model, baked, formedProportion);
            } catch (BakeLimitException exception) {
                // 欠料截面也可能超出凸体预算。预览保留空结果，成型舱在扣料前拒绝出件。
                return new ManufacturedMoldingGeometry(List.of(), List.of());
            }
        }
        return new ManufacturedMoldingGeometry(List.of(), List.of());
    }

    private static ManufacturedMoldingGeometry manufacturedGeometry(
        EditableMoldingModel model, BakedMoldingModel baked, double formedProportion
    ) {
        ManufacturedKey key = new ManufacturedKey(
            new ModelKey(model, baked.modelHash()),
            Double.doubleToLongBits(formedProportion)
        );
        synchronized (MANUFACTURED_CACHE) {
            ManufacturedMoldingGeometry cached = MANUFACTURED_CACHE.get(key);
            if (cached != null) return cached;
        }
        ManufacturedMoldingGeometry manufactured = createManufacturedGeometryUncached(model, baked, formedProportion);
        synchronized (MANUFACTURED_CACHE) {
            ManufacturedMoldingGeometry cached = MANUFACTURED_CACHE.get(key);
            if (cached != null) {
                return cached;
            }
            long bytes = manufacturedBytes(key, manufactured);
            if (bytes <= MAX_MANUFACTURED_CACHE_BYTES) {
                while (MANUFACTURED_CACHE.size() >= MANUFACTURED_CACHE_LIMIT
                    || manufacturedCacheBytes + bytes > MAX_MANUFACTURED_CACHE_BYTES) {
                    var eldest = MANUFACTURED_CACHE.pollFirstEntry();
                    manufacturedCacheBytes -= manufacturedBytes(eldest.getKey(), eldest.getValue());
                }
                MANUFACTURED_CACHE.put(key, manufactured);
                manufacturedCacheBytes += bytes;
            }
        }
        return manufactured;
    }

    /** 将中心采样掩码补齐为与源凸体存在正体积交集的全部像素格。 */
    public static MoldingVolumeMask createIntersectingVolumeMask(
        EditableMoldingModel model,
        MoldingVolumeMask sampledVolume
    ) {
        var geometry = createManufacturedGeometry(model, 1);
        MoldingVolumeMask result = solidVolume(model, sampledVolume.copy(), geometry);
        for (MoldingConvexHull hull : geometry.collisionHulls()) {
            MoldingPreparedHull prepared = MoldingPreparedHull.prepare(hull);
            List<FacePolygon> faces = extractFaces(hull);
            int minX = prepared.cellMinX(result.sizeX());
            int minY = prepared.cellMinY(result.sizeY());
            int minZ = prepared.cellMinZ(result.sizeZ());
            int maxX = prepared.cellMaxX(result.sizeX());
            int maxY = prepared.cellMaxY(result.sizeY());
            int maxZ = prepared.cellMaxZ(result.sizeZ());
            for (int y = minY; y <= maxY; y++) {
                for (int x = minX; x <= maxX; x++) {
                    for (int z = minZ; z <= maxZ; z++) {
                        if (result.get(x, y, z) || !prepared.mayOverlapCell(x, y, z)) continue;
                        if (hasPositiveVolume(clipFacesToBox(faces, x, y, z, x + 1.0D, y + 1.0D, z + 1.0D))) {
                            result.set(x, y, z);
                        }
                    }
                }
            }
        }
        return result;
    }

    /** 返回源凸体与一个 1 px 单元正体积相交后形成的闭合表面。 */
    public static List<MoldingQuad> clipConvexHullToCell(
        MoldingConvexHull hull,
        int x,
        int y,
        int z
    ) {
        return clipConvexHull(hull, x, y, z, x + 1.0D, y + 1.0D, z + 1.0D);
    }

    private static List<MoldingQuad> clipConvexHull(
        MoldingConvexHull hull,
        double minX,
        double minY,
        double minZ,
        double maxX,
        double maxY,
        double maxZ
    ) {
        if (maxX <= minX || maxY <= minY || maxZ <= minZ) return List.of();
        List<FacePolygon> clipped = clipConvexHullToBox(hull, minX, minY, minZ, maxX, maxY, maxZ);
        if (!hasPositiveVolume(clipped)) return List.of();
        List<MoldingQuad> surface = new ArrayList<>();
        for (FacePolygon face : clipped) addPolygonSurfaces(surface, face, false);
        return List.copyOf(surface);
    }

    public static boolean convexHullIntersectsCell(MoldingConvexHull hull, int x, int y, int z) {
        return hasPositiveVolume(clipConvexHullToBox(hull, x, y, z, x + 1.0D, y + 1.0D, z + 1.0D));
    }

    public static List<MoldingVec3> clipPolygonToCell(List<MoldingVec3> polygon, int x, int y, int z) {
        if (polygon.size() < 3) return List.of();
        List<MoldingVec3> ignored = new ArrayList<>();
        List<MoldingVec3> clipped = clipPolygon(polygon, 0, x, true, ignored);
        ignored.clear();
        clipped = clipPolygon(clipped, 0, x + 1.0D, false, ignored);
        ignored.clear();
        clipped = clipPolygon(clipped, 1, y, true, ignored);
        ignored.clear();
        clipped = clipPolygon(clipped, 1, y + 1.0D, false, ignored);
        ignored.clear();
        clipped = clipPolygon(clipped, 2, z, true, ignored);
        ignored.clear();
        clipped = clipPolygon(clipped, 2, z + 1.0D, false, ignored);
        return clipped.size() >= 3 ? List.copyOf(clipped) : List.of();
    }

    /** 将多边形裁到凸体内侧；面法线指向外侧。 */
    public static List<MoldingVec3> clipPolygonToConvexHull(List<MoldingVec3> polygon, MoldingConvexHull hull) {
        if (polygon.size() < 3) return List.of();
        List<MoldingVec3> vertices = hull.vertices();
        List<MoldingVec3> clipped = List.copyOf(polygon);
        for (MoldingConvexFace face : hull.faces()) {
            MoldingVec3 origin = vertices.get(face.vertices().getFirst());
            clipped = clipPolygonByPlane(clipped, origin, face.normal());
            if (clipped.size() < 3) return List.of();
        }
        return clipped;
    }

    static List<MoldingVec3> clipPolygonByPlane(
        List<MoldingVec3> input,
        MoldingVec3 origin,
        MoldingVec3 outwardNormal
    ) {
        if (input.size() < 2) return List.of();
        List<MoldingVec3> output = new ArrayList<>(input.size() + 2);
        MoldingVec3 previous = input.getLast();
        double previousDot = previous.subtract(origin).dot(outwardNormal);
        boolean previousInside = previousDot <= EPSILON;
        for (MoldingVec3 current : input) {
            double currentDot = current.subtract(origin).dot(outwardNormal);
            boolean currentInside = currentDot <= EPSILON;
            if (currentInside != previousInside && Math.abs(currentDot - previousDot) > EPSILON) {
                double amount = Math.clamp(-previousDot / (currentDot - previousDot), 0.0D, 1.0D);
                addDistinct(output, previous.add(current.subtract(previous).scale(amount)));
            }
            if (currentInside) addDistinct(output, current);
            previous = current;
            previousDot = currentDot;
            previousInside = currentInside;
        }
        if (output.size() > 1 && samePoint(output.getFirst(), output.getLast())) output.removeLast();
        return output.size() >= 3 ? List.copyOf(output) : List.of();
    }

    private static List<FacePolygon> extractFaces(MoldingConvexHull hull) {
        List<MoldingVec3> vertices = hull.vertices();
        List<FacePolygon> faces = new ArrayList<>(hull.faces().size());
        for (MoldingConvexFace face : hull.faces()) {
            List<MoldingVec3> polygon = new ArrayList<>(face.vertices().size());
            for (int index : face.vertices()) {
                polygon.add(vertices.get(index));
            }
            faces.add(new FacePolygon(polygon, face.normal()));
        }
        return faces;
    }

    /** 弹性内芯按凸体逐块收缩，需要保留每个凸体的全部封口。 */
    public static List<MoldingQuad> hullSurfaces(List<MoldingConvexHull> hulls) {
        var result = new ArrayList<MoldingQuad>();
        for (var hull : hulls) {
            for (var face : extractFaces(hull)) {
                addPolygonSurfaces(result, face, false);
            }
        }
        return List.copyOf(result);
    }

    private static List<FacePolygon> clipFacesToBox(
        List<FacePolygon> faces,
        double minX,
        double minY,
        double minZ,
        double maxX,
        double maxY,
        double maxZ
    ) {
        List<FacePolygon> clipped = faces;
        clipped = clipPolyhedron(clipped, 0, minX, true);
        clipped = clipPolyhedron(clipped, 0, maxX, false);
        clipped = clipPolyhedron(clipped, 1, minY, true);
        clipped = clipPolyhedron(clipped, 1, maxY, false);
        clipped = clipPolyhedron(clipped, 2, minZ, true);
        return clipPolyhedron(clipped, 2, maxZ, false);
    }

    private static List<FacePolygon> clipConvexHullToBox(
        MoldingConvexHull hull,
        double minX,
        double minY,
        double minZ,
        double maxX,
        double maxY,
        double maxZ
    ) {
        MoldingConvexHull.Bounds bounds = hull.bounds();
        if (bounds.maximum().x() <= minX + EPSILON || bounds.minimum().x() >= maxX - EPSILON
            || bounds.maximum().y() <= minY + EPSILON || bounds.minimum().y() >= maxY - EPSILON
            || bounds.maximum().z() <= minZ + EPSILON || bounds.minimum().z() >= maxZ - EPSILON) {
            return List.of();
        }
        return clipFacesToBox(extractFaces(hull), minX, minY, minZ, maxX, maxY, maxZ);
    }

    private static List<FacePolygon> clipPolyhedron(
        List<FacePolygon> input,
        int axis,
        double boundary,
        boolean keepGreater
    ) {
        if (input.isEmpty()) return List.of();
        List<FacePolygon> output = new ArrayList<>(input.size() + 1);
        List<MoldingVec3> capVertices = new ArrayList<>();
        for (FacePolygon face : input) {
            List<MoldingVec3> clipped = clipPolygon(face.vertices(), axis, boundary, keepGreater, capVertices);
            if (clipped.size() >= 3 && polygonAreaSquared(clipped) > EPSILON * EPSILON) {
                output.add(new FacePolygon(clipped, face.normal()));
            }
        }
        capVertices = removeCollinearVertices(capVertices);
        if (capVertices.size() >= 3) {
            MoldingVec3 normal = axisVector(axis, keepGreater ? -1.0D : 1.0D);
            List<MoldingVec3> cap = orientCap(capVertices, axis, normal);
            if (polygonAreaSquared(cap) > EPSILON * EPSILON) output.add(new FacePolygon(cap, normal));
        }
        return List.copyOf(output);
    }

    private static List<MoldingVec3> clipPolygon(
        List<MoldingVec3> input,
        int axis,
        double boundary,
        boolean keepGreater,
        List<MoldingVec3> capVertices
    ) {
        if (input.size() < 2) return List.of();
        List<MoldingVec3> output = new ArrayList<>(input.size() + 2);
        MoldingVec3 previous = input.getLast();
        double previousCoordinate = coordinate(previous, axis);
        boolean previousInside = inside(previousCoordinate, boundary, keepGreater);
        for (MoldingVec3 current : input) {
            double currentCoordinate = coordinate(current, axis);
            boolean currentInside = inside(currentCoordinate, boundary, keepGreater);
            if (currentInside != previousInside) {
                double amount = Math.clamp(
                    (boundary - previousCoordinate) / (currentCoordinate - previousCoordinate),
                    0.0D,
                    1.0D
                );
                MoldingVec3 intersection = previous.add(current.subtract(previous).scale(amount));
                addDistinct(output, intersection);
                addDistinct(capVertices, intersection);
            }
            if (currentInside) addDistinct(output, current);
            previous = current;
            previousCoordinate = currentCoordinate;
            previousInside = currentInside;
        }
        if (output.size() > 1 && samePoint(output.getFirst(), output.getLast())) output.removeLast();
        return List.copyOf(output);
    }

    private static List<MoldingVec3> orientCap(
        List<MoldingVec3> vertices,
        int axis,
        MoldingVec3 normal
    ) {
        MoldingVec3 center = MoldingVec3.ZERO;
        for (MoldingVec3 vertex : vertices) center = center.add(vertex);
        center = center.scale(1.0D / vertices.size());
        MoldingVec3 capCenter = center;
        int firstTransverse = axis == 0 ? 1 : 0;
        int secondTransverse = axis == 2 ? 1 : 2;
        List<MoldingVec3> result = new ArrayList<>(vertices);
        result.sort(Comparator.comparingDouble(vertex -> Math.atan2(
            coordinate(vertex, secondTransverse) - coordinate(capCenter, secondTransverse),
            coordinate(vertex, firstTransverse) - coordinate(capCenter, firstTransverse)
        )));
        MoldingVec3 measured = unitNormal(result.get(0), result.get(1), result.get(2));
        if (measured.dot(normal) < 0.0D) Collections.reverse(result);
        return List.copyOf(result);
    }

    private static List<MoldingVec3> removeCollinearVertices(List<MoldingVec3> vertices) {
        List<MoldingVec3> unique = new ArrayList<>();
        for (MoldingVec3 vertex : vertices) addDistinct(unique, vertex);
        if (unique.size() < 3) return List.copyOf(unique);
        MoldingVec3 center = MoldingVec3.ZERO;
        for (MoldingVec3 vertex : unique) center = center.add(vertex);
        center = center.scale(1.0D / unique.size());
        Bounds bounds = Bounds.of(unique);
        MoldingVec3 extent = bounds.max().subtract(bounds.min());
        int axis = extent.x() <= EPSILON ? 0 : extent.y() <= EPSILON ? 1 : 2;
        List<MoldingVec3> sorted = orientUnorientedPolygon(unique, center, axis);
        List<MoldingVec3> result = new ArrayList<>(sorted.size());
        for (int index = 0; index < sorted.size(); index++) {
            MoldingVec3 vertex = sorted.get(index);
            MoldingVec3 previous = sorted.get(Math.floorMod(index - 1, sorted.size()));
            MoldingVec3 next = sorted.get((index + 1) % sorted.size());
            if (vertex.subtract(previous).cross(next.subtract(vertex)).lengthSquared() > EPSILON * EPSILON) {
                result.add(vertex);
            }
        }
        return List.copyOf(result);
    }

    private static List<MoldingVec3> orientUnorientedPolygon(
        List<MoldingVec3> vertices,
        MoldingVec3 center,
        int axis
    ) {
        int firstTransverse = axis == 0 ? 1 : 0;
        int secondTransverse = axis == 2 ? 1 : 2;
        return vertices.stream().sorted(Comparator.comparingDouble(vertex -> Math.atan2(
            coordinate(vertex, secondTransverse) - coordinate(center, secondTransverse),
            coordinate(vertex, firstTransverse) - coordinate(center, firstTransverse)
        ))).toList();
    }

    static boolean hasPositiveVolume(List<FacePolygon> faces) {
        double volumeTimesSix = 0.0D;
        for (FacePolygon face : faces) {
            MoldingVec3 first = face.vertices().getFirst();
            for (int index = 1; index + 1 < face.vertices().size(); index++) {
                volumeTimesSix += first.dot(
                    face.vertices().get(index).cross(face.vertices().get(index + 1))
                );
            }
        }
        return Math.abs(volumeTimesSix) > VOLUME_EPSILON * 6.0D;
    }

    static double polygonAreaSquared(List<MoldingVec3> vertices) {
        MoldingVec3 area = MoldingVec3.ZERO;
        MoldingVec3 first = vertices.getFirst();
        for (int index = 1; index + 1 < vertices.size(); index++) {
            area = area.add(vertices.get(index).subtract(first).cross(vertices.get(index + 1).subtract(first)));
        }
        return area.lengthSquared();
    }

    private static boolean inside(double coordinate, double boundary, boolean keepGreater) {
        return keepGreater ? coordinate >= boundary - EPSILON : coordinate <= boundary + EPSILON;
    }

    private static double coordinate(MoldingVec3 point, int axis) {
        return switch (axis) {
            case 0 -> point.x();
            case 1 -> point.y();
            case 2 -> point.z();
            default -> throw new IllegalArgumentException("Unknown molding axis " + axis);
        };
    }

    private static MoldingVec3 axisVector(int axis, double direction) {
        return switch (axis) {
            case 0 -> new MoldingVec3(direction, 0.0D, 0.0D);
            case 1 -> new MoldingVec3(0.0D, direction, 0.0D);
            case 2 -> new MoldingVec3(0.0D, 0.0D, direction);
            default -> throw new IllegalArgumentException("Unknown molding axis " + axis);
        };
    }

    private static ManufacturedMoldingGeometry createManufacturedGeometryUncached(
        EditableMoldingModel model,
        BakedMoldingModel baked,
        double formedProportion
    ) {
        Map<UUID, MoldingGroup> groups = model.groupMap();
        BakeSpace space = spaceFor(model, groups);
        List<ElementGeometry> elements = new ArrayList<>();
        double minimumY = Double.POSITIVE_INFINITY;
        for (MoldingElement element : model.elements()) {
            List<MoldingGroup> hierarchy = hierarchy(element, groups);
            if (!element.visible() || hierarchy.stream().anyMatch(group -> !group.visible())) continue;
            List<MoldingVec3> vertices = translatedVertices(element, hierarchy, space.offset());
            validateWorkspace(vertices, space);
            elements.add(new ElementGeometry(element, vertices));
            if (element.hasVolume()) {
                for (MoldingVec3 vertex : vertices) {
                    minimumY = Math.min(minimumY, vertex.y());
                }
            }
        }
        if (elements.isEmpty()) {
            return new ManufacturedMoldingGeometry(List.of(), List.of());
        }

        double cutY = formedProportion >= 1 || baked.analysis().volume() == 0
            ? space.sizeY()
            : baked.cutHeight(baked.analysis().volume() * formedProportion, minimumY);
        List<MoldingQuad> surface = new ArrayList<>();
        List<MoldingConvexHull> hulls = new ArrayList<>();
        var cuts = MoldingCuts.resolve(model, baked, elements, cutY);
        boolean mapFaces = formedProportion == 1 && !model.textures().isEmpty();
        List<FaceUv> printFaces = new ArrayList<>();
        for (ElementGeometry element : elements) {
            var source = element.source();
            if (source.hasVolume()) {
                if (cuts != null) {
                    cuts.append(element, surface, hulls, printFaces, mapFaces);
                    continue;
                }
                List<FacePolygon> faces = clipCube(element.vertices(), cutY);
                if (faces.isEmpty()) {
                    continue;
                }
                for (int i = 0; i < faces.size(); i++) {
                    FacePolygon face = faces.get(i);
                    addPolygonSurfaces(surface, face, false);
                    if (mapFaces) {
                        // 负尺寸或镜像后的凸体可能反转顶点绕序，UV 必须跟着同一个角点。
                        FaceUv uv = source.faces().get(i);
                        var first = element.vertices().get(CUBE_FACES[i][0]);
                        printFaces.add(face.vertices().getFirst().equals(first) ? uv : uv.reversed());
                    }
                }
                hulls.add(createConvexHull(faces));
            } else {
                MoldingVec3 normal = unitNormal(
                    element.vertices().get(0),
                    element.vertices().get(1),
                    element.vertices().get(2)
                );
                List<MoldingVec3> clipped = clipBelow(element.vertices(), cutY);
                if (clipped.size() >= 3) {
                    addPolygonSurfaces(surface, new FacePolygon(clipped, normal), true);
                    if (mapFaces) {
                        boolean mirrored = mirroredSheet(source, groups);
                        printFaces.add(source.faces().sheet(source, false, mirrored));
                        printFaces.add(source.faces().sheet(source, true, mirrored));
                    }
                }
            }
        }
        if (printFaces.stream().noneMatch(face -> face.texture() >= 0)) {
            printFaces = List.of();
        }
        if (surface.size() > MoldedPlasticSurfaceAdapter.MAX_SURFACES || printFaces.size() > MoldedPrint.MAX_FACES) {
            throw new BakeLimitException("Too many manufactured faces");
        }
        return new ManufacturedMoldingGeometry(surface, hulls, printFaces, cuts == null ? Set.of() : cuts.removed());
    }

    private static long manufacturedBytes(ManufacturedKey key, ManufacturedMoldingGeometry geometry) {
        // 缓存键持有源模型，欠料裁切后即使几何很小，也要计入被保留的元素和分组。
        return 1024L + key.model().sourceBytes()
            + 320L * geometry.surfaceMesh().size() + 2048L * geometry.collisionHulls().size();
    }

    // 磁盘哈希会把坐标舍入到百万分之一，边界判定仍需比较模型原始坐标。
    private record ModelKey(EditableMoldingModel model, String hash) {
        private long sourceBytes() {
            return 512L * (this.model.elements().size() + this.model.groups().size()) + this.model.textures().byteSize()
                + (this.model.textures().isEmpty() ? 0 : 320L * this.model.elements().size());
        }

        @Override
        public int hashCode() {
            return this.hash.hashCode();
        }
    }

    private record ManufacturedKey(ModelKey model, long formedProportionBits) {
    }

    static List<FacePolygon> orientedCubeFaces(List<MoldingVec3> vertices) {
        MoldingVec3 center = MoldingVec3.ZERO;
        for (MoldingVec3 vertex : vertices) center = center.add(vertex);
        center = center.scale(1.0D / vertices.size());
        List<FacePolygon> faces = new ArrayList<>(CUBE_FACES.length);
        for (int[] face : CUBE_FACES) {
            MoldingVec3 first = vertices.get(face[0]);
            MoldingVec3 second = vertices.get(face[1]);
            MoldingVec3 third = vertices.get(face[2]);
            MoldingVec3 fourth = vertices.get(face[3]);
            MoldingVec3 normal = unitNormal(first, second, third);
            MoldingVec3 faceCenter = first.add(second).add(third).add(fourth).scale(0.25D);
            if (normal.dot(faceCenter.subtract(center)) < 0.0D) {
                MoldingVec3 swap = first;
                first = fourth;
                fourth = swap;
                swap = second;
                second = third;
                third = swap;
                normal = normal.scale(-1.0D);
            }
            faces.add(new FacePolygon(List.of(first, second, third, fourth), normal));
        }
        return faces;
    }

    static List<FacePolygon> clipCube(List<MoldingVec3> vertices, double cutY) {
        Bounds bounds = Bounds.of(vertices);
        if (cutY <= bounds.min().y() + EPSILON) return List.of();
        List<FacePolygon> original = orientedCubeFaces(vertices);
        if (cutY >= bounds.max().y() - EPSILON) return original;

        List<FacePolygon> clippedFaces = new ArrayList<>(7);
        List<MoldingVec3> capVertices = new ArrayList<>(6);
        for (FacePolygon face : original) {
            List<MoldingVec3> clipped = clipBelow(face.vertices(), cutY);
            if (clipped.size() < 3) continue;
            clippedFaces.add(new FacePolygon(clipped, face.normal()));
            for (MoldingVec3 vertex : clipped) {
                if (Math.abs(vertex.y() - cutY) <= EPSILON) addDistinct(capVertices, vertex);
            }
        }
        if (capVertices.size() >= 3) {
            MoldingVec3 center = MoldingVec3.ZERO;
            for (MoldingVec3 vertex : capVertices) center = center.add(vertex);
            center = center.scale(1.0D / capVertices.size());
            MoldingVec3 capCenter = center;
            capVertices.sort(Comparator.comparingDouble((MoldingVec3 vertex) ->
                Math.atan2(vertex.z() - capCenter.z(), vertex.x() - capCenter.x())
            ).reversed());
            clippedFaces.add(new FacePolygon(capVertices, new MoldingVec3(0.0D, 1.0D, 0.0D)));
        }
        return List.copyOf(clippedFaces);
    }

    private static List<MoldingVec3> clipBelow(List<MoldingVec3> polygon, double cutY) {
        List<MoldingVec3> result = new ArrayList<>(polygon.size() + 1);
        MoldingVec3 previous = polygon.getLast();
        boolean previousInside = previous.y() <= cutY + EPSILON;
        for (MoldingVec3 current : polygon) {
            boolean currentInside = current.y() <= cutY + EPSILON;
            if (previousInside != currentInside) {
                double denominator = current.y() - previous.y();
                double progress = Math.clamp((cutY - previous.y()) / denominator, 0.0D, 1.0D);
                addDistinct(result, previous.add(current.subtract(previous).scale(progress)));
            }
            if (currentInside) addDistinct(result, current);
            previous = current;
            previousInside = currentInside;
        }
        if (result.size() > 1 && samePoint(result.getFirst(), result.getLast())) {
            result.removeLast();
        }
        return List.copyOf(result);
    }

    static void addPolygonSurfaces(
        List<MoldingQuad> output,
        FacePolygon polygon,
        boolean doubleSided
    ) {
        List<MoldingVec3> vertices = orientPolygon(polygon.vertices(), polygon.normal());
        if (vertices.size() == 4) {
            output.add(new MoldingQuad(
                vertices.get(0),
                vertices.get(1),
                vertices.get(2),
                vertices.get(3),
                polygon.normal(),
                doubleSided
            ));
            return;
        }
        for (int index = 1; index < vertices.size() - 1; index++) {
            MoldingVec3 first = vertices.getFirst();
            MoldingVec3 second = vertices.get(index);
            MoldingVec3 third = vertices.get(index + 1);
            output.add(new MoldingQuad(
                first,
                second,
                third,
                first.add(third).scale(0.5D),
                polygon.normal(),
                doubleSided
            ));
        }
    }

    private static List<MoldingVec3> orientPolygon(List<MoldingVec3> vertices, MoldingVec3 normal) {
        if (vertices.size() < 3) return vertices;
        MoldingVec3 cross = vertices.get(1).subtract(vertices.get(0))
            .cross(vertices.get(2).subtract(vertices.get(0)));
        if (cross.lengthSquared() <= EPSILON * EPSILON || cross.dot(normal) >= 0.0D) {
            return vertices;
        }
        List<MoldingVec3> reversed = new ArrayList<>(vertices);
        Collections.reverse(reversed);
        return reversed;
    }

    static MoldingConvexHull createConvexHull(List<FacePolygon> polygons) {
        List<MoldingVec3> vertices = new ArrayList<>(MoldingConvexHull.MAX_VERTICES);
        List<MoldingConvexFace> faces = new ArrayList<>(polygons.size());
        for (FacePolygon polygon : polygons) {
            List<Integer> indices = new ArrayList<>(polygon.vertices().size());
            for (MoldingVec3 vertex : polygon.vertices()) {
                int index = indexOf(vertices, vertex);
                if (index < 0) {
                    index = vertices.size();
                    vertices.add(vertex);
                }
                indices.add(index);
            }
            if (indices.size() > MoldingConvexFace.MAX_VERTICES || vertices.size() > MoldingConvexHull.MAX_VERTICES
                || faces.size() >= MoldingConvexHull.MAX_FACES) {
                throw new BakeLimitException("Cut exceeds convex hull budget");
            }
            faces.add(new MoldingConvexFace(indices, polygon.normal()));
        }
        return new MoldingConvexHull(vertices, faces);
    }

    private static int indexOf(List<MoldingVec3> vertices, MoldingVec3 target) {
        for (int index = 0; index < vertices.size(); index++) {
            if (samePoint(vertices.get(index), target)) return index;
        }
        return -1;
    }

    static void addDistinct(List<MoldingVec3> vertices, MoldingVec3 candidate) {
        if (vertices.stream().noneMatch(vertex -> samePoint(vertex, candidate))) vertices.add(candidate);
    }

    private static boolean samePoint(MoldingVec3 first, MoldingVec3 second) {
        return first.subtract(second).lengthSquared() <= EPSILON * EPSILON;
    }

    private static List<MoldingGroup> hierarchy(
        MoldingElement element,
        Map<UUID, MoldingGroup> groups
    ) {
        if (element.groupId().isEmpty()) {
            return List.of();
        }
        List<MoldingGroup> result = new ArrayList<>();
        MoldingGroup current = groups.get(element.groupId().orElseThrow());
        while (current != null) {
            if (result.size() >= groups.size()) {
                throw new IllegalArgumentException("Cyclic molding group hierarchy");
            }
            result.add(current);
            current = current.parentId().map(groups::get).orElse(null);
        }
        return result;
    }

    private static List<MoldingVec3> transformedVertices(
        MoldingElement element,
        List<MoldingGroup> hierarchy
    ) {
        List<MoldingVec3> vertices = new ArrayList<>();
        if (element.hasVolume()) {
            for (int corner = 0; corner < 8; corner++) {
                vertices.add(applyTransforms(
                    new MoldingVec3(
                        (corner & 1) == 0 ? element.from().x() : element.to().x(),
                        (corner & 2) == 0 ? element.from().y() : element.to().y(),
                        (corner & 4) == 0 ? element.from().z() : element.to().z()
                    ),
                    element.transform(),
                    hierarchy
                ));
            }
            return vertices;
        }

        MoldingVec3 from = element.from();
        MoldingVec3 to = element.to();
        if (from.x() == to.x()) {
            vertices.add(new MoldingVec3(from.x(), from.y(), from.z()));
            vertices.add(new MoldingVec3(from.x(), to.y(), from.z()));
            vertices.add(new MoldingVec3(from.x(), to.y(), to.z()));
            vertices.add(new MoldingVec3(from.x(), from.y(), to.z()));
        } else if (from.y() == to.y()) {
            vertices.add(new MoldingVec3(from.x(), from.y(), from.z()));
            vertices.add(new MoldingVec3(from.x(), from.y(), to.z()));
            vertices.add(new MoldingVec3(to.x(), from.y(), to.z()));
            vertices.add(new MoldingVec3(to.x(), from.y(), from.z()));
        } else {
            vertices.add(new MoldingVec3(from.x(), from.y(), from.z()));
            vertices.add(new MoldingVec3(to.x(), from.y(), from.z()));
            vertices.add(new MoldingVec3(to.x(), to.y(), from.z()));
            vertices.add(new MoldingVec3(from.x(), to.y(), from.z()));
        }
        return vertices.stream()
            .map(vertex -> applyTransforms(vertex, element.transform(), hierarchy))
            .toList();
    }

    private static List<MoldingVec3> translatedVertices(
        MoldingElement element,
        List<MoldingGroup> hierarchy,
        MoldingVec3 offset
    ) {
        return transformedVertices(element, hierarchy).stream().map(vertex -> translatedVertex(vertex, offset)).toList();
    }

    private static MoldingVec3 translatedVertex(MoldingVec3 vertex, MoldingVec3 offset) {
        return new MoldingVec3(
            snapPixel(vertex.x() + offset.x()),
            snapPixel(vertex.y() + offset.y()),
            snapPixel(vertex.z() + offset.z())
        );
    }

    private static double snapPixel(double coordinate) {
        double nearest = Math.rint(coordinate);
        if (Math.abs(coordinate) <= EPSILON) {
            return 0;
        }
        return Math.abs(coordinate - nearest) <= EPSILON ? nearest : coordinate;
    }

    private static double workspaceOffset(double min, double max) {
        if (min < 0) {
            return -min;
        }
        return Math.min(0, MoldingVolumeMask.SIZE - max);
    }

    /** 拖拽预览只检查工作区尺寸和预计访问量，提交时仍由完整烘焙验证网格和阻隔面。 */
    public static boolean fitsWorkspaceBudget(EditableMoldingModel model) {
        try {
            spaceFor(model, model.groupMap());
            return true;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    /** 导入或编辑时拒绝超预算模型，读档仍可保留并展示草稿。 */
    public static void validateWorkspaceBudget(EditableMoldingModel model) {
        if (bake(model).budgetExceeded()) {
            throw new BakeLimitException("Molding model exceeds the supported baking budget");
        }
    }

    static final class BakeLimitException extends IllegalArgumentException {
        BakeLimitException(String message) {
            super(message);
        }
    }

    private static BakeSpace spaceFor(EditableMoldingModel model, Map<UUID, MoldingGroup> groups) {
        MoldingVec3 minimum = null;
        MoldingVec3 maximum = null;
        long visits = 0;
        List<List<MoldingVec3>> solids = new ArrayList<>(model.elements().size());
        for (MoldingElement element : model.elements()) {
            List<MoldingGroup> hierarchy = hierarchy(element, groups);
            List<MoldingVec3> vertices = transformedVertices(element, hierarchy);
            if (element.hasVolume() && element.visible() && hierarchy.stream().allMatch(MoldingGroup::visible)) {
                solids.add(vertices);
            }
            Bounds bounds = Bounds.of(vertices);
            MoldingVec3 extent = bounds.max().subtract(bounds.min());
            visits += (long) Math.ceil(extent.x() + 1)
                * (long) Math.ceil(extent.y() + 1) * (long) Math.ceil(extent.z() + 1);
            if (visits > MAX_CELL_VISITS) {
                throw new BakeLimitException("Molding rasterization budget exceeded");
            }
            minimum = minimum == null ? bounds.min() : minimum.min(bounds.min());
            maximum = maximum == null ? bounds.max() : maximum.max(bounds.max());
        }
        if (minimum == null) {
            return new BakeSpace(MoldingVolumeMask.SIZE, MoldingVolumeMask.SIZE, MoldingVolumeMask.SIZE, MoldingVec3.ZERO);
        }
        BakeSpace space = workspaceForBounds(minimum, maximum);
        validateCavityBudget(solids, space);
        return space;
    }

    private static BakeSpace workspaceForBounds(MoldingVec3 minimum, MoldingVec3 maximum) {
        MoldingVec3 size = maximum.subtract(minimum);
        if (size.x() > MoldingVolumeMask.MAX_SIZE + EPSILON || size.y() > MoldingVolumeMask.MAX_SIZE + EPSILON
            || size.z() > MoldingVolumeMask.MAX_SIZE + EPSILON) {
            throw new BakeLimitException("Molding model exceeds the supported dynamic workspace");
        }
        if (size.x() <= MoldingVolumeMask.SIZE + EPSILON
            && size.y() <= MoldingVolumeMask.SIZE + EPSILON
            && size.z() <= MoldingVolumeMask.SIZE + EPSILON) {
            MoldingVec3 offset = new MoldingVec3(
                workspaceOffset(minimum.x(), maximum.x()),
                workspaceOffset(minimum.y(), maximum.y()),
                workspaceOffset(minimum.z(), maximum.z())
            );
            return new BakeSpace(MoldingVolumeMask.SIZE, MoldingVolumeMask.SIZE, MoldingVolumeMask.SIZE, offset);
        }
        int minX = (int) Math.floor(minimum.x());
        int minY = (int) Math.floor(minimum.y());
        int minZ = (int) Math.floor(minimum.z());
        int maxX = (int) Math.ceil(maximum.x());
        int maxY = (int) Math.ceil(maximum.y());
        int maxZ = (int) Math.ceil(maximum.z());
        int sizeX = Math.max(1, maxX - minX);
        int sizeY = Math.max(1, maxY - minY);
        int sizeZ = Math.max(1, maxZ - minZ);
        // 限制连通分析的临时索引和制品的两份位图，细长模型仍可用满单轴范围。
        if (sizeX > MoldingVolumeMask.MAX_SIZE || sizeY > MoldingVolumeMask.MAX_SIZE
            || sizeZ > MoldingVolumeMask.MAX_SIZE || (long) sizeX * sizeY * sizeZ > MAX_WORKSPACE_CELLS) {
            throw new BakeLimitException("Molding model exceeds the supported dynamic workspace");
        }
        return new BakeSpace(sizeX, sizeY, sizeZ, new MoldingVec3(-minX, -minY, -minZ));
    }

    private static void validateCavityBudget(List<List<MoldingVec3>> solids, BakeSpace space) {
        int remaining = MAX_CELL_VISITS / (space.sizeX() * space.sizeY() * space.sizeZ());
        if (solids.size() <= remaining) {
            return;
        }
        // 工作区偏移和整格吸附可能改变极薄元素的绕序判定，复用已变换的顶点，仅处理决定绕序的四个角。
        MoldingVec3 offset = space.offset();
        for (List<MoldingVec3> vertices : solids) {
            if (hasNegativeOrientation(
                translatedVertex(vertices.get(0), offset),
                translatedVertex(vertices.get(1), offset),
                translatedVertex(vertices.get(2), offset),
                translatedVertex(vertices.get(4), offset)
            ) && --remaining < 0) {
                throw new BakeLimitException("Molding cavity analysis budget exceeded");
            }
        }
    }

    private static MoldingVec3 applyTransforms(
        MoldingVec3 point,
        MoldingTransform elementTransform,
        List<MoldingGroup> hierarchy
    ) {
        MoldingVec3 result = elementTransform.apply(point);
        for (MoldingGroup group : hierarchy) result = group.transform().apply(result);
        return result;
    }

    private static MoldingVec3 inverseTransforms(
        MoldingVec3 point,
        MoldingTransform elementTransform,
        List<MoldingGroup> hierarchy
    ) {
        MoldingVec3 result = point;
        for (int index = hierarchy.size() - 1; index >= 0; index--) {
            result = hierarchy.get(index).transform().inverse(result);
        }
        return elementTransform.inverse(result);
    }

    private static void validateWorkspace(List<MoldingVec3> vertices, BakeSpace space) {
        for (MoldingVec3 vertex : vertices) {
            if (vertex.x() < -EPSILON || vertex.x() > space.sizeX() + EPSILON
                || vertex.y() < -EPSILON || vertex.y() > space.sizeY() + EPSILON
                || vertex.z() < -EPSILON || vertex.z() > space.sizeZ() + EPSILON) {
                throw new IllegalArgumentException("Molding element exceeds the supported molding workspace");
            }
        }
    }

    private static void rasterizeCube(
        MoldingVolumeMask volume,
        MoldingElement element,
        List<MoldingGroup> hierarchy,
        List<MoldingVec3> vertices,
        BakeSpace space
    ) {
        Bounds bounds = Bounds.of(vertices);
        int minX = cellMinimum(bounds.min().x(), space.sizeX());
        int minY = cellMinimum(bounds.min().y(), space.sizeY());
        int minZ = cellMinimum(bounds.min().z(), space.sizeZ());
        int maxX = cellMaximum(bounds.max().x(), space.sizeX());
        int maxY = cellMaximum(bounds.max().y(), space.sizeY());
        int maxZ = cellMaximum(bounds.max().z(), space.sizeZ());
        if (minX > maxX || minY > maxY || minZ > maxZ) {
            return;
        }
        // 无旋转时各轴独立且单调，两个对角格心均在内部即可整行填充，边界仍用原逆变换判定。
        if ((minX < maxX || minY < maxY || minZ < maxZ)
            && element.transform().rotation().equals(MoldingVec3.ZERO)
            && hierarchy.stream().allMatch(group -> group.transform().rotation().equals(MoldingVec3.ZERO))) {
            MoldingVec3 first = new MoldingVec3(minX + 0.5, minY + 0.5, minZ + 0.5).subtract(space.offset());
            MoldingVec3 last = new MoldingVec3(maxX + 0.5, maxY + 0.5, maxZ + 0.5).subtract(space.offset());
            if (contains(element, inverseTransforms(first, element.transform(), hierarchy))
                && contains(element, inverseTransforms(last, element.transform(), hierarchy))) {
                volume.fillBox(minX, minY, minZ, maxX + 1, maxY + 1, maxZ + 1);
                return;
            }
        }
        for (int y = minY; y <= maxY; y++) {
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    MoldingVec3 local = inverseTransforms(
                        new MoldingVec3(x + 0.5D, y + 0.5D, z + 0.5D).subtract(space.offset()),
                        element.transform(),
                        hierarchy
                    );
                    if (contains(element, local)) volume.set(x, y, z);
                }
            }
        }
    }

    private static boolean contains(MoldingElement element, MoldingVec3 point) {
        return between(point.x(), element.from().x(), element.to().x())
            && between(point.y(), element.from().y(), element.to().y())
            && between(point.z(), element.from().z(), element.to().z());
    }

    private static boolean between(double value, double first, double second) {
        return value >= Math.min(first, second) - EPSILON
            && value <= Math.max(first, second) + EPSILON;
    }

    private static int cellMinimum(double coordinate, int size) {
        return Math.clamp((int) Math.floor(coordinate), 0, size - 1);
    }

    private static int cellMaximum(double coordinate, int size) {
        return Math.clamp((int) Math.ceil(coordinate) - 1, 0, size - 1);
    }

    private static void rasterizeZeroThicknessCube(
        Set<MoldingBarrierFace> barriers,
        List<MoldingQuad> surface,
        List<MoldingVec3> vertices,
        BakeSpace space
    ) {
        surface.add(createZeroThicknessQuad(vertices));

        Bounds bounds = Bounds.of(vertices);
        scanZeroThicknessAxis(barriers, vertices, bounds, MoldingFaceDirection.Axis.X,
            space.sizeX(), space.sizeY(), space.sizeZ());
        scanZeroThicknessAxis(barriers, vertices, bounds, MoldingFaceDirection.Axis.Y,
            space.sizeX(), space.sizeY(), space.sizeZ());
        scanZeroThicknessAxis(barriers, vertices, bounds, MoldingFaceDirection.Axis.Z,
            space.sizeX(), space.sizeY(), space.sizeZ());
    }

    private static MoldingQuad createZeroThicknessQuad(List<MoldingVec3> vertices) {
        return new MoldingQuad(
            vertices.get(0),
            vertices.get(1),
            vertices.get(2),
            vertices.get(3),
            unitNormal(vertices.get(0), vertices.get(1), vertices.get(2)),
            true
        );
    }

    private static MoldingVec3 unitNormal(MoldingVec3 first, MoldingVec3 second, MoldingVec3 third) {
        MoldingVec3 normal = second.subtract(first).cross(third.subtract(first));
        double length = Math.sqrt(normal.lengthSquared());
        if (length <= EPSILON) throw new IllegalArgumentException("Degenerate molding surface");
        return normal.scale(1.0D / length);
    }

    private static void scanZeroThicknessAxis(
        Set<MoldingBarrierFace> barriers,
        List<MoldingVec3> vertices,
        Bounds bounds,
        MoldingFaceDirection.Axis axis,
        int sizeX,
        int sizeY,
        int sizeZ
    ) {
        double axialMin = component(bounds.min(), axis);
        double axialMax = component(bounds.max(), axis);
        MoldingFaceDirection.Axis uAxis = axis == MoldingFaceDirection.Axis.X
            ? MoldingFaceDirection.Axis.Y
            : MoldingFaceDirection.Axis.X;
        MoldingFaceDirection.Axis vAxis = axis == MoldingFaceDirection.Axis.Z
            ? MoldingFaceDirection.Axis.Y
            : MoldingFaceDirection.Axis.Z;
        int axialSize = axis == MoldingFaceDirection.Axis.X ? sizeX
            : axis == MoldingFaceDirection.Axis.Y ? sizeY : sizeZ;
        int uSize = uAxis == MoldingFaceDirection.Axis.X ? sizeX
            : uAxis == MoldingFaceDirection.Axis.Y ? sizeY : sizeZ;
        int vSize = vAxis == MoldingFaceDirection.Axis.X ? sizeX
            : vAxis == MoldingFaceDirection.Axis.Y ? sizeY : sizeZ;
        int minPlane = Math.clamp((int) Math.ceil(axialMin - 0.5D - EPSILON), 0, axialSize);
        int maxPlane = Math.clamp((int) Math.floor(axialMax + 0.5D + EPSILON), 0, axialSize);
        int minU = transverseMinimum(component(bounds.min(), uAxis), uSize);
        int maxU = transverseMaximum(component(bounds.max(), uAxis), uSize);
        int minV = transverseMinimum(component(bounds.min(), vAxis), vSize);
        int maxV = transverseMaximum(component(bounds.max(), vAxis), vSize);

        for (int plane = minPlane; plane <= maxPlane; plane++) {
            for (int u = minU; u <= maxU; u++) {
                for (int v = minV; v <= maxV; v++) {
                    MoldingVec3 first = transitionPoint(axis, plane - 0.5D, u + 0.5D, v + 0.5D);
                    MoldingVec3 second = transitionPoint(axis, plane + 0.5D, u + 0.5D, v + 0.5D);
                    if (intersectsQuad(first, second, vertices)) {
                        barriers.add(new MoldingBarrierFace(axis, plane, u, v));
                        if (barriers.size() > MAX_BARRIER_FACES) {
                            throw new BakeLimitException("Molding barrier face budget exceeded");
                        }
                    }
                }
            }
        }
    }

    private static int transverseMinimum(double coordinate, int size) {
        return Math.clamp((int) Math.ceil(coordinate - 0.5D - EPSILON) - 1, 0, size - 1);
    }

    private static int transverseMaximum(double coordinate, int size) {
        return Math.clamp((int) Math.floor(coordinate - 0.5D + EPSILON) + 1, 0, size - 1);
    }

    private static double component(MoldingVec3 value, MoldingFaceDirection.Axis axis) {
        return switch (axis) {
            case X -> value.x();
            case Y -> value.y();
            case Z -> value.z();
        };
    }

    private static MoldingVec3 transitionPoint(
        MoldingFaceDirection.Axis axis,
        double axial,
        double u,
        double v
    ) {
        return switch (axis) {
            case X -> new MoldingVec3(axial, u, v);
            case Y -> new MoldingVec3(u, axial, v);
            case Z -> new MoldingVec3(u, v, axial);
        };
    }

    private static boolean intersectsQuad(
        MoldingVec3 start,
        MoldingVec3 end,
        List<MoldingVec3> vertices
    ) {
        return intersectsTriangle(start, end, vertices.get(0), vertices.get(1), vertices.get(2))
            || intersectsTriangle(start, end, vertices.get(0), vertices.get(2), vertices.get(3));
    }

    private static boolean intersectsTriangle(
        MoldingVec3 start,
        MoldingVec3 end,
        MoldingVec3 first,
        MoldingVec3 second,
        MoldingVec3 third
    ) {
        MoldingVec3 direction = end.subtract(start);
        MoldingVec3 edgeOne = second.subtract(first);
        MoldingVec3 edgeTwo = third.subtract(first);
        MoldingVec3 h = direction.cross(edgeTwo);
        double determinant = edgeOne.dot(h);
        if (Math.abs(determinant) < EPSILON) return false;
        double inverse = 1.0D / determinant;
        MoldingVec3 s = start.subtract(first);
        double u = inverse * s.dot(h);
        if (u < -EPSILON || u > 1.0D + EPSILON) return false;
        MoldingVec3 q = s.cross(edgeOne);
        double v = inverse * direction.dot(q);
        if (v < -EPSILON || u + v > 1.0D + EPSILON) return false;
        double distance = inverse * edgeTwo.dot(q);
        return distance >= -EPSILON && distance <= 1.0D + EPSILON;
    }

    private static List<MoldingQuad> createSurfaceMesh(MoldingVolumeMask volume) {
        List<MoldingQuad> result = new ArrayList<>();
        for (MoldingFaceDirection direction : DIRECTIONS) meshDirection(volume, direction, result);
        return result;
    }

    private static void meshDirection(
        MoldingVolumeMask volume,
        MoldingFaceDirection direction,
        List<MoldingQuad> output
    ) {
        int planeSize = axisSize(volume, direction.axis());
        int uSize = transverseSize(volume, direction.axis(), false);
        int vSize = transverseSize(volume, direction.axis(), true);
        boolean[][] active = new boolean[uSize][vSize];
        for (int plane = 0; plane <= planeSize; plane++) {
            for (int u = 0; u < uSize; u++) {
                for (int v = 0; v < vSize; v++) {
                    active[u][v] = hasExposedFace(volume, direction, plane, u, v);
                }
            }
            mergeSurfacePlane(active, direction, plane, uSize, vSize, output);
        }
    }

    private static int axisSize(MoldingVolumeMask volume, MoldingFaceDirection.Axis axis) {
        return switch (axis) {
            case X -> volume.sizeX();
            case Y -> volume.sizeY();
            case Z -> volume.sizeZ();
        };
    }

    private static int transverseSize(
        MoldingVolumeMask volume,
        MoldingFaceDirection.Axis axis,
        boolean second
    ) {
        return switch (axis) {
            case X -> second ? volume.sizeZ() : volume.sizeY();
            case Y -> second ? volume.sizeZ() : volume.sizeX();
            case Z -> second ? volume.sizeY() : volume.sizeX();
        };
    }

    private static boolean hasExposedFace(
        MoldingVolumeMask volume,
        MoldingFaceDirection direction,
        int plane,
        int u,
        int v
    ) {
        return switch (direction) {
            case NEGATIVE_X -> volume.get(plane, u, v) && !volume.get(plane - 1, u, v);
            case POSITIVE_X -> volume.get(plane - 1, u, v) && !volume.get(plane, u, v);
            case NEGATIVE_Y -> volume.get(u, plane, v) && !volume.get(u, plane - 1, v);
            case POSITIVE_Y -> volume.get(u, plane - 1, v) && !volume.get(u, plane, v);
            case NEGATIVE_Z -> volume.get(u, v, plane) && !volume.get(u, v, plane - 1);
            case POSITIVE_Z -> volume.get(u, v, plane - 1) && !volume.get(u, v, plane);
        };
    }

    private static void mergeSurfacePlane(
        boolean[][] active,
        MoldingFaceDirection direction,
        int plane,
        int uSize,
        int vSize,
        List<MoldingQuad> output
    ) {
        for (int u = 0; u < uSize; u++) {
            for (int v = 0; v < vSize; v++) {
                if (!active[u][v]) continue;
                int vLength = 1;
                while (v + vLength < vSize && active[u][v + vLength]) vLength++;
                int uLength = 1;
                while (u + uLength < uSize
                    && rowActive(active, u + uLength, v, vLength)) {
                    uLength++;
                }
                for (int clearU = u; clearU < u + uLength; clearU++) {
                    for (int clearV = v; clearV < v + vLength; clearV++) active[clearU][clearV] = false;
                }
                if (output.size() >= MAX_BAKED_QUADS) {
                    throw new BakeLimitException("Molding mesh budget exceeded");
                }
                output.add(surfaceQuad(direction, plane, u, v, uLength, vLength));
            }
        }
    }

    private static boolean rowActive(boolean[][] active, int u, int v, int length) {
        for (int offset = 0; offset < length; offset++) {
            if (!active[u][v + offset]) return false;
        }
        return true;
    }

    private static MoldingQuad surfaceQuad(
        MoldingFaceDirection direction,
        int plane,
        int u,
        int v,
        int uLength,
        int vLength
    ) {
        MoldingVec3 normal = new MoldingVec3(direction.stepX(), direction.stepY(), direction.stepZ());
        MoldingVec3 first;
        MoldingVec3 second;
        MoldingVec3 third;
        MoldingVec3 fourth;
        switch (direction.axis()) {
            case X -> {
                first = new MoldingVec3(plane, u, v);
                second = new MoldingVec3(plane, u + uLength, v);
                third = new MoldingVec3(plane, u + uLength, v + vLength);
                fourth = new MoldingVec3(plane, u, v + vLength);
            }
            case Y -> {
                first = new MoldingVec3(u, plane, v);
                second = new MoldingVec3(u, plane, v + vLength);
                third = new MoldingVec3(u + uLength, plane, v + vLength);
                fourth = new MoldingVec3(u + uLength, plane, v);
            }
            case Z -> {
                first = new MoldingVec3(u, v, plane);
                second = new MoldingVec3(u + uLength, v, plane);
                third = new MoldingVec3(u + uLength, v + vLength, plane);
                fourth = new MoldingVec3(u, v + vLength, plane);
            }
            default -> throw new IllegalStateException("Unexpected molding face axis");
        }
        if (direction == MoldingFaceDirection.POSITIVE_X
            || direction == MoldingFaceDirection.POSITIVE_Y
            || direction == MoldingFaceDirection.POSITIVE_Z) {
            MoldingVec3 swap = second;
            second = fourth;
            fourth = swap;
        }
        return new MoldingQuad(first, second, third, fourth, normal, false);
    }

    private static CollisionResult createCollisionShape(MoldingVolumeMask volume) {
        BitSet consumed = new BitSet(volume.cellCount());
        List<MoldingCollisionBox> boxes = new ArrayList<>();
        for (int y = 0; y < volume.sizeY(); y++) {
            for (int x = 0; x < volume.sizeX(); x++) {
                for (int z = 0; z < volume.sizeZ(); z++) {
                    int index = volume.indexOf(x, y, z);
                    if (!volume.get(x, y, z) || consumed.get(index)) continue;
                    if (boxes.size() >= MAX_COLLISION_BOXES) {
                        return new CollisionResult(boxes, true);
                    }
                    int maxX = extendX(volume, consumed, x, y, z);
                    int maxZ = extendZ(volume, consumed, x, maxX, y, z);
                    int maxY = extendY(volume, consumed, x, maxX, y, z, maxZ);
                    markConsumed(volume, consumed, x, maxX, y, maxY, z, maxZ);
                    boxes.add(new MoldingCollisionBox(x, y, z, maxX, maxY, maxZ));
                }
            }
        }
        return new CollisionResult(boxes, false);
    }

    private static int extendX(MoldingVolumeMask volume, BitSet consumed, int x, int y, int z) {
        int result = x + 1;
        while (result < volume.sizeX()
            && available(volume, consumed, result, y, z)) {
            result++;
        }
        return result;
    }

    private static int extendZ(
        MoldingVolumeMask volume,
        BitSet consumed,
        int minX,
        int maxX,
        int y,
        int z
    ) {
        int result = z + 1;
        while (result < volume.sizeZ()
            && layerAvailable(volume, consumed, minX, maxX, y, result, result + 1)) {
            result++;
        }
        return result;
    }

    private static int extendY(
        MoldingVolumeMask volume,
        BitSet consumed,
        int minX,
        int maxX,
        int y,
        int minZ,
        int maxZ
    ) {
        int result = y + 1;
        while (result < volume.sizeY()
            && layerAvailable(volume, consumed, minX, maxX, result, minZ, maxZ)) {
            result++;
        }
        return result;
    }

    private static boolean layerAvailable(
        MoldingVolumeMask volume,
        BitSet consumed,
        int minX,
        int maxX,
        int y,
        int minZ,
        int maxZ
    ) {
        for (int x = minX; x < maxX; x++) {
            for (int z = minZ; z < maxZ; z++) {
                if (!available(volume, consumed, x, y, z)) return false;
            }
        }
        return true;
    }

    private static boolean available(
        MoldingVolumeMask volume,
        BitSet consumed,
        int x,
        int y,
        int z
    ) {
        return volume.get(x, y, z) && !consumed.get(volume.indexOf(x, y, z));
    }

    private static void markConsumed(
        MoldingVolumeMask volume,
        BitSet consumed,
        int minX,
        int maxX,
        int minY,
        int maxY,
        int minZ,
        int maxZ
    ) {
        for (int y = minY; y < maxY; y++) {
            for (int x = minX; x < maxX; x++) {
                for (int z = minZ; z < maxZ; z++) {
                    consumed.set(volume.indexOf(x, y, z));
                }
            }
        }
    }

    record ElementGeometry(MoldingElement source, List<MoldingVec3> vertices) {
        ElementGeometry {
            vertices = List.copyOf(vertices);
        }
    }

    private record BakeSpace(int sizeX, int sizeY, int sizeZ, MoldingVec3 offset) {
    }

    record FacePolygon(List<MoldingVec3> vertices, MoldingVec3 normal) {
        FacePolygon {
            vertices = List.copyOf(vertices);
            // 反转法线会产生负零，统一为 NBT 往返后的正零，避免同一管件重载后无法堆叠。
            normal = normal.add(MoldingVec3.ZERO);
        }
    }

    private record Bounds(MoldingVec3 min, MoldingVec3 max) {
        private static Bounds of(List<MoldingVec3> vertices) {
            MoldingVec3 min = vertices.getFirst();
            MoldingVec3 max = vertices.getFirst();
            for (MoldingVec3 vertex : vertices) {
                min = min.min(vertex);
                max = max.max(vertex);
            }
            return new Bounds(min, max);
        }
    }

    private record CollisionResult(List<MoldingCollisionBox> boxes, boolean complexityExceeded) {
    }
}
