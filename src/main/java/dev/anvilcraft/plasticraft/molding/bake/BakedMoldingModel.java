package dev.anvilcraft.plasticraft.molding.bake;

import java.util.List;
import java.util.Set;

/** 编辑源数据的权威、确定性制造派生结果。 */
public record BakedMoldingModel(
    int bakeVersion,
    MoldingVolumeMask volumeMask,
    Set<MoldingBarrierFace> barrierFaces,
    List<MoldingQuad> surfaceMesh,
    List<MoldingCollisionBox> collisionShape,
    MoldingFunctionalAnalysis functionalAnalysis,
    MoldingAnalysis analysis,
    String modelHash,
    boolean budgetExceeded
) {
    public BakedMoldingModel {
        volumeMask = volumeMask.copy();
        barrierFaces = Set.copyOf(barrierFaces);
        surfaceMesh = List.copyOf(surfaceMesh);
        collisionShape = List.copyOf(collisionShape);
    }

    static BakedMoldingModel empty(String hash, boolean budgetExceeded) {
        MoldingVolumeMask empty = new MoldingVolumeMask();
        return new BakedMoldingModel(
            MoldingModelBaker.BAKE_VERSION, empty, Set.of(), List.of(), List.of(),
            new MoldingFunctionalAnalysis(empty, 0, 0, 0, false),
            new MoldingAnalysis(0, 0, 0, 0, 0, 0, false, 0, 0), hash, budgetExceeded
        );
    }

    @Override
    public MoldingVolumeMask volumeMask() {
        return this.volumeMask.copy();
    }

    /** 只在调用方要求逐腔明细时展开，共享烘焙缓存仅保留合并掩码。 */
    public List<MoldingCavity> cavities() {
        return MoldingShellAnalyzer.cavities(this.volumeMask, this.barrierFaces, this.functionalAnalysis);
    }

    /** 估算三份占用掩码和几何对象，防止少数大模型占满缓存。 */
    long estimatedBytes() {
        return 1024L + this.volumeMask.cellCount() * 3L / 8 + this.barrierFaces.size() * 64L
            + this.surfaceMesh.size() * 320L + this.collisionShape.size() * 48L
            + this.functionalAnalysis.chutePorts().stream().mapToLong(port -> 64L + 160L * port.sections().size()).sum();
    }

    public int[] fillOrder() {
        return this.volumeMask.copyBits().stream().toArray();
    }

    MoldingVolumeMask firstCells(int count) {
        return this.volumeMask.firstCells(count);
    }

    public double cutHeight(double paidCells, double minimumY) {
        return this.volumeMask.cutHeight(paidCells, minimumY);
    }
}
