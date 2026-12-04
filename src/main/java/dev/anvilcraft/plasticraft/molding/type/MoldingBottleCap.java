package dev.anvilcraft.plasticraft.molding.type;

import dev.anvilcraft.plasticraft.molding.bake.MoldingFunctionalAnalysis;
import dev.anvilcraft.plasticraft.molding.bake.MoldingQuad;
import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.MoldingElement;
import dev.anvilcraft.plasticraft.molding.model.MoldingTransform;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** 瓶盖按最低接触面的尺寸判定，并以该面的中心贴合按钮底座。 */
public final class MoldingBottleCap implements MoldingProductType {
    private static final double BASE_WIDTH = 12;
    private static final double EPSILON = 1.0E-7;

    MoldingBottleCap() {
    }

    public static EditableMoldingModel defaultModel() {
        MoldingElement cap = new MoldingElement(
            UUID.fromString("4db70ed3-7b66-4285-a62f-f4349142b9be"), "瓶盖", Optional.empty(),
            new MoldingVec3(20, 16, 20), new MoldingVec3(28, 20, 28),
            new MoldingTransform(MoldingVec3.ZERO, MoldingVec3.ZERO, MoldingVec3.ONE, new MoldingVec3(24, 18, 24)),
            true, false
        );
        return new EditableMoldingModel(EditableMoldingModel.CURRENT_FORMAT_VERSION, "瓶盖",
            MoldingProductTypes.BOTTLE_CAP_ID, List.of(cap), List.of());
    }

    @Override
    public ResourceLocation id() {
        return MoldingProductTypes.BOTTLE_CAP_ID;
    }

    @Override
    public boolean requiresPrinting() {
        return true;
    }

    @Override
    public String translationKey() {
        return "screen.anvilcraftplasticraft.molding.type.bottle_cap";
    }

    @Override
    public String productNameSuffixKey() {
        return "item.anvilcraftplasticraft.molded_product_suffix.bottle_cap";
    }

    @Override
    public MoldingTypeValidation validate(MoldingFunctionalAnalysis analysis) {
        return analysis.bottleCapFits()
            ? MoldingTypeValidation.valid(0)
            : MoldingTypeValidation.invalid("bottle_cap_footprint");
    }

    /** 模型像素坐标中的接触面范围，调用方传入成品的非空表面网格。 */
    public static AABB bottomBounds(List<MoldingQuad> surfaces) {
        List<MoldingVec3> vertices = new ArrayList<>(surfaces.size() * 4);
        for (MoldingQuad quad : surfaces) {
            vertices.add(quad.first());
            vertices.add(quad.second());
            vertices.add(quad.third());
            vertices.add(quad.fourth());
        }
        return bounds(vertices);
    }

    public static boolean fitsVertices(List<MoldingVec3> vertices) {
        if (vertices.isEmpty()) {
            return false;
        }
        AABB bottom = bounds(vertices);
        return bottom.getXsize() < BASE_WIDTH - EPSILON && bottom.getZsize() < BASE_WIDTH - EPSILON;
    }

    private static AABB bounds(List<MoldingVec3> vertices) {
        double bottom = vertices.stream().mapToDouble(MoldingVec3::y).min().orElseThrow();
        double minX = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY;
        double minZ = Double.POSITIVE_INFINITY;
        double maxZ = Double.NEGATIVE_INFINITY;
        for (MoldingVec3 point : vertices) {
            if (point.y() <= bottom + EPSILON) {
                minX = Math.min(minX, point.x());
                maxX = Math.max(maxX, point.x());
                minZ = Math.min(minZ, point.z());
                maxZ = Math.max(maxZ, point.z());
            }
        }
        return new AABB(minX, bottom, minZ, maxX, bottom, maxZ);
    }
}
