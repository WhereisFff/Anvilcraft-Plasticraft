package dev.anvilcraft.plasticraft.client.renderer;

import dev.anvilcraft.plasticraft.molding.bake.MoldingModelBaker;
import dev.anvilcraft.plasticraft.molding.bake.MoldingQuad;
import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.MoldingElement;
import dev.anvilcraft.plasticraft.molding.model.MoldingTransform;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticSurfaceAdapter;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MoldedPlasticTextureTest {
    private static final int STRIDE = 8;
    private static final MoldingVec3 UP = new MoldingVec3(0, 1, 0);
    private static final MoldingVec3 FRONT = new MoldingVec3(0, 0, 1);

    @Test
    void rotatingWholePixelsDoesNotChangeTheSourceSize() {
        var box = MoldingElement.cube("旋转长条", new MoldingVec3(8, 20, 16), new MoldingVec3(40, 28, 32));
        var model = EditableMoldingModel.empty().withElements(List.of(tilt(box)));
        var faces = MoldedPlasticSurfaceAdapter.adapt(MoldingModelBaker.createExactSurfaceMesh(model));
        assertEquals(List.of(128, 128, 256, 256, 512, 512),
            faces.stream().map(face -> face.pixelWidth() * face.pixelHeight()).sorted().toList());
        var fractional = new MoldingQuad(MoldingVec3.ZERO, new MoldingVec3(8.01, 0, 0),
            new MoldingVec3(8.01, 2, 0), new MoldingVec3(0, 2, 0), FRONT, false);
        assertEquals(9, MoldedPlasticSurfaceAdapter.adapt(List.of(fractional)).getFirst().pixelWidth());
    }

    @Test
    void eachCutFaceKeepsOneTextureAndContinuousCoordinates() {
        var cube = MoldingElement.cube("斜切", new MoldingVec3(12, 12, 12), new MoldingVec3(36, 36, 36));
        var model = EditableMoldingModel.empty().withElements(List.of(tilt(cube)));
        var product = MoldingModelBaker.createManufacturedGeometry(model, 0.61);
        var quads = product.surfaceMesh();
        var cap = quads.stream().filter(quad -> quad.normal().equals(UP)).toList();
        assertTrue(cap.size() > 1);
        var adapted = MoldedPlasticSurfaceAdapter.adaptWithLayout(quads);
        var layout = adapted.textureLayout();
        var vertices = MoldedPlasticMeshRenderer.PreparedMesh.createVertices(adapted.surfaces(), layout, false);
        assertEquals(4 * STRIDE * quads.size(), vertices.length);
        Map<List<Float>, List<Float>> coordinates = new HashMap<>();
        for (int i = 0; i < vertices.length; i += STRIDE) {
            if (vertices[i + 4] != 1) {
                continue;
            }
            var position = List.of(vertices[i], vertices[i + 1], vertices[i + 2]);
            var uv = List.of(vertices[i + 6], vertices[i + 7]);
            assertEquals(uv, coordinates.computeIfAbsent(position, key -> uv));
        }
        assertEquals(product.collisionHulls().getFirst().faces().size(), layout.regions().size());
    }

    @Test
    void touchingTriangularSheetsKeepIndependentOutlines() {
        var a = MoldingVec3.ZERO;
        var b = new MoldingVec3(10, 0, 0);
        var c = new MoldingVec3(10, 10, 0);
        var d = new MoldingVec3(0, 10, 0);
        var first = new MoldingQuad(a, b, c, a.add(c).scale(0.5), FRONT, true);
        var second = new MoldingQuad(a, c, d, a.add(d).scale(0.5), FRONT, true);
        var adapted = MoldedPlasticSurfaceAdapter.adaptWithLayout(List.of(first, second));
        assertEquals(2, adapted.surfaces().size());
        assertTrue(adapted.surfaces().stream().allMatch(face -> face.outline().size() == 3));
        var sheet = MoldedPlasticMeshRenderer.PreparedMesh.createVertices(adapted.surfaces(), adapted.textureLayout(), true);
        assertEquals(4 * 4 * STRIDE, sheet.length);
    }

    @Test
    void elasticCoresKeepTheirOwnFaceTexturesAndOnlyShrinkSolidParts() {
        var first = MoldingElement.cube("支座", new MoldingVec3(4, 2, 8), new MoldingVec3(40, 8, 28));
        var second = tilt(MoldingElement.cube("支柱", new MoldingVec3(22, 12, 21), new MoldingVec3(26, 36, 27)));
        var sheet = MoldingElement.cube("薄片", new MoldingVec3(20, 10, 20), new MoldingVec3(30, 30, 20));
        var model = EditableMoldingModel.empty().withElements(List.of(first, sheet, second));
        var product = MoldingModelBaker.createManufacturedGeometry(model, 0.96);
        var adapted = MoldedPlasticSurfaceAdapter.adaptWithLayout(product.surfaceMesh());
        var shell = MoldedPlasticMeshRenderer.PreparedMesh.createVertices(adapted.surfaces(), adapted.textureLayout(), false);
        var core = MoldedPlasticMeshRenderer.PreparedMesh.createCoreVertices(shell, product.collisionHulls());
        assertEquals(2, product.collisionHulls().size());
        assertTrue(adapted.surfaces().stream().anyMatch(surface -> surface.doubleSided()));
        assertEquals(shell.length, core.length);
        for (int i = 0; i < shell.length; i += STRIDE) {
            for (int j = 3; j < STRIDE; j++) {
                assertEquals(shell[i + j], core[i + j]);
            }
            assertTrue(core[i] != shell[i] || core[i + 1] != shell[i + 1] || core[i + 2] != shell[i + 2]);
        }
    }

    @Test
    void aTaperedPanelKeepsItsTexelDensityAndTheBackMatchesTheFront() {
        var quad = new MoldingQuad(MoldingVec3.ZERO, new MoldingVec3(24, 0, 0),
            new MoldingVec3(18, 12, 0), new MoldingVec3(6, 12, 0), FRONT, true);
        var quads = List.of(quad);
        var adapted = MoldedPlasticSurfaceAdapter.adaptWithLayout(quads);
        var layout = adapted.textureLayout();
        var vertices = MoldedPlasticMeshRenderer.PreparedMesh.createVertices(adapted.surfaces(), layout, true);
        assertEquals(8 * STRIDE, vertices.length);
        for (int index = 0; index < 4; index++) {
            int a = index * STRIDE;
            int b = (4 + (4 - index) % 4) * STRIDE;
            for (int component : List.of(0, 1, 2, 6, 7)) {
                assertEquals(vertices[a + component], vertices[b + component]);
            }
            assertEquals(-vertices[a + 5], vertices[b + 5]);
        }
        assertEquals(12, (vertices[2 * STRIDE + 6] - vertices[3 * STRIDE + 6]) * layout.atlasWidth(), 1e-5);
        assertEquals(12, Math.abs(vertices[2 * STRIDE + 7] - vertices[7]) * layout.atlasHeight(), 1e-5);
    }

    private static MoldingElement tilt(MoldingElement box) {
        var transform = new MoldingTransform(MoldingVec3.ZERO, new MoldingVec3(27, 18, 38),
            MoldingVec3.ONE, box.transform().pivot());
        return new MoldingElement(box.id(), box.name(), box.groupId(), box.from(), box.to(), transform, true, false);
    }
}
