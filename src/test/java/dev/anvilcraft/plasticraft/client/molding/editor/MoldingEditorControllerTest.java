package dev.anvilcraft.plasticraft.client.molding.editor;

import dev.anvilcraft.plasticraft.client.molding.scene.EditorDrawPhase;
import dev.anvilcraft.plasticraft.client.molding.scene.EditorSceneMesh;
import dev.anvilcraft.plasticraft.client.molding.scene.EditorVertex;
import dev.anvilcraft.plasticraft.client.molding.scene.MoldingSceneBuilder;
import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.MoldingCommand;
import dev.anvilcraft.plasticraft.molding.model.MoldingElement;
import dev.anvilcraft.plasticraft.molding.model.MoldingGroup;
import dev.anvilcraft.plasticraft.molding.model.MoldingTransform;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MoldingEditorControllerTest {
    @Test
    void cutAndPasteInsideFullGroupHierarchy() {
        List<MoldingGroup> groups = new ArrayList<>();
        for (int i = 0; i < EditableMoldingModel.MAX_GROUPS; i++) {
            groups.add(group(MoldingTransform.IDENTITY, i == 1 ? Optional.of(groups.getFirst().id()) : Optional.empty()));
        }
        MoldingElement cube = cube().withGroup(Optional.of(groups.get(1).id()));
        var model = EditableMoldingModel.empty().withGroups(groups).withElements(List.of(cube));
        List<MoldingCommand> commands = new ArrayList<>();
        var editor = new MoldingEditorController(model, 0, true, (revision, command) -> commands.add(command));
        editor.select(cube.id(), false);
        assertTrue(editor.cutSelection());
        var cut = commands.removeFirst().apply(model);
        assertTrue(cut.elements().isEmpty());
        editor.syncAuthoritative(cut, 1, true);
        assertTrue(editor.paste());
        var pasted = commands.removeFirst().apply(cut);
        assertEquals(groups, pasted.groups());
        assertEquals(cube.groupId(), pasted.elements().getFirst().groupId());
        assertNotEquals(cube.id(), pasted.elements().getFirst().id());

        editor.syncAuthoritative(pasted, 2, true);
        editor.select(groups.get(1).id(), false);
        editor.copySelection();
        assertFalse(editor.paste());
        assertTrue(commands.isEmpty());
        assertTrue(editor.cutSelection());
        var cutGroup = commands.removeFirst().apply(pasted);
        editor.syncAuthoritative(cutGroup, 3, true);
        assertTrue(editor.paste());
        var restored = commands.removeFirst().apply(cutGroup);
        assertEquals(groups.size(), restored.groups().size());
        assertEquals(Optional.of(groups.getFirst().id()), restored.groups().getLast().parentId());
        assertEquals(Optional.of(restored.groups().getLast().id()), restored.elements().getFirst().groupId());
    }

    @Test
    void mirroredFacesKeepOrientationThroughNegativeParentScale() {
        for (int direction : new int[]{1, -1}) {
            var transform = new MoldingTransform(MoldingVec3.ZERO, MoldingVec3.ZERO, new MoldingVec3(direction, 1, 1), MoldingVec3.ONE);
            MoldingGroup group = group(transform, Optional.empty());
            MoldingElement cube = cube().withGroup(Optional.of(group.id()));
            var model = EditableMoldingModel.empty().withGroups(List.of(group)).withElements(List.of(cube));
            List<MoldingCommand> commands = new ArrayList<>();
            var editor = new MoldingEditorController(model, 0, true, (revision, command) -> commands.add(command));
            editor.select(cube.id(), false);
            for (int mirror = 0; mirror <= 2; mirror++) {
                if (mirror > 0) {
                    assertTrue(editor.mirror(MoldingAxis.X));
                    model = commands.removeFirst().apply(model);
                    editor.syncAuthoritative(model, mirror, true);
                }
                var mesh = MoldingSceneBuilder.buildWorldSurfaces(mirror, model);
                var part = mesh.parts(EditorDrawPhase.MANUFACTURING_SURFACE).getFirst();
                var indices = part.indices();
                assertFalse(part.vertices().isEmpty());
                for (int index = 0; index < indices.length; index += 4) {
                    Vector3d a = vector(part.vertices().get(indices[index]));
                    Vector3d b = vector(part.vertices().get(indices[index + 1]));
                    Vector3d c = vector(part.vertices().get(indices[index + 2]));
                    Vector3d normal = b.sub(a).cross(c.sub(a));
                    assertTrue(direction * normal.dot(a.sub(1, 1, 1)) > 0);
                }
            }
        }
    }

    @Test
    void hoverTintsOnlyTheVisibleElementWithoutAddingFaces() {
        var cube = MoldingElement.cube("Cube", new MoldingVec3(16, 16, 16), new MoldingVec3(32, 20, 32));
        var plane = MoldingElement.cube("Plane", new MoldingVec3(36, 16, 16), new MoldingVec3(36, 28, 32));
        var model = EditableMoldingModel.empty().withElements(List.of(cube, plane));
        var camera = new MoldingCamera();
        var original = scene(model, camera, null, null);
        var hovered = scene(model, camera, null, cube.id());
        var surface = hovered.parts(EditorDrawPhase.MANUFACTURING_SURFACE).getFirst();
        var base = original.parts(EditorDrawPhase.MANUFACTURING_SURFACE).getFirst();
        assertArrayEquals(base.indices(), surface.indices());
        assertEquals(original.parts().stream().mapToInt(part -> part.vertices().size()).sum(),
            hovered.parts().stream().mapToInt(part -> part.vertices().size()).sum());
        var entered = scene(model, camera, original, cube.id());
        assertEquals(surface.vertices(), entered.parts(EditorDrawPhase.MANUFACTURING_SURFACE).getFirst().vertices());
        var outline = original.parts(EditorDrawPhase.SOURCE_OUTLINE).getFirst().vertices();
        var tintedOutline = entered.parts(EditorDrawPhase.SOURCE_OUTLINE).getFirst().vertices();
        assertNotEquals(outline, tintedOutline);
        var exited = scene(model, camera, entered, null);
        assertEquals(outline, exited.parts(EditorDrawPhase.SOURCE_OUTLINE).getFirst().vertices());

        camera.orbit(0.8, -0.3);
        var rotated = scene(model, camera, hovered, cube.id());
        assertSame(surface, rotated.parts(EditorDrawPhase.MANUFACTURING_SURFACE).getFirst());
        camera.setPreset(MoldingViewPreset.FRONT);
        var switched = scene(model, camera, rotated, plane.id());
        var other = switched.parts(EditorDrawPhase.MANUFACTURING_SURFACE).getFirst();
        for (int i = 0; i < base.vertices().size(); i++) {
            EditorVertex vertex = base.vertices().get(i);
            EditorVertex tinted = surface.vertices().get(i);
            EditorVertex next = other.vertices().get(i);
            assertEquals(vector(vertex), vector(tinted));
            assertEquals(vector(vertex), vector(next));
            assertEquals(vertex.x() <= cube.to().x(), tinted.color() != vertex.color());
            assertEquals(vertex.x() == plane.from().x(), next.color() != vertex.color());
        }
        var cleared = scene(model, camera, switched, null);
        assertEquals(base.vertices(), cleared.parts(EditorDrawPhase.MANUFACTURING_SURFACE).getFirst().vertices());
    }

    private static EditorSceneMesh scene(
        EditableMoldingModel model, MoldingCamera camera, @Nullable EditorSceneMesh previous, @Nullable UUID hovered
    ) {
        var view = camera.transform(640, 360);
        var origin = camera.target();
        var direction = view.directionToCamera(origin);
        if (previous == null) {
            return MoldingSceneBuilder.buildEditor(1, 0, model, null, MoldingSelection.EMPTY, MoldingTool.NONE,
                origin, view.worldUnitsPerPixel(), direction, false, false, false, hovered, null, view);
        }
        return MoldingSceneBuilder.replaceViewDependent(previous, previous.dynamicRevision() + 1, model,
            MoldingSelection.EMPTY, MoldingTool.NONE, origin, view.worldUnitsPerPixel(), direction,
            false, false, false, hovered, null, view);
    }

    private static Vector3d vector(EditorVertex vertex) {
        return new Vector3d(vertex.x(), vertex.y(), vertex.z());
    }

    private static MoldingGroup group(MoldingTransform transform, Optional<UUID> parent) {
        return new MoldingGroup(UUID.randomUUID(), "Group", parent, transform, true, false);
    }

    private static MoldingElement cube() {
        return MoldingElement.cube("Cube", MoldingVec3.ZERO, new MoldingVec3(2, 2, 2));
    }
}
