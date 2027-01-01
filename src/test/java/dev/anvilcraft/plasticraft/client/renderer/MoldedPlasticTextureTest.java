package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.platform.NativeImage;
import dev.anvilcraft.plasticraft.api.texture.GeneratedPlasticTexture;
import dev.anvilcraft.plasticraft.api.texture.PlasticSurface;
import dev.anvilcraft.plasticraft.api.texture.PlasticTextureGenerator;
import dev.anvilcraft.plasticraft.molding.bake.MoldingModelBaker;
import dev.anvilcraft.plasticraft.molding.bake.MoldingQuad;
import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.MoldingElement;
import dev.anvilcraft.plasticraft.molding.model.MoldingTransform;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticSurfaceAdapter;
import net.minecraft.client.renderer.FaceInfo;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.awt.geom.Path2D;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MoldedPlasticTextureTest {
    private static final int STRIDE = 8;
    private static final MoldingVec3 UP = new MoldingVec3(0, 1, 0);
    private static final MoldingVec3 FRONT = new MoldingVec3(0, 0, 1);

    @Test
    void magneticMarksStayOnCutFacesAndPreserveTransparencyAndSharedPixels() throws IOException {
        var outline = List.of(
            new PlasticSurface.Uv(0.25, 0), new PlasticSurface.Uv(0.75, 0), new PlasticSurface.Uv(1, 0.5),
            new PlasticSurface.Uv(0.75, 1), new PlasticSurface.Uv(0.25, 1), new PlasticSurface.Uv(0, 0.5)
        );
        var polygon = new Path2D.Double();
        polygon.moveTo(outline.getFirst().u(), outline.getFirst().v());
        for (var point : outline) {
            polygon.lineTo(point.u(), point.v());
        }
        polygon.closePath();
        var cut = new PlasticSurface("cut", outline.stream().map(p -> new PlasticSurface.Point(p.u(), p.v(), 0)).toList(),
            new PlasticSurface.Point(0, 0, 1), 48, 42, true, 0, 0, outline);
        var outlet = MoldedPlasticMeshRenderer.outletSurfaces(new AABB(0, 0, 0, 3, 0.125, 11 / 16d));
        var faces = new ArrayList<>(outlet.surfaces());
        faces.add(cut);
        var layout = PlasticTextureGenerator.layout(faces);
        int[] pixels = new int[layout.atlasWidth() * layout.atlasHeight()];
        Arrays.fill(pixels, 0x60CCCCCC);
        var base = new GeneratedPlasticTexture(layout, pixels, new byte[pixels.length]);
        String resource = "/assets/anvilcraftplasticraft/textures/entity/plastic_magnetic_overlay.png";
        try (var stream = MoldedPlasticTextureTest.class.getResourceAsStream(resource);
             var overlay = NativeImage.read(Objects.requireNonNull(stream));
             var magnetic = PlasticTexture.pixels(base, faces, new MagneticOverlay(overlay));
             var normal = PlasticTexture.pixels(base, faces, null)) {
            assertArrayEquals(pixels, normal.getPixels());
            for (var face : faces) {
                var region = layout.regions().get(face.id());
                int marks = 0;
                for (int y = -1; y <= region.height(); y++) {
                    for (int x = -1; x <= region.width(); x++) {
                        int u = region.x() + x;
                        int v = region.y() + y;
                        int color = magnetic.getPixel(u, v);
                        assertEquals(normal.getPixel(u, v) >>> 24, color >>> 24);
                        int innerU = region.x() + Math.clamp(x, 0, region.width() - 1);
                        int innerV = region.y() + Math.clamp(y, 0, region.height() - 1);
                        assertEquals(magnetic.getPixel(innerU, innerV), color);
                        if (color == normal.getPixel(u, v) || u != innerU || v != innerV) {
                            continue;
                        }
                        marks++;
                        if (face == cut) {
                            assertTrue(polygon.contains((x + 0.5) / region.width(), (y + 0.5) / region.height()));
                        } else {
                            int oppositeU = region.x() + region.width() - 1 - x;
                            int oppositeV = region.y() + region.height() - 1 - y;
                            assertNotEquals(normal.getPixel(oppositeU, oppositeV), magnetic.getPixel(oppositeU, oppositeV));
                        }
                    }
                }
                assertTrue(marks > 0 && marks < region.width() * region.height(), face.id());
            }
        }
    }

    @Test
    void magneticOverlayBlendsEachSpriteFrameWithoutChangingItsTransparency() {
        try (var mask = new NativeImage(16, 16, true);
             var image = new NativeImage(32, 32, false)) {
            mask.setPixel(2, 2, 0x80602010);
            var overlay = new MagneticOverlay(mask);
            int base = 0xC0E0D0B0;
            image.fillRect(0, 0, 32, 32, base);
            overlay.apply(image, 16, 16, 0.5f);
            for (int y = 0; y < 32; y++) {
                for (int x = 0; x < 32; x++) {
                    int color = image.getPixel(x, y);
                    if (x % 16 == 2 && y % 16 == 2) {
                        assertEquals(base >>> 24, color >>> 24);
                        assertTrue((color & 255) > 0x10 && (color & 255) < (base & 255));
                    } else {
                        assertEquals(base, color);
                    }
                }
            }
        }
    }

    @Test
    void moldedBoxMatchesTheSixVanillaBlockFaces() {
        var min = new Vector3f(8, 18, 16);
        var max = new Vector3f(40, 30, 32);
        var box = MoldingElement.cube("长方体", new MoldingVec3(min.x, min.y, min.z), new MoldingVec3(max.x, max.y, max.z));
        var model = EditableMoldingModel.empty().withElements(List.of(box));
        var adapted = MoldedPlasticSurfaceAdapter.adaptWithLayout(MoldingModelBaker.createExactSurfaceMesh(model));
        var layout = adapted.textureLayout();
        var vertices = MoldedPlasticMeshRenderer.PreparedMesh.createVertices(adapted.surfaces(), layout, false);
        for (int i = 0; i < adapted.surfaces().size(); i++) {
            var surface = adapted.surfaces().get(i);
            var region = layout.regions().get(surface.id());
            var n = surface.normal();
            Direction direction = Direction.getApproximateNearest(n.x(), n.y(), n.z());
            var info = FaceInfo.fromFacing(direction);
            for (int j = 0; j < 4; j++) {
                int offset = (4 * i + j) * STRIDE;
                Vector3f vertex = info.getVertexInfo(j).select(min, max);
                assertEquals(vertex.x, vertices[offset] * 16);
                assertEquals(vertex.y, vertices[offset + 1] * 16);
                assertEquals(vertex.z, vertices[offset + 2] * 16);
                int u = j >= 2 ? region.width() : 0;
                int v = j == 1 || j == 2 ? region.height() : 0;
                assertEquals(region.x() + u, vertices[offset + 6] * layout.atlasWidth());
                assertEquals(region.y() + v, vertices[offset + 7] * layout.atlasHeight());
            }
        }
    }

    @Test
    void diagonalPanelsKeepTheSameTextureWhenTheFirstVertexChanges() {
        var a = new MoldingVec3(4, 0, 0);
        var b = new MoldingVec3(8, 4, 0);
        var c = new MoldingVec3(6, 6, 0);
        var d = new MoldingVec3(2, 2, 0);
        var faces = List.of(
            new MoldingQuad(a, b, c, d, FRONT, true),
            new MoldingQuad(b, c, d, a, FRONT, true),
            new MoldingQuad(c, d, a, b, FRONT, true),
            new MoldingQuad(d, a, b, c, FRONT, true)
        );
        var expected = MoldedPlasticSurfaceAdapter.adaptWithLayout(List.of(faces.getFirst()));
        for (var face : faces) {
            var actual = MoldedPlasticSurfaceAdapter.adaptWithLayout(List.of(face));
            assertEquals(expected, actual);
        }
    }

    @Test
    void outletUsesItsOwnDimensionsAndFacesOutwards() {
        var bounds = new AABB(0, 0, 0, 7.5 / 16, 5d / 16, 3d / 16);
        var outlet = MoldedPlasticMeshRenderer.outletSurfaces(bounds);
        assertEquals(outlet.shapeHash(), MoldedPlasticMeshRenderer.outletSurfaces(bounds.move(1, 3, -2)).shapeHash());
        assertEquals(List.of(15, 15, 24, 24, 40, 40),
            outlet.surfaces().stream().map(face -> face.pixelWidth() * face.pixelHeight()).sorted().toList());
        var vertices = MoldedPlasticMeshRenderer.PreparedMesh.createVertices(outlet.surfaces(), outlet.textureLayout(), false);
        for (int i = 0; i < vertices.length; i += STRIDE * 4) {
            Vec3 a = position(vertices, i);
            Vec3 b = position(vertices, i + STRIDE);
            Vec3 c = position(vertices, i + 2 * STRIDE);
            Vec3 normal = b.subtract(a).cross(c.subtract(a)).normalize();
            assertTrue(normal.dot(a.subtract(bounds.getCenter())) > 0);
            assertEquals(1, normal.dot(new Vec3(vertices[i + 3], vertices[i + 4], vertices[i + 5])), 1e-6);
        }
    }

    private static Vec3 position(float[] vertices, int offset) {
        return new Vec3(vertices[offset], vertices[offset + 1], vertices[offset + 2]);
    }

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
