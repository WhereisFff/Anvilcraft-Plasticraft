package dev.anvilcraft.plasticraft.client.molding.scene;

import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MoldingAmbientOcclusionTest {
    private static final int COLOR = 0xAAFFFFFF;

    @Test
    void rotatedThinSheetOccludesBothWindingsAndPreservesAlpha() {
        Vector3d normal = new Vector3d(1, 1, 0).normalize();
        Vector3d point = new Vector3d();
        List<Vector3d> sheet = sheet(normal, 1);
        int open = new MoldingAmbientOcclusion(List.of()).color(COLOR, point, normal);
        int shaded = new MoldingAmbientOcclusion(List.of(sheet)).color(COLOR, point, normal);
        assertTrue((shaded & 255) < (open & 255));
        assertEquals(COLOR >>> 24, shaded >>> 24);
        assertEquals(shaded, new MoldingAmbientOcclusion(List.of(sheet.reversed())).color(COLOR, point, normal));
        assertEquals(shaded, new MoldingAmbientOcclusion(List.of(sheet, sheet.reversed())).color(COLOR, point, normal));
        assertEquals(open, new MoldingAmbientOcclusion(List.of(sheet(normal, 10))).color(COLOR, point, normal));
    }

    @Test
    void nearestSheetWinsAcrossTreeBranchesAndChangingNormals() {
        Vector3d point = new Vector3d();
        Vector3d normal = new Vector3d(0, 1, 0);
        List<List<Vector3d>> layers = new ArrayList<>();
        for (int index = 1; index <= 24; index++) {
            layers.add(sheet(normal, index * 0.25));
        }
        var lighting = new MoldingAmbientOcclusion(layers.reversed());
        int nearest = new MoldingAmbientOcclusion(List.of(layers.getFirst())).color(COLOR, point, normal);
        assertEquals(nearest, lighting.color(COLOR, point, normal));
        normal.negate();
        assertEquals(new MoldingAmbientOcclusion(List.of()).color(COLOR, point, normal), lighting.color(COLOR, point, normal));
        normal.negate();
        assertEquals(nearest, lighting.color(COLOR, point, normal));
        point.set(0, 8, 0);
        assertEquals(new MoldingAmbientOcclusion(List.of()).color(COLOR, point, normal), lighting.color(COLOR, point, normal));
    }

    private static List<Vector3d> sheet(Vector3d normal, double distance) {
        Vector3d center = new Vector3d(normal).mul(distance);
        Vector3d tangent = new Vector3d(0, 0, 8);
        Vector3d bitangent = new Vector3d(normal).cross(tangent);
        return List.of(
            new Vector3d(center).sub(tangent).sub(bitangent),
            new Vector3d(center).add(tangent).sub(bitangent),
            new Vector3d(center).add(tangent).add(bitangent),
            new Vector3d(center).sub(tangent).add(bitangent)
        );
    }
}
