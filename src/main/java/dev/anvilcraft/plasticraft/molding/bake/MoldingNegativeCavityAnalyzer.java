package dev.anvilcraft.plasticraft.molding.bake;

import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;

import java.util.BitSet;
import java.util.Set;

/** 为储存容器选择反向绕序 cube 的空腔或壁语义。 */
public final class MoldingNegativeCavityAnalyzer {
    private MoldingNegativeCavityAnalyzer() {
    }

    public static MoldingFunctionalAnalysis analyzeSealed(
        EditableMoldingModel model,
        BakedMoldingModel baked
    ) {
        return analyze(model, baked, CavityKind.SEALED);
    }

    public static MoldingFunctionalAnalysis analyzeCauldron(
        EditableMoldingModel model,
        BakedMoldingModel baked
    ) {
        return analyze(model, baked, CavityKind.CAULDRON);
    }

    private static MoldingFunctionalAnalysis analyze(
        EditableMoldingModel model,
        BakedMoldingModel baked,
        CavityKind kind
    ) {
        if (baked.budgetExceeded()) {
            return baked.functionalAnalysis();
        }
        return analyze(model, baked.volumeMask(), baked.barrierFaces(), baked.functionalAnalysis(), kind);
    }

    /** 欠料时先裁切实体和薄面，再以同一组减材候选检查剩余容器能否保持功能。 */
    public static MoldingFunctionalAnalysis analyzeClipped(
        EditableMoldingModel model,
        MoldingVolumeMask volume,
        Set<MoldingBarrierFace> barriers,
        boolean cauldron
    ) {
        return analyze(model, volume, barriers, MoldingShellAnalyzer.analyze(volume, barriers),
            cauldron ? CavityKind.CAULDRON : CavityKind.SEALED);
    }

    private static MoldingFunctionalAnalysis analyze(
        EditableMoldingModel model,
        MoldingVolumeMask currentVolume,
        Set<MoldingBarrierFace> barriers,
        MoldingFunctionalAnalysis original,
        CavityKind kind
    ) {
        MoldingFunctionalAnalysis current = original;
        var negativeMasks = MoldingModelBaker.negativeVolumeMasks(model).iterator();
        while (negativeMasks.hasNext()) {
            MoldingVolumeMask negativeMask = negativeMasks.next();
            if (!currentVolume.intersects(negativeMask)) {
                continue;
            }
            MoldingVolumeMask candidateVolume = currentVolume.without(negativeMask);
            MoldingFunctionalAnalysis candidate = MoldingShellAnalyzer.analyze(candidateVolume, barriers);
            if (!kind.expands(current, candidate)) {
                continue;
            }
            currentVolume = candidateVolume;
            current = preserveOtherShapes(candidate, original);
        }
        return current;
    }

    private static MoldingFunctionalAnalysis preserveOtherShapes(
        MoldingFunctionalAnalysis candidate,
        MoldingFunctionalAnalysis original
    ) {
        return new MoldingFunctionalAnalysis(
            candidate.cavityMask(),
            candidate.cavityCount(),
            candidate.cavityVolume(),
            candidate.shellVolume(),
            candidate.internalDecoration(),
            original.anvilShape(),
            original.trayShape(),
            candidate.cauldronShape(),
            original.bottleCapFits()
        );
    }

    private static boolean contains(MoldingVolumeMask outer, MoldingVolumeMask inner) {
        BitSet missing = inner.copyBits();
        missing.andNot(outer.copyBits());
        return missing.isEmpty();
    }

    private enum CavityKind {
        SEALED {
            @Override
            boolean expands(MoldingFunctionalAnalysis current, MoldingFunctionalAnalysis candidate) {
                return candidate.cavityVolume() > current.cavityVolume()
                    && contains(candidate.cavityMask(), current.cavityMask());
            }
        },
        CAULDRON {
            @Override
            boolean expands(MoldingFunctionalAnalysis current, MoldingFunctionalAnalysis candidate) {
                MoldingCauldronShapeAnalysis next = candidate.cauldronShape();
                MoldingCauldronShapeAnalysis previous = current.cauldronShape();
                if (previous.valid() && !next.valid()) return false;
                return next.cavityVolume() > previous.cavityVolume()
                    && contains(next.cavityMask(), previous.cavityMask());
            }
        };

        abstract boolean expands(MoldingFunctionalAnalysis current, MoldingFunctionalAnalysis candidate);
    }
}
