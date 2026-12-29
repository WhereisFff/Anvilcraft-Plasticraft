package dev.anvilcraft.plasticraft.molding.machine;

import dev.anvilcraft.plasticraft.molding.bake.BakedMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;

/** 巨型铁砧提交加工前使用的不可变服务器快照。 */
public record MoldingProcessSnapshot(
    long modelRevision,
    EditableMoldingModel model,
    BakedMoldingModel bakedModel,
    MeltLayers batchLayers,
    int moldedClayBalls,
    MoldingProductionMode cycleMode,
    MoldingFormingMode formingMode,
    boolean typeOverride,
    boolean creativeOverride,
    int printingProgress,
    int printingTotal
) {
}
