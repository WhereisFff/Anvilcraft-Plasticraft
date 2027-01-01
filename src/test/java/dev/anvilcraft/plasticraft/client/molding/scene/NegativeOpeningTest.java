package dev.anvilcraft.plasticraft.client.molding.scene;

import dev.anvilcraft.plasticraft.client.molding.editor.MoldingHitTester;
import dev.anvilcraft.plasticraft.client.molding.editor.ViewportRay;
import dev.anvilcraft.plasticraft.molding.bake.MoldingModelBaker;
import dev.anvilcraft.plasticraft.molding.blueprint.MoldingBlueprintCodec;
import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.MoldingElement;
import dev.anvilcraft.plasticraft.molding.model.MoldingTransform;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;
import dev.anvilcraft.plasticraft.molding.type.MoldingChute;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductPreview;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NegativeOpeningTest {
    @Test
    void cauldronKeepsAnOpenBowlAboveSolidFeet() throws Exception {
        var path = "/data/anvilcraftplasticraft/molding/demo/cauldron.json";
        try (var stream = Objects.requireNonNull(getClass().getResourceAsStream(path))) {
            var model = MoldingBlueprintCodec.decode(new String(stream.readAllBytes(), StandardCharsets.UTF_8)).model();
            var baked = MoldingModelBaker.bake(model);
            var preview = MoldingProductPreview.evaluate(model, baked, baked.analysis().minimumMeltMillibuckets());
            assertEquals(MoldingProductTypes.CAULDRON_ID, preview.finalType());
            assertEquals(1, preview.capacity());
            assertTrue(preview.cavityMask().get(24, 20, 24));
            assertTrue(baked.volumeMask().get(16, 16, 16));
            assertFalse(baked.volumeMask().get(24, 16, 24));
            var part = MoldingSceneBuilder.buildModel(1, model, true).parts(EditorDrawPhase.MANUFACTURING_SURFACE).getFirst();
            assertEquals(16 * 16 - 12 * 12, horizontalArea(part, 32), 1e-5);
            assertEquals(12 * 12, horizontalArea(part, 20), 1e-5);
        }
    }

    @Test
    void boreRemainsOpenAcrossBothCubesAndBothLightingPasses() {
        var model = MoldingChute.defaultModel();
        for (var scene : List.of(MoldingSceneBuilder.buildModel(1, model, false),
            MoldingSceneBuilder.buildModel(1, model, true), MoldingSceneBuilder.buildWorldSurfaces(1, model))) {
            var part = scene.parts(EditorDrawPhase.MANUFACTURING_SURFACE).getFirst();
            assertEquals(16 * 16 - 12 * 12, horizontalArea(part, 32), 1e-5);
            assertEquals(12 * 12 - 8 * 8, horizontalArea(part, 31), 1e-5);
            assertEquals(12 * 12 - 8 * 8, horizontalArea(part, 16), 1e-5);
            for (int i = 0; i < part.geometry().size(); i += 4) {
                var face = part.geometry().subList(i, i + 4);
                if (face.stream().allMatch(vertex -> vertex.y() == face.getFirst().y())) {
                    assertTrue(face.stream().allMatch(v -> v.x() <= 20) || face.stream().allMatch(v -> v.x() >= 28)
                        || face.stream().allMatch(v -> v.z() <= 20) || face.stream().allMatch(v -> v.z() >= 28));
                }
            }
        }
    }

    @Test
    void overlappingCutsShareOneFloor() {
        var body = MoldingElement.cube("外壳", MoldingVec3.ZERO, new MoldingVec3(8, 8, 8));
        var first = MoldingElement.cube("左", new MoldingVec3(5, 1, 2), new MoldingVec3(1, 8, 6));
        var second = MoldingElement.cube("右", new MoldingVec3(7, 1, 2), new MoldingVec3(3, 8, 6));
        var model = EditableMoldingModel.empty().withElements(List.of(body, first, second));
        var surface = MoldingSceneBuilder.buildModel(1, model, true).parts(EditorDrawPhase.MANUFACTURING_SURFACE).getFirst();
        assertEquals(40, horizontalArea(surface, 8), 1e-5);
        assertEquals(24, horizontalArea(surface, 1), 1e-5);
    }

    @Test
    void rotatedBoreKeepsItsAreaAndTheSeparateMirroredPart() {
        var turn = new MoldingTransform(MoldingVec3.ZERO, new MoldingVec3(0, 45, 0), MoldingVec3.ONE, MoldingVec3.ZERO);
        var parts = List.of(
            MoldingElement.cube("外壳", MoldingVec3.ZERO, new MoldingVec3(8, 8, 8)),
            MoldingElement.cube("开口", new MoldingVec3(6, 1, 2), new MoldingVec3(2, 8, 6)),
            MoldingElement.cube("独立反向件", new MoldingVec3(11, 1, 0), new MoldingVec3(9, 6, 8))
        );
        var model = EditableMoldingModel.empty().withElements(parts.stream().map(part -> new MoldingElement(
            part.id(), part.name(), part.groupId(), part.from(), part.to(), turn, true, false)).toList());
        var surface = MoldingSceneBuilder.buildModel(1, model, false).parts(EditorDrawPhase.MANUFACTURING_SURFACE).getFirst();
        assertEquals(48, horizontalArea(surface, 8), 1e-4);
        assertEquals(16, horizontalArea(surface, 6), 1e-4);
        var ray = new ViewportRay(new Vector3d(Math.sqrt(32), 12, 0), new Vector3d(0, -1, 0));
        assertEquals(parts.get(1).id(), MoldingHitTester.hitElement(model, ray).orElseThrow().id());
    }

    @Test
    void flushCutWinsPickingRegardlessOfElementOrderAndRecessedCutLeavesLidIntact() {
        var body = MoldingElement.cube("外壳", MoldingVec3.ZERO, new MoldingVec3(8, 8, 8));
        var cut = MoldingElement.cube("内腔", new MoldingVec3(6, 1, 2), new MoldingVec3(2, 8, 6));
        var ray = new ViewportRay(new Vector3d(4, 10, 4), new Vector3d(0, -1, 0));
        for (var parts : List.of(List.of(body, cut), List.of(cut, body))) {
            var model = EditableMoldingModel.empty().withElements(parts);
            assertEquals(cut.id(), MoldingHitTester.hitElement(model, ray).orElseThrow().id());
            var surface = MoldingSceneBuilder.buildModel(1, model, false).parts(EditorDrawPhase.MANUFACTURING_SURFACE).getFirst();
            assertEquals(48, horizontalArea(surface, 8), 1e-5);
            assertEquals(16, horizontalArea(surface, 1), 1e-5);
        }
        var inside = MoldingElement.cube("内腔", cut.from(), new MoldingVec3(2, 7, 6));
        var closed = EditableMoldingModel.empty().withElements(List.of(body, inside));
        assertEquals(body.id(), MoldingHitTester.hitElement(closed, ray).orElseThrow().id());
        var surface = MoldingSceneBuilder.buildModel(1, closed, false).parts(EditorDrawPhase.MANUFACTURING_SURFACE).getFirst();
        assertEquals(64, horizontalArea(surface, 8), 1e-5);
    }

    private static double horizontalArea(EditorScenePart part, int y) {
        double area = 0;
        for (int i = 0; i < part.geometry().size(); i += 4) {
            var face = part.geometry().subList(i, i + 4);
            if (face.stream().anyMatch(vertex -> vertex.y() != y)) {
                continue;
            }
            double twice = 0;
            var previous = face.getLast();
            for (var vertex : face) {
                twice += previous.x() * vertex.z() - previous.z() * vertex.x();
                previous = vertex;
            }
            area += Math.abs(twice) / 2;
        }
        return area;
    }
}
