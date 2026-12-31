package dev.anvilcraft.plasticraft.client.molding.scene;

import dev.anvilcraft.plasticraft.client.molding.editor.MoldingCamera;
import dev.anvilcraft.plasticraft.client.molding.editor.MoldingSelection;
import dev.anvilcraft.plasticraft.client.molding.editor.MoldingTool;
import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.MoldingElement;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MoldingScenePreviewTest {
    private final ArrayDeque<Runnable> tasks = new ArrayDeque<>();
    private final MoldingScenePreview preview = new MoldingScenePreview(this.tasks::add);
    private final MoldingElement cube = MoldingElement.cube("立方体", new MoldingVec3(8, 8, 8), new MoldingVec3(24, 24, 24));
    private final MoldingElement plane = MoldingElement.cube("薄面", new MoldingVec3(30, 8, 8), new MoldingVec3(30, 24, 24));
    private final EditableMoldingModel model = EditableMoldingModel.empty().withElements(List.of(this.cube, this.plane));

    @Test
    void draggingDefersLightingAndDropsStaleCompletionsEvenAtTheSameRevision() {
        var draft = this.model.withElements(List.of(this.cube));
        var first = this.preview.update(1, draft, false);
        assertSame(first, this.preview.update(1, draft, false));
        assertEquals(1, this.tasks.size());
        this.tasks.remove().run();
        var moved = this.preview.update(1, this.model, true);
        assertSame(moved, this.preview.update(1, this.model, true));
        assertTrue(this.tasks.isEmpty());
        assertTrue(moved.parts(EditorDrawPhase.MANUFACTURING_SURFACE).getFirst().ranges().containsKey(this.plane.id()));
        assertSame(moved, this.preview.update(1, this.model, false));
        this.tasks.remove().run();
        var shaded = this.preview.update(1, this.model, false);
        assertNotSame(moved, shaded);
        assertEquals(MoldingSceneBuilder.buildModel(1, this.model, true), shaded);
        assertSame(shaded, this.preview.update(1, this.model, false));
        var synced = this.preview.update(2, this.model, false);
        assertEquals(2, synced.staticRevision());
        assertSame(shaded.parts().getFirst(), synced.parts().getFirst());
        assertTrue(this.tasks.isEmpty());
    }

    @Test
    void rapidChangesAndClosingDoNotAccumulateWork() {
        this.preview.update(1, this.model, false);
        for (int i = 2; i <= 10; i++) {
            this.preview.update(i, this.model.withName("修改 " + i), false);
        }
        assertEquals(1, this.tasks.size());
        this.preview.clear();
        this.tasks.remove().run();
        var reopened = this.preview.update(11, this.model, false);
        assertEquals(11, reopened.staticRevision());
        this.tasks.remove().run();
        assertNotSame(reopened, this.preview.update(11, this.model, false));
        assertTrue(this.tasks.isEmpty());
    }

    @Test
    void hoveringAndOrbitingReuseGeometryWithoutLosingThinFaces() {
        var original = this.preview.update(1, this.model, true);
        var hovered = original.withHover(2, this.plane.id());
        var camera = new MoldingCamera();
        camera.orbit(0.2, 0.1);
        var view = camera.transform(640, 360);
        var center = camera.target();
        var rotated = MoldingSceneBuilder.replaceViewDependent(hovered, 3, this.model,
            new MoldingSelection(List.of(this.plane.id())), MoldingTool.MOVE, center,
            view.worldUnitsPerPixel(center), view.directionToCamera(center), false, true, true, this.cube.id(), null, view);
        var base = original.parts(EditorDrawPhase.MANUFACTURING_SURFACE).getFirst();
        var thin = hovered.parts(EditorDrawPhase.MANUFACTURING_SURFACE).getFirst();
        var solid = rotated.parts(EditorDrawPhase.MANUFACTURING_SURFACE).getFirst();
        assertNull(base.hovered());
        assertSame(base.geometry(), thin.geometry());
        assertSame(base.geometry(), solid.geometry());
        assertEquals(thin.ranges().get(this.plane.id()), thin.hovered());
        assertEquals(solid.ranges().get(this.cube.id()), solid.hovered());
        assertNotEquals(thin.shaderParameters(view), solid.shaderParameters(view));
        assertEquals(thin.hovered().start(), thin.shaderParameters(view).x);
        assertEquals(thin.hovered().end(), thin.shaderParameters(view).y);
        assertEquals(base.geometry(), thin.withHover(null).vertices());
        var edges = rotated.parts(EditorDrawPhase.SELECTION).getFirst();
        assertEquals(List.of(edges), rotated.parts().stream().filter(part -> part.phase().outline()).toList());
        assertNotEquals(rotated.parts(EditorDrawPhase.GIZMO).getFirst().phase().drawState(), edges.phase().drawState());
        var next = camera.transform(1280, 720);
        var resized = MoldingSceneBuilder.replaceViewDependent(rotated, 4, this.model, rotated.selection(), MoldingTool.MOVE,
            center, next.worldUnitsPerPixel(center), next.directionToCamera(center), false, true, true, null, null, next);
        assertSame(edges, resized.parts(EditorDrawPhase.SELECTION).getFirst());
        var invalid = MoldingSceneBuilder.replaceViewDependent(resized, 5, this.model, resized.selection(), MoldingTool.MOVE,
            center, next.worldUnitsPerPixel(center), next.directionToCamera(center), true, true, true, null, null, next);
        assertNotEquals(edges.geometry(), invalid.parts(EditorDrawPhase.SELECTION).getFirst().geometry());
        assertEquals(8, edges.geometry().size());
        assertTrue(edges.geometry().stream().allMatch(vertex -> vertex.x() == this.plane.from().x()));
        assertEquals(edges.shaderParameters(view).z / 2, edges.shaderParameters(camera.transform(1280, 720)).z);
    }
}
