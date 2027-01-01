package dev.anvilcraft.plasticraft.molding.type;

import dev.anvilcraft.plasticraft.molding.bake.BakedMoldingModel;
import dev.anvilcraft.plasticraft.molding.bake.ManufacturedMoldingGeometry;
import dev.anvilcraft.plasticraft.molding.bake.MoldingAnvilShapeAnalyzer;
import dev.anvilcraft.plasticraft.molding.bake.MoldingBarrierFace;
import dev.anvilcraft.plasticraft.molding.bake.MoldingCauldronShapeAnalyzer;
import dev.anvilcraft.plasticraft.molding.bake.MoldingChuteShapeAnalyzer;
import dev.anvilcraft.plasticraft.molding.bake.MoldingFunctionalAnalysis;
import dev.anvilcraft.plasticraft.molding.bake.MoldingModelBaker;
import dev.anvilcraft.plasticraft.molding.bake.MoldingNegativeCavityAnalyzer;
import dev.anvilcraft.plasticraft.molding.bake.MoldingQuad;
import dev.anvilcraft.plasticraft.molding.bake.MoldingShellAnalyzer;
import dev.anvilcraft.plasticraft.molding.bake.MoldingTrayShapeAnalyzer;
import dev.anvilcraft.plasticraft.molding.bake.MoldingVolumeMask;
import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Set;

/** 以指定熔体数量预演实际制品类型，制造、GUI 和状态提示共用此结果。 */
public record MoldingProductPreview(
    ResourceLocation requestedType,
    ResourceLocation finalType,
    int capacity,
    MoldingVolumeMask formedVolume,
    MoldingFunctionalAnalysis analysis
) {
    public MoldingProductPreview {
        formedVolume = formedVolume.copy();
    }

    @Override
    public MoldingVolumeMask formedVolume() {
        return this.formedVolume.copy();
    }

    /** 升级为大型炼药锅不算降级，只有落回普通方块或其它非升级结果才算。 */
    public boolean downgraded() {
        return !this.requestedType.equals(this.finalType) && !this.upgraded();
    }

    public boolean upgraded() {
        return !this.requestedType.equals(this.finalType)
            && this.finalType.equals(upgradedType(this.requestedType, this.analysis));
    }

    /** 存入制品数据的内腔掩码；炼药锅用它自己的开顶内腔，保证与派生容量自洽。 */
    public MoldingVolumeMask cavityMask() {
        return MoldingProductTypes.cavityMask(this.finalType, this.analysis);
    }

    public static MoldingProductPreview evaluate(
        EditableMoldingModel model,
        BakedMoldingModel baked,
        int meltMillibuckets
    ) {
        return evaluate(model, baked, meltMillibuckets, false, false);
    }

    /**
     * 计算资源覆盖规则下的预览。内部调试覆盖始终使用完整模型和外接体积，多相超限合金只在
     * 调用方确认需要越过类型校验时启用最大属性估算。
     */
    public static MoldingProductPreview evaluate(
        EditableMoldingModel model,
        BakedMoldingModel baked,
        int meltMillibuckets,
        boolean typeOverride,
        boolean creativeOverride
    ) {
        if (meltMillibuckets < 0) throw new IllegalArgumentException("Melt amount must not be negative");
        MoldingVolumeMask bakedVolume = baked.volumeMask();
        int maximumCells = (int) Math.min(
            bakedVolume.cellCount(),
            Math.max(0L, (long) meltMillibuckets * 4L)
        );
        int requiredCells = baked.analysis().volume();
        boolean fullyFormed = creativeOverride || maximumCells >= requiredCells;
        MoldingVolumeMask formedVolume = fullyFormed
            ? bakedVolume
            : MoldingModelBaker.createPaidVolumeMask(baked, maximumCells);
        boolean forced = typeOverride || creativeOverride;
        MoldingFunctionalAnalysis analysis;
        if (forced && !MoldingProductTypes.isChute(model.requestedType())) {
            analysis = maximumCaseAnalysis(baked, bakedVolume, MoldingModelBaker.createManufacturedGeometry(model, 1d));
        } else if (fullyFormed) {
            analysis = MoldingProductTypes.functionalAnalysis(model.requestedType(), model, baked);
        } else {
            double proportion = maximumCells / (double) requiredCells;
            ManufacturedMoldingGeometry geometry = MoldingModelBaker.createManufacturedGeometry(model, proportion);
            double cutY = geometry.collisionHulls().stream()
                .mapToDouble(hull -> hull.bounds().maximum().y())
                .max()
                .orElse(0);
            MoldingVolumeMask clipped = bakedVolume.below(cutY);
            Set<MoldingBarrierFace> barriers = MoldingModelBaker.barrierFacesFromZeroThickness(
                geometry.surfaceMesh().stream().filter(MoldingQuad::doubleSided).toList(), clipped
            );
            analysis = MoldingProductTypes.usesNegativeCavitySemantics(model.requestedType())
                ? MoldingNegativeCavityAnalyzer.analyzeClipped(
                    model, clipped, barriers, MoldingProductTypes.isCauldron(model.requestedType())
                )
                : MoldingShellAnalyzer.analyze(clipped, barriers);
            analysis = analysis.withSurfaceShapes(
                MoldingTrayShapeAnalyzer.analyze(clipped, geometry.surfaceMesh()),
                !geometry.surfaceMesh().isEmpty() && baked.functionalAnalysis().bottleCapFits()
            );
            if (MoldingProductTypes.isChute(model.requestedType())) {
                analysis = MoldingChuteShapeAnalyzer.analyzeClipped(model, clipped, barriers, analysis, baked.functionalAnalysis(), cutY);
            }
            if (MoldingProductTypes.isAnvil(model.requestedType())) {
                analysis = analysis.withAnvilShape(MoldingAnvilShapeAnalyzer.analyze(model, clipped));
            }
        }
        MoldingTypeValidation validation = !forced && fullyFormed
            && !MoldingProductTypes.usesNegativeCavitySemantics(model.requestedType())
            ? MoldingProductTypes.validate(model.requestedType(), model, baked)
            : MoldingProductTypes.validate(model.requestedType(), analysis);
        boolean retainsFunction = validation.valid()
            && (fullyFormed || !MoldingProductTypes.isTray(model.requestedType()));
        ResourceLocation resolvedType = forced || retainsFunction
            ? upgradedType(model.requestedType(), analysis)
            : EditableMoldingModel.NORMAL_TYPE;
        int capacity = forced
            ? MoldingProductTypes.capacityFor(resolvedType, analysis.cavityVolume())
            : retainsFunction ? capacityFor(resolvedType, analysis, validation) : 0;
        return new MoldingProductPreview(
            model.requestedType(),
            resolvedType,
            capacity,
            formedVolume,
            analysis
        );
    }

    /**
     * 炼药锅的容量必须与 {@link #cavityMask()} 写入的开顶内腔同源，否则制品数据的容量自洽校验会失败；
     * 其余类型沿用类型校验返回的容量。
     */
    private static int capacityFor(
        ResourceLocation resolvedType,
        MoldingFunctionalAnalysis analysis,
        MoldingTypeValidation validation
    ) {
        return MoldingProductTypes.isCauldron(resolvedType)
            ? MoldingProductTypes.capacityFor(resolvedType, analysis.cauldronShape().cavityVolume())
            : validation.capacity();
    }

    /** 请求炼药锅且开口超过阈值时升级为大型塑料炼药锅，其余类型原样返回。 */
    private static ResourceLocation upgradedType(
        ResourceLocation requestedType,
        MoldingFunctionalAnalysis analysis
    ) {
        return MoldingProductTypes.CAULDRON_ID.equals(requestedType) && analysis.cauldronShape().large()
            ? MoldingProductTypes.LARGE_CAULDRON_ID
            : requestedType;
    }

    private static MoldingFunctionalAnalysis maximumCaseAnalysis(
        BakedMoldingModel baked,
        MoldingVolumeMask dimensions,
        ManufacturedMoldingGeometry geometry
    ) {
        int minX = dimensions.sizeX();
        int minY = dimensions.sizeY();
        int minZ = dimensions.sizeZ();
        int maxX = 0;
        int maxY = 0;
        int maxZ = 0;
        for (MoldingQuad quad : geometry.surfaceMesh()) {
            for (MoldingVec3 point : List.of(quad.first(), quad.second(), quad.third(), quad.fourth())) {
                minX = Math.min(minX, (int) Math.floor(point.x()));
                minY = Math.min(minY, (int) Math.floor(point.y()));
                minZ = Math.min(minZ, (int) Math.floor(point.z()));
                maxX = Math.max(maxX, (int) Math.ceil(point.x()));
                maxY = Math.max(maxY, (int) Math.ceil(point.y()));
                maxZ = Math.max(maxZ, (int) Math.ceil(point.z()));
            }
        }
        minX = Math.clamp(minX, 0, dimensions.sizeX());
        minY = Math.clamp(minY, 0, dimensions.sizeY());
        minZ = Math.clamp(minZ, 0, dimensions.sizeZ());
        maxX = Math.clamp(maxX, minX, dimensions.sizeX());
        maxY = Math.clamp(maxY, minY, dimensions.sizeY());
        maxZ = Math.clamp(maxZ, minZ, dimensions.sizeZ());
        if (maxX == minX) {
            minX = Math.min(minX, dimensions.sizeX() - 1);
            maxX = minX + 1;
        }
        if (maxY == minY) {
            minY = Math.min(minY, dimensions.sizeY() - 1);
            maxY = minY + 1;
        }
        if (maxZ == minZ) {
            minZ = Math.min(minZ, dimensions.sizeZ() - 1);
            maxZ = minZ + 1;
        }
        MoldingVolumeMask maximumCavity = MoldingVolumeMask.filledBox(
            dimensions.sizeX(),
            dimensions.sizeY(),
            dimensions.sizeZ(),
            minX,
            minY,
            minZ,
            maxX,
            maxY,
            maxZ
        );
        return new MoldingFunctionalAnalysis(
            maximumCavity,
            maximumCavity.isEmpty() ? 0 : 1,
            maximumCavity.volume(),
            0,
            false,
            baked.functionalAnalysis().anvilShape(),
            MoldingTrayShapeAnalyzer.analyze(dimensions, geometry.surfaceMesh()),
            MoldingCauldronShapeAnalyzer.maximumCase(maximumCavity),
            baked.functionalAnalysis().bottleCapFits()
        );
    }
}
