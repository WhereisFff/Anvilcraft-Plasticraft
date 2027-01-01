package dev.anvilcraft.plasticraft.client.molding.scene;

import dev.anvilcraft.plasticraft.client.molding.editor.MoldingAxis;
import dev.anvilcraft.plasticraft.client.molding.editor.MoldingGizmoBasis;
import dev.anvilcraft.plasticraft.client.molding.editor.MoldingGizmoGeometry;
import dev.anvilcraft.plasticraft.client.molding.editor.MoldingSelection;
import dev.anvilcraft.plasticraft.client.molding.editor.MoldingTool;
import dev.anvilcraft.plasticraft.client.molding.editor.ViewportTransform;
import dev.anvilcraft.plasticraft.molding.bake.BakedMoldingModel;
import dev.anvilcraft.plasticraft.molding.bake.MoldingModelBaker;
import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.FaceUv;
import dev.anvilcraft.plasticraft.molding.model.MoldingCoordinateSystem;
import dev.anvilcraft.plasticraft.molding.model.MoldingElement;
import dev.anvilcraft.plasticraft.molding.model.MoldingGroup;
import dev.anvilcraft.plasticraft.molding.model.MoldingModelBounds;
import dev.anvilcraft.plasticraft.molding.model.MoldingTextures;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;
import org.joml.Vector3d;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

public final class MoldingSceneBuilder {
    private static final int FINE_GRID_COLOR = 0xFF343A3F;
    private static final int MAIN_GRID_COLOR = 0xFF69737C;
    private static final int WORKSPACE_OUTLINE_COLOR = 0xFF8A9197;
    private static final int SURFACE_COLOR = 0xFFFFFFFF;
    private static final int HOVER_COLOR = 0x78FFFFFF;
    private static final int SELECTION_COLOR = 0xE8FFD75A;
    private static final int INVALID_COLOR = 0xE8FF4A4A;
    private static final int X_COLOR = 0xFFEC4B4B;
    private static final int Y_COLOR = 0xFF55C86A;
    private static final int Z_COLOR = 0xFF4C83E8;
    private static final int PIVOT_COLOR = 0xD8E7E7E7;
    private static final int OUTER_RING_COLOR = 0xFFFFFFFF;
    private static final double SURFACE_AMBIENT_LIGHT = 0.42D;
    private static final Vector3d SURFACE_LIGHT_DIRECTION = new Vector3d(-0.4D, 0.85D, -0.35D).normalize();
    private static final double FINE_LINE_WIDTH_PIXELS = 0.5D;
    private static final double MAIN_LINE_WIDTH_PIXELS = 0.6D;
    private static final double WORKSPACE_LINE_WIDTH_PIXELS = 0.65D;
    static final float SELECTION_LINE_WIDTH_PIXELS = 0.65f;
    private static final double GROUND_AXIS_WIDTH_PIXELS = 0.75D;
    private static final double WORLD_MAIN_LINE_WIDTH_PIXELS = 1.0D;
    private static final double WORLD_WORKSPACE_LINE_WIDTH_PIXELS = 1.1D;
    private static final double WORLD_GROUND_AXIS_WIDTH_PIXELS = 1.25D;
    private static final double WORLD_UNITS_PER_PIXEL = 0.05D;
    private static final int[][] CUBE_EDGES = {
        {0, 1}, {0, 2}, {0, 4}, {1, 3}, {1, 5}, {2, 3},
        {2, 6}, {3, 7}, {4, 5}, {4, 6}, {5, 7}, {6, 7}
    };
    private MoldingSceneBuilder() {
    }

    public static EditorSceneMesh buildEditor(
        long revision,
        long dynamicRevision,
        EditableMoldingModel model,
        @Nullable BakedMoldingModel baked,
        MoldingSelection selection,
        MoldingTool tool,
        Vector3d gizmoOrigin,
        double gizmoWorldUnitsPerPixel,
        Vector3d cameraDirection,
        boolean invalidPreview,
        boolean showGrid,
        boolean showAxes
    ) {
        return buildEditor(
            revision,
            dynamicRevision,
            model,
            baked,
            selection,
            tool,
            gizmoOrigin,
            gizmoWorldUnitsPerPixel,
            cameraDirection,
            invalidPreview,
            showGrid,
            showAxes,
            null,
            null
        );
    }

    public static EditorSceneMesh buildEditor(
        long revision,
        long dynamicRevision,
        EditableMoldingModel model,
        @Nullable BakedMoldingModel baked,
        MoldingSelection selection,
        MoldingTool tool,
        Vector3d gizmoOrigin,
        double gizmoWorldUnitsPerPixel,
        Vector3d cameraDirection,
        boolean invalidPreview,
        boolean showGrid,
        boolean showAxes,
        @Nullable UUID hoveredElement,
        @Nullable MoldingAxis hoveredGizmoAxis
    ) {
        return buildEditor(
            revision,
            dynamicRevision,
            model,
            baked,
            selection,
            tool,
            gizmoOrigin,
            gizmoWorldUnitsPerPixel,
            cameraDirection,
            invalidPreview,
            showGrid,
            showAxes,
            hoveredElement,
            hoveredGizmoAxis,
            null
        );
    }

    public static EditorSceneMesh buildEditor(
        long revision,
        long dynamicRevision,
        EditableMoldingModel model,
        @Nullable BakedMoldingModel baked,
        MoldingSelection selection,
        MoldingTool tool,
        Vector3d gizmoOrigin,
        double gizmoWorldUnitsPerPixel,
        Vector3d cameraDirection,
        boolean invalidPreview,
        boolean showGrid,
        boolean showAxes,
        @Nullable UUID hoveredElement,
        @Nullable MoldingAxis hoveredGizmoAxis,
        @Nullable ViewportTransform viewportTransform
    ) {
        return buildEditor(
            revision, dynamicRevision, model, baked, selection, tool, gizmoOrigin,
            gizmoWorldUnitsPerPixel, cameraDirection, invalidPreview, showGrid, showAxes,
            hoveredElement, hoveredGizmoAxis, viewportTransform, false
        );
    }

    public static EditorSceneMesh buildEditor(
        long revision,
        long dynamicRevision,
        EditableMoldingModel model,
        @Nullable BakedMoldingModel baked,
        MoldingSelection selection,
        MoldingTool tool,
        Vector3d gizmoOrigin,
        double gizmoWorldUnitsPerPixel,
        Vector3d cameraDirection,
        boolean invalidPreview,
        boolean showGrid,
        boolean showAxes,
        @Nullable UUID hoveredElement,
        @Nullable MoldingAxis hoveredGizmoAxis,
        @Nullable ViewportTransform viewportTransform,
        boolean printingWorkspace
    ) {
        return buildEditorScene(
            revision,
            dynamicRevision,
            model,
            selection,
            tool,
            gizmoOrigin,
            gizmoWorldUnitsPerPixel,
            cameraDirection,
            invalidPreview,
            showGrid,
            showAxes,
            hoveredElement,
            hoveredGizmoAxis,
            viewportTransform,
            buildModel(revision, model, true),
            printingWorkspace
        );
    }

    private static EditorSceneMesh buildEditorScene(
        long revision,
        long dynamicRevision,
        EditableMoldingModel model,
        MoldingSelection selection,
        MoldingTool tool,
        Vector3d gizmoOrigin,
        double gizmoWorldUnitsPerPixel,
        Vector3d cameraDirection,
        boolean invalidPreview,
        boolean showGrid,
        boolean showAxes,
        @Nullable UUID hoveredElement,
        @Nullable MoldingAxis hoveredGizmoAxis,
        @Nullable ViewportTransform viewportTransform,
        EditorSceneMesh source,
        boolean printingWorkspace
    ) {
        SceneAccumulators scene = new SceneAccumulators(
            cameraDirection,
            gizmoWorldUnitsPerPixel,
            viewportTransform
        );
        if (showGrid) {
            Vector3d workspaceDirectionToCamera = viewportTransform == null
                ? cameraDirection
                : viewportTransform.directionToCamera(new Vector3d(24.0D, 24.0D, 24.0D));
            addFineGrid(scene.accumulator(EditorDrawPhase.FINE_GRID), gizmoWorldUnitsPerPixel);
            addEditorGrid(
                scene.accumulator(EditorDrawPhase.MAIN_GRID),
                gizmoWorldUnitsPerPixel,
                workspaceBounds(printingWorkspace)
            );
            addWorkspaceOutline(
                scene.accumulator(EditorDrawPhase.WORKSPACE_OUTLINE),
                workspaceDirectionToCamera,
                gizmoWorldUnitsPerPixel,
                viewportTransform,
                workspaceBounds(printingWorkspace)
            );
        }
        if (showAxes) addGroundAxes(scene.accumulator(EditorDrawPhase.MAIN_GRID), gizmoWorldUnitsPerPixel);
        boolean reuseSelection = source.selection().equals(selection) && source.invalid() == invalidPreview;
        if (!selection.isEmpty() && !reuseSelection) {
            int color = invalidPreview ? INVALID_COLOR : SELECTION_COLOR;
            addSelection(scene.accumulator(EditorDrawPhase.SELECTION), model, selection, color);
        }
        if (!selection.isEmpty()) {
            addGizmo(
                scene.accumulator(EditorDrawPhase.GIZMO),
                gizmoOrigin,
                tool,
                MoldingGizmoBasis.forSelection(model, selection, tool),
                gizmoWorldUnitsPerPixel,
                cameraDirection,
                hoveredGizmoAxis
            );
        }
        List<EditorScenePart> parts = new ArrayList<>();
        for (EditorScenePart part : source.parts()) {
            if (part.phase() == EditorDrawPhase.MANUFACTURING_SURFACE) {
                parts.add(part.withHover(hoveredElement));
            } else if (part.phase() == EditorDrawPhase.SELECTION && reuseSelection) {
                parts.add(part);
            }
        }
        parts.addAll(scene.build(revision, dynamicRevision).parts());
        parts.sort(java.util.Comparator.comparing(EditorScenePart::phase));
        return new EditorSceneMesh(revision, dynamicRevision, parts, selection, invalidPreview);
    }

    public static EditorSceneMesh replaceViewDependent(
        EditorSceneMesh previous,
        long dynamicRevision,
        EditableMoldingModel model,
        MoldingSelection selection,
        MoldingTool tool,
        Vector3d gizmoOrigin,
        double gizmoWorldUnitsPerPixel,
        Vector3d cameraDirection,
        boolean invalidPreview,
        boolean showGrid,
        boolean showAxes,
        @Nullable UUID hoveredElement,
        @Nullable MoldingAxis hoveredGizmoAxis,
        @Nullable ViewportTransform viewportTransform
    ) {
        return replaceViewDependent(
            previous, dynamicRevision, model, selection, tool, gizmoOrigin, gizmoWorldUnitsPerPixel,
            cameraDirection, invalidPreview, showGrid, showAxes, hoveredElement, hoveredGizmoAxis,
            viewportTransform, false
        );
    }

    public static EditorSceneMesh replaceViewDependent(
        EditorSceneMesh previous,
        long dynamicRevision,
        EditableMoldingModel model,
        MoldingSelection selection,
        MoldingTool tool,
        Vector3d gizmoOrigin,
        double gizmoWorldUnitsPerPixel,
        Vector3d cameraDirection,
        boolean invalidPreview,
        boolean showGrid,
        boolean showAxes,
        @Nullable UUID hoveredElement,
        @Nullable MoldingAxis hoveredGizmoAxis,
        @Nullable ViewportTransform viewportTransform,
        boolean printingWorkspace
    ) {
        return buildEditorScene(
            previous.staticRevision(),
            dynamicRevision,
            model,
            selection,
            tool,
            gizmoOrigin,
            gizmoWorldUnitsPerPixel,
            cameraDirection,
            invalidPreview,
            showGrid,
            showAxes,
            hoveredElement,
            hoveredGizmoAxis,
            viewportTransform,
            previous,
            printingWorkspace
        );
    }

    /** 模型表面独立于选区，环境光计算完成后可复用当前选区。 */
    static EditorSceneMesh buildModel(long revision, EditableMoldingModel model, boolean occlusion) {
        return buildModel(revision, model, occlusion, () -> false);
    }

    static EditorSceneMesh buildModel(
        long revision, EditableMoldingModel model, boolean occlusion, BooleanSupplier cancelled
    ) {
        var scene = new SceneAccumulators(new Vector3d(0, 0, 1), WORLD_UNITS_PER_PIXEL, null);
        addSourceSurfaces(scene, model, true, occlusion, cancelled);
        return scene.build(revision, 0);
    }

    public static EditorSceneMesh buildWorldProjection(long revision, EditableMoldingModel model) {
        return buildWorldProjection(revision, model, new Vector3d(1.0D, 1.0D, -1.0D));
    }

    public static EditorSceneMesh buildWorldProjection(
        long revision,
        EditableMoldingModel model,
        Vector3d directionToCamera
    ) {
        List<EditorScenePart> parts = new ArrayList<>();
        parts.addAll(buildWorldSurfaces(revision, model).parts());
        parts.addAll(buildWorldGuides(directionToCamera).parts());
        return new EditorSceneMesh(revision, 0L, parts);
    }

    public static EditorSceneMesh buildWorldGuides(Vector3d directionToCamera) {
        return buildWorldGuides(directionToCamera, WORLD_UNITS_PER_PIXEL);
    }

    public static EditorSceneMesh buildWorldGuides(
        Vector3d directionToCamera,
        double worldUnitsPerPixel
    ) {
        return buildWorldGuides(directionToCamera, worldUnitsPerPixel, null);
    }

    public static EditorSceneMesh buildWorldGuides(
        Vector3d directionToCamera,
        double worldUnitsPerPixel,
        @Nullable Vector3d cameraPosition
    ) {
        return buildWorldGuides(directionToCamera, worldUnitsPerPixel, cameraPosition, false);
    }

    public static EditorSceneMesh buildWorldGuides(
        Vector3d directionToCamera,
        double worldUnitsPerPixel,
        @Nullable Vector3d cameraPosition,
        boolean printingWorkspace
    ) {
        double pixelScale = Math.max(1.0E-5D, worldUnitsPerPixel);
        SceneAccumulators scene = new SceneAccumulators(directionToCamera, pixelScale, null);
        addFineGrid(scene.accumulator(EditorDrawPhase.FINE_GRID), pixelScale);
        addEditorGrid(
            scene.accumulator(EditorDrawPhase.MAIN_GRID),
            pixelScale,
            WORLD_MAIN_LINE_WIDTH_PIXELS,
            workspaceBounds(printingWorkspace)
        );
        addGroundAxes(
            scene.accumulator(EditorDrawPhase.MAIN_GRID),
            pixelScale,
            WORLD_GROUND_AXIS_WIDTH_PIXELS
        );
        addWorkspaceOutline(
            scene.accumulator(EditorDrawPhase.WORKSPACE_OUTLINE),
            directionToCamera,
            pixelScale,
            null,
            cameraPosition,
            WORLD_WORKSPACE_LINE_WIDTH_PIXELS,
            workspaceBounds(printingWorkspace)
        );
        return scene.build(0L, 0L);
    }

    public static EditorSceneMesh buildWorldSurfaces(long revision, EditableMoldingModel model) {
        SceneAccumulators scene = new SceneAccumulators(
            new Vector3d(0.0D, 0.0D, 1.0D),
            WORLD_UNITS_PER_PIXEL,
            null
        );
        addSourceSurfaces(scene, model, false, false, () -> false);
        return scene.build(revision, 0L);
    }

    public static EditorSceneMesh replaceGizmo(
        EditorSceneMesh scene,
        long dynamicRevision,
        Vector3d center,
        MoldingTool tool,
        double worldUnitsPerPixel,
        Vector3d cameraDirection
    ) {
        return replaceGizmo(scene, dynamicRevision, center, tool, worldUnitsPerPixel, cameraDirection, null);
    }

    public static EditorSceneMesh replaceGizmo(
        EditorSceneMesh scene,
        long dynamicRevision,
        Vector3d center,
        MoldingTool tool,
        double worldUnitsPerPixel,
        Vector3d cameraDirection,
        @Nullable MoldingAxis hoveredAxis
    ) {
        return replaceGizmo(
            scene,
            dynamicRevision,
            center,
            tool,
            worldUnitsPerPixel,
            cameraDirection,
            hoveredAxis,
            null
        );
    }

    public static EditorSceneMesh replaceGizmo(
        EditorSceneMesh scene,
        long dynamicRevision,
        Vector3d center,
        MoldingTool tool,
        double worldUnitsPerPixel,
        Vector3d cameraDirection,
        @Nullable MoldingAxis hoveredAxis,
        @Nullable ViewportTransform viewportTransform
    ) {
        return replaceGizmo(
            scene,
            dynamicRevision,
            center,
            tool,
            MoldingGizmoBasis.WORLD,
            worldUnitsPerPixel,
            cameraDirection,
            hoveredAxis,
            viewportTransform
        );
    }

    public static EditorSceneMesh replaceGizmo(
        EditorSceneMesh scene,
        long dynamicRevision,
        Vector3d center,
        MoldingTool tool,
        MoldingGizmoBasis basis,
        double worldUnitsPerPixel,
        Vector3d cameraDirection,
        @Nullable MoldingAxis hoveredAxis,
        @Nullable ViewportTransform viewportTransform
    ) {
        List<EditorScenePart> parts = new ArrayList<>(scene.parts().size());
        scene.parts().stream()
            .filter(part -> part.phase() != EditorDrawPhase.GIZMO)
            .forEach(parts::add);
        MeshAccumulator gizmo = new MeshAccumulator(cameraDirection, worldUnitsPerPixel, viewportTransform);
        addGizmo(gizmo, center, tool, basis, worldUnitsPerPixel, cameraDirection, hoveredAxis);
        if (!gizmo.vertices.isEmpty()) {
            parts.add(gizmo.build(EditorDrawPhase.GIZMO));
        }
        return new EditorSceneMesh(scene.staticRevision(), dynamicRevision, parts, scene.selection(), scene.invalid());
    }

    private static void addFineGrid(MeshAccumulator mesh, double worldUnitsPerPixel) {
        double width = FINE_LINE_WIDTH_PIXELS * worldUnitsPerPixel;
        for (int value = 17; value < 32; value++) {
            mesh.segment(
                new Vector3d(value, 16.0D, 16.0D),
                new Vector3d(value, 16.0D, 32.0D),
                width,
                FINE_GRID_COLOR
            );
            mesh.segment(
                new Vector3d(16.0D, 16.0D, value),
                new Vector3d(32.0D, 16.0D, value),
                width,
                FINE_GRID_COLOR
            );
        }
    }

    private static void addEditorGrid(MeshAccumulator mesh, double worldUnitsPerPixel) {
        addEditorGrid(
            mesh, worldUnitsPerPixel, MAIN_LINE_WIDTH_PIXELS,
            MoldingWorkspaceOutline.FULL_BOUNDS
        );
    }

    private static void addEditorGrid(
        MeshAccumulator mesh,
        double worldUnitsPerPixel,
        MoldingModelBounds bounds
    ) {
        addEditorGrid(mesh, worldUnitsPerPixel, MAIN_LINE_WIDTH_PIXELS, bounds);
    }

    private static void addEditorGrid(
        MeshAccumulator mesh,
        double worldUnitsPerPixel,
        double lineWidthPixels,
        MoldingModelBounds bounds
    ) {
        double width = lineWidthPixels * worldUnitsPerPixel;
        double minimumX = bounds.minimum().x();
        double maximumX = bounds.maximum().x();
        double minimumZ = bounds.minimum().z();
        double maximumZ = bounds.maximum().z();
        double[] lines = {
            minimumX,
            MoldingCoordinateSystem.GRID_MIN,
            MoldingCoordinateSystem.GRID_MAX,
            maximumX
        };
        for (double value : lines) {
            mesh.segment(
                new Vector3d(value, 16.0D, minimumZ),
                new Vector3d(value, 16.0D, maximumZ),
                width,
                MAIN_GRID_COLOR
            );
        }
        double[] depthLines = {
            minimumZ,
            MoldingCoordinateSystem.GRID_MIN,
            MoldingCoordinateSystem.GRID_MAX,
            maximumZ
        };
        for (double value : depthLines) {
            mesh.segment(
                new Vector3d(minimumX, 16.0D, value),
                new Vector3d(maximumX, 16.0D, value),
                width,
                MAIN_GRID_COLOR
            );
        }
    }

    private static void addWorkspaceOutline(
        MeshAccumulator mesh,
        Vector3d directionToCamera,
        double worldUnitsPerPixel,
        @Nullable ViewportTransform viewportTransform,
        MoldingModelBounds bounds
    ) {
        addWorkspaceOutline(
            mesh,
            directionToCamera,
            worldUnitsPerPixel,
            viewportTransform,
            null,
            WORKSPACE_LINE_WIDTH_PIXELS,
            bounds
        );
    }

    private static void addWorkspaceOutline(
        MeshAccumulator mesh,
        Vector3d directionToCamera,
        double worldUnitsPerPixel,
        @Nullable ViewportTransform viewportTransform,
        @Nullable Vector3d perspectiveCameraPosition
    ) {
        addWorkspaceOutline(
            mesh,
            directionToCamera,
            worldUnitsPerPixel,
            viewportTransform,
            perspectiveCameraPosition,
            WORKSPACE_LINE_WIDTH_PIXELS,
            MoldingWorkspaceOutline.FULL_BOUNDS
        );
    }

    private static void addWorkspaceOutline(
        MeshAccumulator mesh,
        Vector3d directionToCamera,
        double worldUnitsPerPixel,
        @Nullable ViewportTransform viewportTransform,
        @Nullable Vector3d perspectiveCameraPosition,
        double lineWidthPixels,
        MoldingModelBounds bounds
    ) {
        double width = lineWidthPixels * worldUnitsPerPixel;
        List<MoldingWorkspaceOutline.Edge> edges;
        if (viewportTransform != null) {
            edges = MoldingWorkspaceOutline.silhouetteEdges(
                viewportTransform.position(),
                viewportTransform.perspective(),
                directionToCamera,
                bounds
            );
        } else if (perspectiveCameraPosition != null) {
            edges = MoldingWorkspaceOutline.silhouetteEdges(
                perspectiveCameraPosition,
                true,
                directionToCamera,
                bounds
            );
        } else {
            edges = MoldingWorkspaceOutline.silhouetteEdges(directionToCamera, bounds);
        }
        for (MoldingWorkspaceOutline.Edge edge : edges) {
            mesh.segment(edge.from(), edge.to(), width, WORKSPACE_OUTLINE_COLOR);
        }
    }

    private static MoldingModelBounds workspaceBounds(boolean printingWorkspace) {
        if (!printingWorkspace) return MoldingWorkspaceOutline.FULL_BOUNDS;
        return new MoldingModelBounds(
            new MoldingVec3(
                MoldingModelBounds.PRINTING_WORKSPACE_HORIZONTAL_MIN,
                MoldingModelBounds.PRINTING_WORKSPACE_VERTICAL_MIN,
                MoldingModelBounds.PRINTING_WORKSPACE_HORIZONTAL_MIN
            ),
            new MoldingVec3(
                MoldingModelBounds.PRINTING_WORKSPACE_HORIZONTAL_MAX,
                MoldingModelBounds.PRINTING_WORKSPACE_VERTICAL_MAX,
                MoldingModelBounds.PRINTING_WORKSPACE_HORIZONTAL_MAX
            )
        );
    }

    private static void addGroundAxes(MeshAccumulator mesh, double worldUnitsPerPixel) {
        addGroundAxes(mesh, worldUnitsPerPixel, GROUND_AXIS_WIDTH_PIXELS);
    }

    private static void addGroundAxes(
        MeshAccumulator mesh,
        double worldUnitsPerPixel,
        double lineWidthPixels
    ) {
        Vector3d origin = new Vector3d(
            MoldingCoordinateSystem.ORIGIN.x(),
            MoldingCoordinateSystem.ORIGIN.y() + 0.04D,
            MoldingCoordinateSystem.ORIGIN.z()
        );
        double width = lineWidthPixels * worldUnitsPerPixel;
        mesh.segment(origin, new Vector3d(32.0D, 16.04D, 16.0D), width, X_COLOR);
        mesh.segment(origin, new Vector3d(16.0D, 16.04D, 32.0D), width, Z_COLOR);
    }

    private static void addSelection(MeshAccumulator mesh, EditableMoldingModel model, MoldingSelection selection, int color) {
        Map<UUID, MoldingGroup> groups = model.groupMap();
        for (MoldingElement element : selection.elements(model)) {
            if (!isVisible(element, groups)) {
                continue;
            }
            var vertices = MoldingModelBaker.transformedVertices(groups, element).stream().map(MoldingSceneBuilder::vector).toList();
            if (element.hasVolume()) {
                for (int[] edge : CUBE_EDGES) {
                    mesh.edge(vertices.get(edge[0]), vertices.get(edge[1]), color);
                }
            } else {
                for (int i = 0; i < 4; i++) {
                    mesh.edge(vertices.get(i), vertices.get((i + 1) % 4), color);
                }
            }
        }
    }

    private static void addSourceSurfaces(
        SceneAccumulators scene, EditableMoldingModel model, boolean editor, boolean occlusion, BooleanSupplier cancelled
    ) {
        Map<UUID, MoldingGroup> groups = model.groupMap();
        List<ElementFaces> visible = new ArrayList<>(model.elements().size());
        var bodies = new ArrayList<PreviewCube>();
        var cuts = new ArrayList<PreviewCube>();
        for (MoldingElement element : model.elements()) {
            if (cancelled.getAsBoolean()) {
                throw new CancellationException();
            }
            if (!isVisible(element, groups)) {
                continue;
            }
            List<MoldingVec3> transformed = MoldingModelBaker.transformedVertices(groups, element);
            List<Vector3d> vertices = transformed.stream().map(MoldingSceneBuilder::vector).toList();
            boolean inward = element.hasVolume() ? MoldingModelBaker.hasNegativeOrientation(transformed)
                : MoldingModelBaker.mirroredSheet(element, groups);
            var cube = element.hasVolume() ? new PreviewCube(vertices, inward) : null;
            if (cube != null) {
                (inward ? cuts : bodies).add(cube);
            }
            visible.add(new ElementFaces(element, vertices, inward, cube));
        }
        List<List<Vector3d>> faces = new ArrayList<>();
        for (var shape : visible) {
            if (cancelled.getAsBoolean()) {
                throw new CancellationException();
            }
            var mapping = shape.element.faces();
            if (shape.cube != null) {
                shape.cube.cut(bodies, cuts);
                if (occlusion) {
                    for (int i = 0; i < shape.cube.faces.size(); i++) {
                        if (!mapping.get(i).equals(FaceUv.HIDDEN)) {
                            faces.addAll(shape.cube.faces.get(i).parts);
                        }
                    }
                }
            } else if (occlusion && (!mapping.sheet(shape.element, false, shape.inward).equals(FaceUv.HIDDEN)
                || !mapping.sheet(shape.element, true, shape.inward).equals(FaceUv.HIDDEN))) {
                faces.add(shape.vertices);
            }
        }
        MoldingAmbientOcclusion lighting = occlusion ? new MoldingAmbientOcclusion(faces) : null;
        var atlas = ModelAtlasLayout.of(model.textures());
        for (var shape : visible) {
            if (cancelled.getAsBoolean()) {
                throw new CancellationException();
            }
            MoldingElement element = shape.element;
            MeshAccumulator target = scene.accumulator(editor || element.hasVolume()
                ? EditorDrawPhase.MANUFACTURING_SURFACE
                : EditorDrawPhase.ZERO_THICKNESS_SURFACE);
            target.textures = model.textures();
            target.atlas = atlas;
            int start = target.vertices.size();
            addElementSurface(target, shape, SURFACE_COLOR, lighting, editor);
            if (editor) {
                target.ranges.put(element.id(), new EditorScenePart.Range(start, target.vertices.size()));
            }
        }
    }

    private record ElementFaces(MoldingElement element, List<Vector3d> vertices, boolean inward, @Nullable PreviewCube cube) {
    }

    private static void addElementSurface(
        MeshAccumulator mesh, ElementFaces shape, int color, @Nullable MoldingAmbientOcclusion lighting, boolean editor
    ) {
        List<Vector3d> vertices = shape.vertices;
        if (shape.cube != null) {
            for (int i = 0; i < shape.cube.faces.size(); i++) {
                var face = shape.cube.faces.get(i);
                var uv = shape.element.faces().get(i);
                if (uv.equals(FaceUv.HIDDEN)) {
                    continue;
                }
                for (var polygon : face.parts) {
                    if (polygon == face.corners) {
                        addLitSurface(mesh, polygon.get(0), polygon.get(1), polygon.get(2), polygon.get(3), color, lighting, uv);
                    } else {
                        addCutSurface(mesh, face, polygon, color, lighting, uv);
                    }
                }
            }
            return;
        }
        addLitSurface(mesh, vertices.get(0), vertices.get(1), vertices.get(2), vertices.get(3), color, lighting,
            shape.element.faces().sheet(shape.element, false, shape.inward));
        if (editor || !mesh.textures.isEmpty()) {
            // 零厚度面两侧独立采样并通过背面剔除选择可见侧，遮挡侧不能借用开放侧的亮度。
            addLitSurface(mesh, vertices.get(3), vertices.get(2), vertices.get(1), vertices.get(0), color, lighting,
                shape.element.faces().sheet(shape.element, true, shape.inward));
        }
    }

    // 保留原面坐标系，避免开口两侧的图案被拉伸到各自的裁片上。
    private static void addCutSurface(
        MeshAccumulator mesh, PreviewCube.Face face, List<Vector3d> polygon, int color,
        @Nullable MoldingAmbientOcclusion lighting, FaceUv uv
    ) {
        var origin = face.corners.getFirst();
        var u = new Vector3d(face.corners.get(1)).sub(origin);
        var v = new Vector3d(face.corners.getLast()).sub(origin);
        var horizontal = new Vector3d(v).cross(face.normal);
        var vertical = new Vector3d(face.normal).cross(u);
        horizontal.div(horizontal.dot(u));
        vertical.div(vertical.dot(v));
        int shade = shadeSurface(color, origin, face.corners.get(1), face.corners.get(2));
        var center = new Vector3d();
        polygon.forEach(center::add);
        center.div(polygon.size());
        int first = mesh.vertices.size();
        for (var point : polygon) {
            var delta = new Vector3d(point).sub(origin);
            int tint = lighting == null ? shade : lighting.color(color, new Vector3d(point).lerp(center, 0.005), face.normal);
            mesh.surfaceVertex(point, tint, uv, (float) delta.dot(horizontal), (float) delta.dot(vertical));
        }
        if (polygon.size() != 4) {
            var ring = List.copyOf(mesh.vertices.subList(first, mesh.vertices.size()));
            mesh.vertices.subList(first, mesh.vertices.size()).clear();
            for (int i = 2; i < ring.size(); i++) {
                mesh.vertices.add(ring.getFirst());
                mesh.vertices.add(ring.get(i - 1));
                mesh.vertices.add(ring.get(i));
                mesh.vertices.add(ring.get(i));
            }
        }
    }

    private static void addLitSurface(
        MeshAccumulator mesh,
        Vector3d first,
        Vector3d second,
        Vector3d third,
        Vector3d fourth,
        int color,
        @Nullable MoldingAmbientOcclusion lighting,
        FaceUv face
    ) {
        if (face.texture() == FaceUv.HIDDEN.texture()) {
            return;
        }
        if (lighting == null) {
            int shaded = shadeSurface(color, first, second, third);
            mesh.surfaceVertex(first, shaded, face, 0, 0);
            mesh.surfaceVertex(second, shaded, face, 1, 0);
            mesh.surfaceVertex(third, shaded, face, 1, 1);
            mesh.surfaceVertex(fourth, shaded, face, 0, 1);
            return;
        }
        Vector3d u = new Vector3d(second).sub(first);
        Vector3d v = new Vector3d(fourth).sub(first);
        Vector3d normal = new Vector3d(u).cross(v);
        if (normal.lengthSquared() < 1e-12) {
            mesh.quad(first, second, third, fourth, color);
            return;
        }
        normal.normalize();
        int columns = lighting.subdivisions(u.length());
        int rows = lighting.subdivisions(v.length());
        Vector3d center = new Vector3d(first).add(second).add(third).add(fourth).mul(0.25);
        Vector3d[][] points = new Vector3d[rows + 1][columns + 1];
        int[][] colors = new int[rows + 1][columns + 1];
        for (int row = 0; row <= rows; row++) {
            for (int column = 0; column <= columns; column++) {
                Vector3d point = new Vector3d(first).fma((double) column / columns, u).fma((double) row / rows, v);
                points[row][column] = point;
                // 边界采样略移向面内，避免相交容差把相邻凸边当成遮挡。
                double distance = point.distance(center);
                Vector3d sample = new Vector3d(point).lerp(center, distance > 0 ? Math.min(0.02 / distance, 1) : 0);
                colors[row][column] = lighting.color(color, sample, normal);
            }
        }
        for (int row = 0; row < rows; row++) {
            for (int column = 0; column < columns; column++) {
                float left = (float) column / columns;
                float right = (float) (column + 1) / columns;
                float top = (float) row / rows;
                float bottom = (float) (row + 1) / rows;
                mesh.surfaceVertex(points[row][column], colors[row][column], face, left, top);
                mesh.surfaceVertex(points[row][column + 1], colors[row][column + 1], face, right, top);
                mesh.surfaceVertex(points[row + 1][column + 1], colors[row + 1][column + 1], face, right, bottom);
                mesh.surfaceVertex(points[row + 1][column], colors[row + 1][column], face, left, bottom);
            }
        }
    }

    private static int shadeSurface(int color, Vector3d first, Vector3d second, Vector3d third) {
        Vector3d normal = new Vector3d(second).sub(first).cross(new Vector3d(third).sub(first));
        if (normal.lengthSquared() < 1.0E-12D) return color;
        double diffuse = Math.max(0.0D, normal.normalize().dot(SURFACE_LIGHT_DIRECTION));
        double brightness = SURFACE_AMBIENT_LIGHT + (1.0D - SURFACE_AMBIENT_LIGHT) * diffuse;
        int alpha = color >>> 24;
        int red = (int) Math.round(((color >> 16) & 0xFF) * brightness);
        int green = (int) Math.round(((color >> 8) & 0xFF) * brightness);
        int blue = (int) Math.round((color & 0xFF) * brightness);
        return alpha << 24 | red << 16 | green << 8 | blue;
    }

    private static boolean isVisible(MoldingElement element, Map<UUID, MoldingGroup> groups) {
        if (!element.visible()) return false;
        MoldingGroup group = element.groupId().map(groups::get).orElse(null);
        while (group != null) {
            if (!group.visible()) return false;
            group = group.parentId().map(groups::get).orElse(null);
        }
        return true;
    }

    private static void addGizmo(
        MeshAccumulator mesh,
        Vector3d center,
        MoldingTool tool,
        MoldingGizmoBasis basis,
        double worldUnitsPerPixel,
        Vector3d cameraDirection,
        @Nullable MoldingAxis hoveredAxis
    ) {
        switch (tool) {
            case NONE -> {
            }
            case MOVE, PIVOT -> addMoveGizmo(mesh, center, worldUnitsPerPixel, hoveredAxis);
            case SCALE -> addScaleGizmo(mesh, center, basis, worldUnitsPerPixel, hoveredAxis);
            case ROTATE -> addRotateGizmo(mesh, center, worldUnitsPerPixel, cameraDirection, hoveredAxis);
            case MIRROR -> addMirrorGizmo(mesh, center, worldUnitsPerPixel, hoveredAxis);
        }
    }

    private static void addMoveGizmo(
        MeshAccumulator mesh,
        Vector3d center,
        double worldUnitsPerPixel,
        @Nullable MoldingAxis hoveredAxis
    ) {
        double length = MoldingGizmoGeometry.axisLength(worldUnitsPerPixel);
        double arrowLength = MoldingGizmoGeometry.arrowLength(worldUnitsPerPixel);
        for (MoldingAxis axis : MoldingAxis.values()) {
            addMoveAxis(mesh, center, axis, length, arrowLength, worldUnitsPerPixel, axisColor(axis));
            if (axis == hoveredAxis) {
                addMoveAxis(mesh, center, axis, length, arrowLength, worldUnitsPerPixel, HOVER_COLOR);
            }
        }
    }

    private static void addMoveAxis(
        MeshAccumulator mesh,
        Vector3d center,
        MoldingAxis axis,
        double length,
        double arrowLength,
        double worldUnitsPerPixel,
        int color
    ) {
        Vector3d direction = axis.vector();
        Vector3d base = new Vector3d(direction).mul(length - arrowLength).add(center);
        Vector3d tip = new Vector3d(direction).mul(length).add(center);
        mesh.segment(center, base, MoldingGizmoGeometry.shaftWidth(worldUnitsPerPixel), color);
        mesh.pyramid(base, tip, MoldingGizmoGeometry.arrowRadius(worldUnitsPerPixel), color);
    }

    private static void addScaleGizmo(
        MeshAccumulator mesh,
        Vector3d center,
        MoldingGizmoBasis basis,
        double worldUnitsPerPixel,
        @Nullable MoldingAxis hoveredAxis
    ) {
        double length = MoldingGizmoGeometry.axisLength(worldUnitsPerPixel);
        double halfSize = MoldingGizmoGeometry.handleHalfSize(worldUnitsPerPixel);
        for (MoldingAxis axis : MoldingAxis.values()) {
            Vector3d direction = basis.direction(axis);
            addScaleAxis(mesh, center, direction, length, halfSize, worldUnitsPerPixel, axisColor(axis));
            if (axis == hoveredAxis) {
                addScaleAxis(mesh, center, direction, length, halfSize, worldUnitsPerPixel, HOVER_COLOR);
            }
        }
    }

    private static void addScaleAxis(
        MeshAccumulator mesh,
        Vector3d center,
        Vector3d direction,
        double length,
        double halfSize,
        double worldUnitsPerPixel,
        int color
    ) {
        Vector3d offset = new Vector3d(direction).mul(length);
        Vector3d negative = new Vector3d(center).sub(offset);
        Vector3d positive = new Vector3d(center).add(offset);
        mesh.segment(negative, positive, MoldingGizmoGeometry.shaftWidth(worldUnitsPerPixel), color);
        mesh.box(
            new Vector3d(negative).sub(halfSize, halfSize, halfSize),
            new Vector3d(negative).add(halfSize, halfSize, halfSize),
            color
        );
        mesh.box(
            new Vector3d(positive).sub(halfSize, halfSize, halfSize),
            new Vector3d(positive).add(halfSize, halfSize, halfSize),
            color
        );
    }

    private static void addRotateGizmo(
        MeshAccumulator mesh,
        Vector3d center,
        double worldUnitsPerPixel,
        Vector3d cameraDirection,
        @Nullable MoldingAxis hoveredAxis
    ) {
        mesh.sphere(center, MoldingGizmoGeometry.pivotRadius(worldUnitsPerPixel), PIVOT_COLOR);
        double radius = MoldingGizmoGeometry.ringRadius(worldUnitsPerPixel);
        for (MoldingAxis axis : MoldingAxis.values()) {
            addRotationAxis(mesh, center, axis, radius, worldUnitsPerPixel, cameraDirection, axisColor(axis));
            if (axis == hoveredAxis) {
                addRotationAxis(mesh, center, axis, radius, worldUnitsPerPixel, cameraDirection, HOVER_COLOR);
            }
        }
        addViewRing(mesh, center, worldUnitsPerPixel, cameraDirection);
    }

    private static void addRotationAxis(
        MeshAccumulator mesh,
        Vector3d center,
        MoldingAxis axis,
        double radius,
        double worldUnitsPerPixel,
        Vector3d cameraDirection,
        int color
    ) {
        for (int segment = 0; segment < MoldingGizmoGeometry.RING_SEGMENTS; segment++) {
            double startAngle = Math.TAU * segment / MoldingGizmoGeometry.RING_SEGMENTS;
            double endAngle = Math.TAU * (segment + 1) / MoldingGizmoGeometry.RING_SEGMENTS;
            Vector3d start = MoldingGizmoGeometry.ringPoint(center, axis, radius, startAngle);
            Vector3d end = MoldingGizmoGeometry.ringPoint(center, axis, radius, endAngle);
            Vector3d midpoint = new Vector3d(start).add(end).mul(0.5D);
            if (!MoldingGizmoGeometry.isFrontFacing(midpoint, center, cameraDirection)) continue;
            mesh.segment(start, end, MoldingGizmoGeometry.ringWidth(worldUnitsPerPixel), color);
        }
    }

    private static void addViewRing(
        MeshAccumulator mesh,
        Vector3d center,
        double worldUnitsPerPixel,
        Vector3d cameraDirection
    ) {
        double radius = MoldingGizmoGeometry.outerRingRadius(worldUnitsPerPixel);
        for (int segment = 0; segment < MoldingGizmoGeometry.RING_SEGMENTS; segment++) {
            double startAngle = Math.TAU * segment / MoldingGizmoGeometry.RING_SEGMENTS;
            double endAngle = Math.TAU * (segment + 1) / MoldingGizmoGeometry.RING_SEGMENTS;
            mesh.segment(
                MoldingGizmoGeometry.viewRingPoint(center, cameraDirection, radius, startAngle),
                MoldingGizmoGeometry.viewRingPoint(center, cameraDirection, radius, endAngle),
                MoldingGizmoGeometry.outerRingWidth(worldUnitsPerPixel),
                OUTER_RING_COLOR
            );
        }
    }

    private static void addMirrorGizmo(
        MeshAccumulator mesh,
        Vector3d center,
        double worldUnitsPerPixel,
        @Nullable MoldingAxis hoveredAxis
    ) {
        double length = MoldingGizmoGeometry.axisLength(worldUnitsPerPixel);
        for (MoldingAxis axis : MoldingAxis.values()) {
            addMirrorAxis(mesh, center, axis, length, worldUnitsPerPixel, axisColor(axis));
            if (axis == hoveredAxis) {
                addMirrorAxis(mesh, center, axis, length, worldUnitsPerPixel, HOVER_COLOR);
            }
        }
    }

    private static void addMirrorAxis(
        MeshAccumulator mesh,
        Vector3d center,
        MoldingAxis axis,
        double length,
        double worldUnitsPerPixel,
        int color
    ) {
        Vector3d tip = axis.vector().mul(length).add(center);
        mesh.segment(center, tip, MoldingGizmoGeometry.shaftWidth(worldUnitsPerPixel), color);
        mesh.diamond(tip, axis.vector(), MoldingGizmoGeometry.mirrorRadius(worldUnitsPerPixel), color);
    }

    private static int axisColor(MoldingAxis axis) {
        return switch (axis) {
            case X -> X_COLOR;
            case Y -> Y_COLOR;
            case Z -> Z_COLOR;
        };
    }

    private static Vector3d vector(MoldingVec3 value) {
        return new Vector3d(value.x(), value.y(), value.z());
    }

    private static final class SceneAccumulators {
        private final Map<EditorDrawPhase, MeshAccumulator> accumulators = new EnumMap<>(EditorDrawPhase.class);
        private final Vector3d directionToCamera;
        private final double fallbackWorldUnitsPerPixel;
        @Nullable
        private final ViewportTransform viewportTransform;

        private SceneAccumulators(
            Vector3d directionToCamera,
            double fallbackWorldUnitsPerPixel,
            @Nullable ViewportTransform viewportTransform
        ) {
            this.directionToCamera = new Vector3d(directionToCamera);
            this.fallbackWorldUnitsPerPixel = fallbackWorldUnitsPerPixel;
            this.viewportTransform = viewportTransform;
        }

        private MeshAccumulator accumulator(EditorDrawPhase phase) {
            return this.accumulators.computeIfAbsent(phase, ignored -> new MeshAccumulator(
                this.directionToCamera,
                this.fallbackWorldUnitsPerPixel,
                this.viewportTransform
            ));
        }

        private EditorSceneMesh build(long staticRevision, long dynamicRevision) {
            List<EditorScenePart> parts = new ArrayList<>();
            for (EditorDrawPhase phase : EditorDrawPhase.values()) {
                MeshAccumulator accumulator = this.accumulators.get(phase);
                if (accumulator != null && !accumulator.vertices.isEmpty()) {
                    parts.add(accumulator.build(phase));
                }
            }
            return new EditorSceneMesh(staticRevision, dynamicRevision, parts);
        }
    }

    private static final class MeshAccumulator {
        private final List<EditorVertex> vertices = new ArrayList<>();
        private MoldingTextures textures = MoldingTextures.EMPTY;
        private ModelAtlasLayout atlas = ModelAtlasLayout.EMPTY;
        private final Map<UUID, EditorScenePart.Range> ranges = new HashMap<>();
        private final Vector3d fallbackDirectionToCamera;
        private final double fallbackWorldUnitsPerPixel;
        @Nullable
        private final ViewportTransform viewportTransform;

        private MeshAccumulator(
            Vector3d fallbackDirectionToCamera,
            double fallbackWorldUnitsPerPixel,
            @Nullable ViewportTransform viewportTransform
        ) {
            this.fallbackDirectionToCamera = new Vector3d(fallbackDirectionToCamera);
            this.fallbackWorldUnitsPerPixel = fallbackWorldUnitsPerPixel;
            this.viewportTransform = viewportTransform;
        }

        private void quad(Vector3d first, Vector3d second, Vector3d third, Vector3d fourth, int color) {
            this.quad(first, color, second, color, third, color, fourth, color);
        }

        private void quad(
            Vector3d first,
            int firstColor,
            Vector3d second,
            int secondColor,
            Vector3d third,
            int thirdColor,
            Vector3d fourth,
            int fourthColor
        ) {
            this.vertices.add(vertex(first, firstColor));
            this.vertices.add(vertex(second, secondColor));
            this.vertices.add(vertex(third, thirdColor));
            this.vertices.add(vertex(fourth, fourthColor));
        }

        private void surfaceVertex(Vector3d point, int color, FaceUv face, float x, float y) {
            float u = face.u(x, y);
            float v = face.v(x, y);
            this.vertices.add(new EditorVertex((float) point.x, (float) point.y, (float) point.z, color,
                this.atlas.u(face.texture(), u), this.atlas.v(face.texture(), v)));
        }

        private void edge(Vector3d from, Vector3d to, int color) {
            if (from.distanceSquared(to) >= 1e-12) {
                this.vertices.add(vertex(from, color));
                this.vertices.add(vertex(to, color));
            }
        }

        private void segment(Vector3d start, Vector3d end, double width, int color) {
            Vector3d direction = new Vector3d(end).sub(start);
            if (direction.lengthSquared() < 1.0E-12D) return;
            direction.normalize();
            Vector3d midpoint = new Vector3d(start).add(end).mul(0.5D);
            Vector3d directionToCamera = this.viewportTransform == null
                ? new Vector3d(this.fallbackDirectionToCamera)
                : this.viewportTransform.directionToCamera(midpoint);
            Vector3d side = new Vector3d(direction).cross(directionToCamera);
            if (side.lengthSquared() < 1.0E-12D) {
                Vector3d reference = Math.abs(direction.y) < 0.9D
                    ? new Vector3d(0.0D, 1.0D, 0.0D)
                    : new Vector3d(1.0D, 0.0D, 0.0D);
                side.set(direction).cross(reference);
            }
            double worldUnitsPerPixel = this.viewportTransform == null
                ? this.fallbackWorldUnitsPerPixel
                : this.viewportTransform.worldUnitsPerPixel(midpoint);
            double linePixels = Math.max(
                0.35D,
                width / Math.max(1.0E-9D, this.fallbackWorldUnitsPerPixel)
            );
            double halfWidth = linePixels * 0.5D * worldUnitsPerPixel;
            side.normalize();
            Vector3d across = new Vector3d(side).mul(halfWidth);
            Vector3d along = new Vector3d(direction).mul(halfWidth);
            Vector3d extendedStart = new Vector3d(start).sub(along);
            Vector3d extendedEnd = new Vector3d(end).add(along);
            this.quad(
                new Vector3d(extendedStart).sub(across),
                new Vector3d(extendedEnd).sub(across),
                new Vector3d(extendedEnd).add(across),
                new Vector3d(extendedStart).add(across),
                color
            );
        }

        private void pyramid(Vector3d base, Vector3d tip, double radius, int color) {
            Vector3d direction = new Vector3d(tip).sub(base).normalize();
            Vector3d reference = Math.abs(direction.y) < 0.9D
                ? new Vector3d(0.0D, 1.0D, 0.0D)
                : new Vector3d(1.0D, 0.0D, 0.0D);
            Vector3d firstAxis = new Vector3d(direction).cross(reference).normalize(radius);
            Vector3d secondAxis = new Vector3d(direction).cross(firstAxis).normalize(radius);
            Vector3d[] corners = {
                new Vector3d(base).add(firstAxis).add(secondAxis),
                new Vector3d(base).sub(firstAxis).add(secondAxis),
                new Vector3d(base).sub(firstAxis).sub(secondAxis),
                new Vector3d(base).add(firstAxis).sub(secondAxis)
            };
            this.quad(corners[3], corners[2], corners[1], corners[0], color);
            for (int index = 0; index < corners.length; index++) {
                Vector3d first = corners[index];
                Vector3d second = corners[(index + 1) % corners.length];
                this.quad(first, second, tip, tip, color);
            }
        }

        private void diamond(Vector3d center, Vector3d normal, double radius, int color) {
            Vector3d direction = new Vector3d(normal).normalize();
            Vector3d reference = Math.abs(direction.y) < 0.9D
                ? new Vector3d(0.0D, 1.0D, 0.0D)
                : new Vector3d(1.0D, 0.0D, 0.0D);
            Vector3d firstAxis = new Vector3d(direction).cross(reference).normalize(radius);
            Vector3d secondAxis = new Vector3d(direction).cross(firstAxis).normalize(radius);
            this.quad(
                new Vector3d(center).add(firstAxis),
                new Vector3d(center).add(secondAxis),
                new Vector3d(center).sub(firstAxis),
                new Vector3d(center).sub(secondAxis),
                color
            );
        }

        private void sphere(Vector3d center, double radius, int color) {
            int latitudeSegments = 6;
            int longitudeSegments = 12;
            for (int latitude = 0; latitude < latitudeSegments; latitude++) {
                double firstLatitude = -Math.PI * 0.5D + Math.PI * latitude / latitudeSegments;
                double secondLatitude = -Math.PI * 0.5D + Math.PI * (latitude + 1) / latitudeSegments;
                for (int longitude = 0; longitude < longitudeSegments; longitude++) {
                    double firstLongitude = Math.TAU * longitude / longitudeSegments;
                    double secondLongitude = Math.TAU * (longitude + 1) / longitudeSegments;
                    this.quad(
                        spherePoint(center, radius, firstLatitude, firstLongitude),
                        spherePoint(center, radius, firstLatitude, secondLongitude),
                        spherePoint(center, radius, secondLatitude, secondLongitude),
                        spherePoint(center, radius, secondLatitude, firstLongitude),
                        color
                    );
                }
            }
        }

        private static Vector3d spherePoint(Vector3d center, double radius, double latitude, double longitude) {
            double horizontal = Math.cos(latitude) * radius;
            return new Vector3d(center).add(
                Math.cos(longitude) * horizontal,
                Math.sin(latitude) * radius,
                Math.sin(longitude) * horizontal
            );
        }

        private void box(Vector3d min, Vector3d max, int color) {
            Vector3d[] corners = {
                new Vector3d(min.x, min.y, min.z), new Vector3d(max.x, min.y, min.z),
                new Vector3d(max.x, max.y, min.z), new Vector3d(min.x, max.y, min.z),
                new Vector3d(min.x, min.y, max.z), new Vector3d(max.x, min.y, max.z),
                new Vector3d(max.x, max.y, max.z), new Vector3d(min.x, max.y, max.z)
            };
            this.quad(corners[0], corners[3], corners[2], corners[1], color);
            this.quad(corners[4], corners[5], corners[6], corners[7], color);
            this.quad(corners[0], corners[4], corners[7], corners[3], color);
            this.quad(corners[1], corners[2], corners[6], corners[5], color);
            this.quad(corners[0], corners[1], corners[5], corners[4], color);
            this.quad(corners[3], corners[7], corners[6], corners[2], color);
        }

        private EditorScenePart build(EditorDrawPhase phase) {
            return new EditorScenePart(phase, this.vertices, this.ranges, null, this.textures);
        }

        private static EditorVertex vertex(Vector3d value, int color) {
            return new EditorVertex((float) value.x, (float) value.y, (float) value.z, color);
        }
    }
}
