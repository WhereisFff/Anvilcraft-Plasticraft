package dev.anvilcraft.plasticraft.client.renderer;

import dev.anvilcraft.plasticraft.client.molding.scene.ModelAtlasLayout;
import dev.anvilcraft.plasticraft.molding.bake.MoldingModelBaker;
import dev.anvilcraft.plasticraft.molding.machine.MeltLayers;
import dev.anvilcraft.plasticraft.molding.machine.MoldingPrintedGeometry;
import dev.anvilcraft.plasticraft.molding.machine.MoldingPrintingPlan;
import dev.anvilcraft.plasticraft.molding.machine.PrintingPalette;
import dev.anvilcraft.plasticraft.molding.model.CubeFaces;
import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.FaceUv;
import dev.anvilcraft.plasticraft.molding.model.MoldingElement;
import dev.anvilcraft.plasticraft.molding.model.MoldingTextures;
import dev.anvilcraft.plasticraft.molding.model.MoldingTransform;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;
import dev.anvilcraft.plasticraft.molding.product.MoldedPrint;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PrintedMeshTest {
    private static final FaceUv IMAGE = new FaceUv(0, 0, 0, 1, 1, 0);
    private static final MoldingTextures TEXTURES = MoldingTextures.create(
        List.of(new MoldingTextures.Image(2, 2, 1, false, List.of(new MoldingTextures.Frame(0, 1)))),
        List.of(new int[]{0xFFFF0000, 0xFF00FF00, 0xFF0000FF, -1})
    );

    @Test
    void angledHoleKeepsOriginalTexelsThroughoutPrinting() {
        var faces = new CubeFaces(List.of(FaceUv.PLAIN, FaceUv.PLAIN, FaceUv.PLAIN, IMAGE, FaceUv.PLAIN, FaceUv.PLAIN));
        var block = model(new MoldingVec3(16, 16, 16), new MoldingVec3(24, 24, 24), faces);
        var rotation = new MoldingTransform(MoldingVec3.ZERO, new MoldingVec3(0, 30, 0), MoldingVec3.ONE, new MoldingVec3(20, 20, 20));
        var cut = new MoldingElement(UUID.randomUUID(), "切口", Optional.empty(), new MoldingVec3(18, 24, 18),
            new MoldingVec3(22, 16, 22), rotation, true, false);
        var model = block.withElements(List.of(block.elements().getFirst(), cut));
        var baked = MoldingModelBaker.bake(model);
        var geometry = MoldingModelBaker.createManufacturedGeometry(model, 1);
        var uv = FaceUv.unpack(FaceUv.pack(geometry.printFaces()), geometry.printFaces().size());
        var print = new MoldedPrint(PrintingPalette.FULL, TEXTURES, uv);
        var mesh = PrintedMesh.create(print, geometry.surfaceMesh(), List.of(), -1L);
        checkTopTexels(mesh.volume(), 16);
        var plan = MoldingPrintingPlan.create(model, baked);
        var progress = MoldingPrintedGeometry.prepare(model, plan);
        var preview = new PrintingSurface(model, baked, MeltLayers.EMPTY, true);
        for (int step : List.of(plan.size() - 12, plan.size())) {
            progress.advanceTo(step);
            checkTopTexels(preview.parts(step, progress, 0).getFirst().vertices(), 1);
        }
        assertTrue(progress.capTriangles().isEmpty());
    }

    private static void checkTopTexels(float[] vertices, int scale) {
        var layout = ModelAtlasLayout.of(TEXTURES);
        assertTrue(vertices.length > 0);
        for (int i = 0; i < vertices.length; i += 8) {
            assertEquals(24, scale * vertices[i + 1], 1e-5);
            assertEquals(layout.u(0, (scale * vertices[i] - 16) / 8), vertices[i + 6], 1e-5);
            assertEquals(layout.v(0, (scale * vertices[i + 2] - 16) / 8), vertices[i + 7], 1e-5);
        }
    }

    @Test
    void mirroredSheetKeepsTheTopVisibleAndTheBottomHidden() {
        var faces = new CubeFaces(List.of(FaceUv.PLAIN, FaceUv.PLAIN, FaceUv.HIDDEN, IMAGE, FaceUv.PLAIN, FaceUv.PLAIN));
        for (boolean reverse : List.of(false, true)) {
            var from = new MoldingVec3(reverse ? 20 : 16, 16, 16);
            var to = new MoldingVec3(reverse ? 16 : 20, 16, 20);
            var model = model(from, to, faces);
            var geometry = MoldingModelBaker.createManufacturedGeometry(model, 1);
            var print = new MoldedPrint(PrintingPalette.FULL, TEXTURES, geometry.printFaces());
            var mesh = PrintedMesh.create(print, geometry.surfaceMesh(), geometry.collisionHulls(), -1L);
            assertEquals(0, mesh.volume().length);
            assertEquals(0, mesh.core().length);
            assertEquals(32, mesh.sheets().length);
            assertEquals(1, mesh.sheets()[4], "仅上面有贴图的薄片应始终朝上");
        }
    }

    @Test
    void printedCubesRetainPerCornerUvsWhenReversedAndTheCoreUsesTheSameImage() {
        var faces = new CubeFaces(Collections.nCopies(6, IMAGE));
        var layout = ModelAtlasLayout.of(TEXTURES);
        for (boolean reverse : List.of(false, true)) {
            var from = new MoldingVec3(reverse ? 20 : 16, 16, 16);
            var to = new MoldingVec3(reverse ? 16 : 20, 20, 20);
            var model = model(from, to, faces);
            var geometry = MoldingModelBaker.createManufacturedGeometry(model, 1);
            var print = new MoldedPrint(PrintingPalette.RED_BLUE, TEXTURES, geometry.printFaces());
            var mesh = PrintedMesh.create(print, geometry.surfaceMesh(), geometry.collisionHulls(), -1L);
            assertEquals(6 * 32, mesh.volume().length);
            assertEquals(mesh.volume().length, mesh.core().length);
            for (int i = 0; i < mesh.volume().length; i += 8) {
                int vertex = reverse ? 3 - i / 8 % 4 : i / 8 % 4;
                assertEquals(layout.u(0, IMAGE.u(vertex)), mesh.volume()[i + 6]);
                assertEquals(layout.v(0, IMAGE.v(vertex)), mesh.volume()[i + 7]);
                assertEquals(mesh.volume()[i + 6], mesh.core()[i + 6]);
                assertEquals(mesh.volume()[i + 7], mesh.core()[i + 7]);
            }
        }
    }

    @Test
    void opaqueSurfacesAndTranslucentDecorationsKeepSeparateMeshes() {
        var sequence = List.of(new MoldingTextures.Frame(0, 1));
        var image = new MoldingTextures.Image(1, 1, 1, false, sequence);
        var textures = MoldingTextures.create(List.of(image, image), List.of(new int[]{-1}, new int[]{0x804488CC}));
        var window = new FaceUv(1, 0, 0, 1, 1, 0);
        var faces = new CubeFaces(List.of(IMAGE, IMAGE, IMAGE, IMAGE, FaceUv.HIDDEN, window));
        var from = new MoldingVec3(16, 16, 16);
        var to = new MoldingVec3(20, 20, 20);
        var element = new MoldingElement(UUID.randomUUID(), "example", Optional.empty(), from, to,
            MoldingTransform.IDENTITY, true, false, faces);
        var model = new EditableMoldingModel(EditableMoldingModel.CURRENT_FORMAT_VERSION, "example", EditableMoldingModel.NORMAL_TYPE,
            List.of(element), List.of(), textures);
        var source = MoldingModelBaker.createManufacturedGeometry(model, 1);
        var print = new MoldedPrint(PrintingPalette.FULL, textures, source.printFaces());
        var solid = PrintedMesh.create(print, source.surfaceMesh(), source.collisionHulls(), 1);
        var translucent = PrintedMesh.create(print, source.surfaceMesh(), source.collisionHulls(), 2);
        assertEquals(4 * 32, solid.volume().length);
        assertEquals(32, translucent.volume().length);
        assertEquals(solid.volume().length, solid.core().length);
        assertEquals(32, translucent.core().length);
        var baked = MoldingModelBaker.bake(model);
        var plan = MoldingPrintingPlan.create(model, baked);
        var geometry = MoldingPrintedGeometry.prepare(model, plan);
        geometry.advanceTo(plan.size());
        var preview = new PrintingSurface(model, baked, MeltLayers.EMPTY, true);
        var parts = preview.parts(plan.size(), geometry, 2);
        assertEquals(2, parts.size());
        assertEquals(4 * 2 * 32, parts.getFirst().vertices().length);
        assertEquals(2 * 32, parts.getLast().vertices().length);
        assertTrue(parts.getLast().translucent());
    }

    @Test
    void unusedImagesDoNotTurnAPlainCubeIntoAColorPrint() {
        var model = model(new MoldingVec3(16, 16, 16), new MoldingVec3(20, 20, 20), CubeFaces.EMPTY);
        assertTrue(MoldingModelBaker.createManufacturedGeometry(model, 1).printFaces().isEmpty());
    }

    @Test
    void unfinishedFacesUseTheSameTexelsAsTheCompletedPrint() {
        var model = model(new MoldingVec3(16, 16, 16), new MoldingVec3(20, 20, 20),
            new CubeFaces(Collections.nCopies(6, IMAGE)));
        var baked = MoldingModelBaker.bake(model);
        var plan = MoldingPrintingPlan.create(model, baked);
        var geometry = MoldingPrintedGeometry.prepare(model, plan);
        var preview = new PrintingSurface(model, baked, MeltLayers.EMPTY, true);
        var layout = ModelAtlasLayout.of(TEXTURES);
        geometry.advanceTo(1);
        var partial = preview.parts(1, geometry, 0);
        assertSame(partial, preview.parts(1, geometry, 0));
        assertTrue(partial.size() > 1);
        float[] first = partial.getFirst().vertices();
        assertTrue(first.length > 0);
        boolean hasInterior = false;
        for (int i = 0; i < first.length; i += 8) {
            float u = first[i + 6];
            float v = first[i + 7];
            assertTrue(u >= layout.u(0, 0) && u <= layout.u(0, 1));
            assertTrue(v >= layout.v(0, 0) && v <= layout.v(0, 1));
            hasInterior |= u > layout.u(0, 0) && u < layout.u(0, 1);
        }
        assertTrue(hasInterior, "已打印的局部表面必须在原图内按比例采样");
        geometry.advanceTo(plan.size());
        var complete = preview.parts(plan.size(), geometry, 0);
        assertEquals(1, complete.size());
        assertEquals(6 * 2 * 32, complete.getFirst().vertices().length);
    }

    private static EditableMoldingModel model(MoldingVec3 from, MoldingVec3 to, CubeFaces faces) {
        var element = new MoldingElement(UUID.randomUUID(), "example", Optional.empty(), from, to,
            MoldingTransform.IDENTITY, true, false, faces);
        return new EditableMoldingModel(EditableMoldingModel.CURRENT_FORMAT_VERSION, "example", EditableMoldingModel.NORMAL_TYPE,
            List.of(element), List.of(), TEXTURES);
    }
}
