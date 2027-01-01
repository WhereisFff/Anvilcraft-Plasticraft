package dev.anvilcraft.plasticraft.molding.bake;

import dev.anvilcraft.plasticraft.molding.model.FaceUv;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/** 按本批熔体比例水平裁切源模型后得到的连续表面与凸碰撞体。 */
public record ManufacturedMoldingGeometry(
    List<MoldingQuad> surfaceMesh,
    List<MoldingConvexHull> collisionHulls,
    List<FaceUv> printFaces,
    Set<UUID> cuts
) {
    public ManufacturedMoldingGeometry(List<MoldingQuad> surfaceMesh, List<MoldingConvexHull> collisionHulls) {
        this(surfaceMesh, collisionHulls, List.of(), Set.of());
    }

    public ManufacturedMoldingGeometry {
        surfaceMesh = List.copyOf(surfaceMesh);
        collisionHulls = List.copyOf(collisionHulls);
        printFaces = List.copyOf(printFaces);
        cuts = Set.copyOf(cuts);
    }
}
