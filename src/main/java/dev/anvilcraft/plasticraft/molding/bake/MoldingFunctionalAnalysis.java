package dev.anvilcraft.plasticraft.molding.bake;

import java.util.List;

/** 成型类型共用的外壳和功能形状分析结果。 */
public record MoldingFunctionalAnalysis(
    MoldingVolumeMask cavityMask,
    int cavityCount,
    int cavityVolume,
    int shellVolume,
    boolean internalDecoration,
    MoldingAnvilShapeAnalysis anvilShape,
    MoldingTrayShapeAnalysis trayShape,
    MoldingCauldronShapeAnalysis cauldronShape,
    boolean bottleCapFits,
    List<ChutePort> chutePorts
) {
    public MoldingFunctionalAnalysis(
        MoldingVolumeMask cavityMask, int cavityCount, int cavityVolume, int shellVolume, boolean internalDecoration,
        MoldingAnvilShapeAnalysis anvilShape, MoldingTrayShapeAnalysis trayShape, MoldingCauldronShapeAnalysis cauldronShape,
        boolean bottleCapFits
    ) {
        this(cavityMask, cavityCount, cavityVolume, shellVolume, internalDecoration, anvilShape, trayShape, cauldronShape,
            bottleCapFits, List.of());
    }

    public MoldingFunctionalAnalysis(
        MoldingVolumeMask cavityMask,
        int cavityCount,
        int cavityVolume,
        int shellVolume,
        boolean internalDecoration
    ) {
        this(
            cavityMask,
            cavityCount,
            cavityVolume,
            shellVolume,
            internalDecoration,
            MoldingAnvilShapeAnalysis.invalid("anvil_shape_unavailable"),
            MoldingTrayShapeAnalysis.invalid("tray_shape_unavailable")
        );
    }

    public MoldingFunctionalAnalysis(
        MoldingVolumeMask cavityMask,
        int cavityCount,
        int cavityVolume,
        int shellVolume,
        boolean internalDecoration,
        MoldingAnvilShapeAnalysis anvilShape
    ) {
        this(
            cavityMask,
            cavityCount,
            cavityVolume,
            shellVolume,
            internalDecoration,
            anvilShape,
            MoldingTrayShapeAnalysis.invalid("tray_shape_unavailable")
        );
    }

    public MoldingFunctionalAnalysis(
        MoldingVolumeMask cavityMask,
        int cavityCount,
        int cavityVolume,
        int shellVolume,
        boolean internalDecoration,
        MoldingAnvilShapeAnalysis anvilShape,
        MoldingTrayShapeAnalysis trayShape
    ) {
        this(
            cavityMask,
            cavityCount,
            cavityVolume,
            shellVolume,
            internalDecoration,
            anvilShape,
            trayShape,
            MoldingCauldronShapeAnalysis.invalid("cauldron_shape_unavailable"),
            false
        );
    }

    public MoldingFunctionalAnalysis {
        cavityMask = cavityMask.copy();
        chutePorts = List.copyOf(chutePorts);
        anvilShape = anvilShape == null
            ? MoldingAnvilShapeAnalysis.invalid("anvil_shape_unavailable")
            : anvilShape;
        trayShape = trayShape == null
            ? MoldingTrayShapeAnalysis.invalid("tray_shape_unavailable")
            : trayShape;
        cauldronShape = cauldronShape == null
            ? MoldingCauldronShapeAnalysis.invalid("cauldron_shape_unavailable")
            : cauldronShape;
        if (cavityCount < 0 || cavityVolume < 0 || shellVolume < 0) {
            throw new IllegalArgumentException("Invalid molding functional analysis");
        }
    }

    @Override
    public MoldingVolumeMask cavityMask() {
        return this.cavityMask.copy();
    }

    public MoldingFunctionalAnalysis withSurfaceShapes(MoldingTrayShapeAnalysis tray, boolean capFits) {
        return new MoldingFunctionalAnalysis(
            this.cavityMask,
            this.cavityCount,
            this.cavityVolume,
            this.shellVolume,
            this.internalDecoration,
            this.anvilShape,
            tray,
            this.cauldronShape,
            capFits,
            this.chutePorts
        );
    }

    MoldingFunctionalAnalysis withChute(MoldingVolumeMask channel, List<ChutePort> ports) {
        return new MoldingFunctionalAnalysis(channel, channel.isEmpty() ? 0 : 1, channel.volume(), this.shellVolume, false,
            this.anvilShape, this.trayShape, this.cauldronShape, this.bottleCapFits, ports);
    }

    public MoldingFunctionalAnalysis withAnvilShape(MoldingAnvilShapeAnalysis replacement) {
        return new MoldingFunctionalAnalysis(
            this.cavityMask,
            this.cavityCount,
            this.cavityVolume,
            this.shellVolume,
            this.internalDecoration,
            replacement,
            this.trayShape,
            this.cauldronShape,
            this.bottleCapFits,
            this.chutePorts
        );
    }

    public MoldingFunctionalAnalysis withCauldronShape(MoldingCauldronShapeAnalysis replacement) {
        return new MoldingFunctionalAnalysis(
            this.cavityMask,
            this.cavityCount,
            this.cavityVolume,
            this.shellVolume,
            this.internalDecoration,
            this.anvilShape,
            this.trayShape,
            replacement,
            this.bottleCapFits,
            this.chutePorts
        );
    }
}
