package dev.anvilcraft.plasticraft.molding.machine;

import dev.anvilcraft.plasticraft.molding.bake.BakedMoldingModel;
import dev.anvilcraft.plasticraft.molding.bake.MoldingModelBaker;
import dev.anvilcraft.plasticraft.molding.bake.MoldingQuad;
import dev.anvilcraft.plasticraft.molding.bake.MoldingVolumeMask;
import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.MoldingModelBounds;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 将烘焙模型转换为打印头逐像素执行的稳定扫描计划。 */
public record MoldingPrintingPlan(String modelHash, MoldingVolumeMask voxelMask, int[] order) {
    private static final double EPSILON = 1.0E-7D;
    private static final int CACHE_LIMIT = 128;
    private static final Map<EditableMoldingModel, MoldingPrintingPlan> CACHE = new LinkedHashMap<>(CACHE_LIMIT, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<EditableMoldingModel, MoldingPrintingPlan> eldest) {
            return this.size() > CACHE_LIMIT;
        }
    };

    public MoldingPrintingPlan {
        modelHash = modelHash == null ? "" : modelHash;
        voxelMask = voxelMask.copy();
        order = order.clone();
    }

    public int size() {
        return this.order.length;
    }

    public int cellAt(int index) {
        return this.order[index];
    }

    public MoldingPrintingVoxel voxelAt(int index) {
        int cell = this.order[index];
        return new MoldingPrintingVoxel(
            this.voxelMask.xOf(cell),
            this.voxelMask.yOf(cell),
            this.voxelMask.zOf(cell)
        );
    }

    public static MoldingPrintingPlan create(EditableMoldingModel model, BakedMoldingModel baked) {
        String hash = baked.modelHash();
        if (!hash.isEmpty()) {
            synchronized (CACHE) {
                MoldingPrintingPlan cached = CACHE.get(model);
                if (cached != null) return cached;
            }
        }
        if (baked.analysis().empty()) {
            return new MoldingPrintingPlan(hash, baked.volumeMask(), new int[0]);
        }
        boolean standard = MoldingModelBounds.all(model).map(MoldingModelBounds::fitsPrintingWorkspace).orElse(false);
        MoldingVolumeMask mask = MoldingModelBaker.createIntersectingVolumeMask(model, baked.volumeMask());
        for (MoldingQuad quad : baked.surfaceMesh()) {
            if (quad.doubleSided()) {
                rasterizeSurface(mask, quad, standard);
            }
        }
        int[] order = new int[mask.volume()];
        int orderIndex = 0;
        // 每层沿 X 换行，Z 轴交替往返，避免打印头在行尾空程复位。
        for (int y = 0; y < mask.sizeY(); y++) {
            for (int x = 0; x < mask.sizeX(); x++) {
                boolean forward = (x & 1) == 0;
                for (int offset = 0; offset < mask.sizeZ(); offset++) {
                    int z = forward ? offset : mask.sizeZ() - 1 - offset;
                    if (mask.get(x, y, z)) order[orderIndex++] = mask.indexOf(x, y, z);
                }
            }
        }
        if (orderIndex != order.length) {
            throw new IllegalStateException("Molding printing plan volume changed while scanning");
        }
        MoldingPrintingPlan plan = new MoldingPrintingPlan(hash, mask, order);
        if (!hash.isEmpty() && mask.cellCount() <= MoldingVolumeMask.CELL_COUNT) {
            synchronized (CACHE) {
                MoldingPrintingPlan cached = CACHE.get(model);
                if (cached != null) {
                    return cached;
                }
                CACHE.put(model, plan);
            }
        }
        return plan;
    }

    private static void rasterizeSurface(MoldingVolumeMask mask, MoldingQuad quad, boolean standard) {
        List<MoldingVec3> polygon = List.of(quad.first(), quad.second(), quad.third(), quad.fourth());
        MoldingVec3 min = quad.first().min(quad.second()).min(quad.third()).min(quad.fourth());
        MoldingVec3 max = quad.first().max(quad.second()).max(quad.third()).max(quad.fourth());
        int horizontal = (int) MoldingModelBounds.PRINTING_WORKSPACE_HORIZONTAL_MAX;
        int upperX = standard ? horizontal : mask.sizeX();
        int upperY = standard ? (int) MoldingModelBounds.PRINTING_WORKSPACE_VERTICAL_MAX : mask.sizeY();
        int upperZ = standard ? horizontal : mask.sizeZ();
        // 格面上的薄片归正向一格，工作区上边界只能归内侧一格。
        int fromX = Math.clamp((int) Math.floor(min.x()), 0, upperX - 1);
        int fromY = Math.clamp((int) Math.floor(min.y()), 0, upperY - 1);
        int fromZ = Math.clamp((int) Math.floor(min.z()), 0, upperZ - 1);
        int toX = Math.clamp((int) Math.ceil(max.x()), fromX + 1, upperX);
        int toY = Math.clamp((int) Math.ceil(max.y()), fromY + 1, upperY);
        int toZ = Math.clamp((int) Math.ceil(max.z()), fromZ + 1, upperZ);
        for (int y = fromY; y < toY; y++) {
            for (int x = fromX; x < toX; x++) {
                for (int z = fromZ; z < toZ; z++) {
                    if (!mask.get(x, y, z) && hasArea(MoldingModelBaker.clipPolygonToCell(polygon, x, y, z))) {
                        mask.set(x, y, z);
                    }
                }
            }
        }
    }

    private static boolean hasArea(List<MoldingVec3> polygon) {
        for (int index = 2; index < polygon.size(); index++) {
            MoldingVec3 first = polygon.get(index - 1).subtract(polygon.getFirst());
            MoldingVec3 second = polygon.get(index).subtract(polygon.getFirst());
            if (first.cross(second).lengthSquared() > EPSILON * EPSILON) {
                return true;
            }
        }
        return false;
    }
}
