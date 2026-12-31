package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.anvilcraft.plasticraft.entity.collision.PlasticConvexShape;
import dev.anvilcraft.plasticraft.entity.collision.PlasticEntityGeometry;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.bake.MoldingConvexFace;
import dev.anvilcraft.plasticraft.molding.bake.MoldingConvexHull;
import dev.anvilcraft.plasticraft.molding.bake.MoldingModelBaker;
import dev.anvilcraft.plasticraft.molding.bake.MoldingQuad;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPattern;
import dev.anvilcraft.plasticraft.molding.imprint.StickerSurface;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticSurfaceAdapter;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.Direction;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.IntFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StickerCrowdTest {
    @Test
    void overlappingProjectionsAtFourDepths() {
        try (var frames = new StickerFrames()) {
            for (boolean glass : List.of(false, true)) {
                scene(frames, "depth-separated cubes", 96, 6, glass, StickerCrowdTest::fourDepths, frames::cube, null,
                    index -> StickerSamples.noise(499 + index, glass), true);
            }
        }
    }

    private static void fourDepths(int index, PoseStack pose) {
        double depth = 10 + 3 * (index / 24);
        pose.translate((index % 6 - 2.5) * 0.17 * depth - 0.5, (index / 6 % 4 - 1.5) * 0.17 * depth - 0.5, -depth - 0.5);
    }

    @Test
    void separatedAndIntersectingMoldedSlopes() {
        var hull = wedge();
        var shape = PlasticConvexShape.fromMolding(hull, 1);
        List<MoldingQuad> surface = MoldingModelBaker.clipConvexHullToCell(hull, 0, 0, 0).stream()
            .map(q -> new MoldingQuad(q.first().scale(16), q.second().scale(16), q.third().scale(16),
                q.fourth().scale(16), q.normal(), q.doubleSided())).toList();
        assertEquals(5, surface.size());
        assertTrue(surface.stream().anyMatch(q -> q.normal().x() > 0.6 && q.normal().y() > 0.6));
        var adapted = MoldedPlasticSurfaceAdapter.adaptWithLayout(surface);
        float[] vertices = MoldedPlasticMeshRenderer.PreparedMesh.createVertices(adapted.surfaces(), adapted.textureLayout(), false);
        var texture = new DynamicPlasticTextureManager.MoldedTextureRef(TextureAtlas.LOCATION_BLOCKS, 0, 1);
        StickerFrames.Shell shell = (pose, output) -> MoldedPlasticMeshRenderer.renderMesh(
            vertices, pose, output, StickerFrames.LIGHT, -1, true, texture);
        var sheets = cover(shape);
        assertEquals(5, sheets.size());
        try (var frames = new StickerFrames()) {
            for (boolean intersect : List.of(false, true)) {
                StickerFrames.Placement pairs = (index, pose) -> placePair(index, pose, intersect);
                scene(frames, "molded wedge intersect=" + intersect, 32, surface.size(), true, pairs, shell, shape,
                    ignored -> StickerSamples.copies(sheets), false);
            }
        }
    }

    private static MoldingConvexHull wedge() {
        var v = List.of(new MoldingVec3(0, 0, 0), new MoldingVec3(1, 0, 0), new MoldingVec3(0, 1, 0),
            new MoldingVec3(0, 0, 1), new MoldingVec3(1, 0, 1), new MoldingVec3(0, 1, 1));
        var faces = new ArrayList<MoldingConvexFace>();
        for (var ring : List.of(List.of(0, 2, 1), List.of(3, 4, 5), List.of(0, 1, 4, 3), List.of(0, 3, 5, 2), List.of(1, 2, 5, 4))) {
            var p = v.get(ring.getFirst());
            var normal = v.get(ring.get(1)).subtract(p).cross(v.get(ring.get(2)).subtract(p));
            faces.add(new MoldingConvexFace(ring, normal.scale(1 / Math.sqrt(normal.lengthSquared()))));
        }
        return new MoldingConvexHull(v, faces);
    }

    private static List<EntitySticker> cover(PlasticConvexShape hull) {
        var shape = Shapes.create(hull.bounds());
        var surface = StickerSurface.of(PlasticEntityGeometry.of(shape, shape, List.of(hull),
            PlasticEntityGeometry.UNIT_CUBE_PIVOT, PlasticEntityGeometry.UNIT_CUBE_ENTITY_ORIGIN));
        var sheets = new ArrayList<EntitySticker>();
        for (var face : hull.faces()) {
            var plane = new EntitySticker.Plane(face.normal(), face.planeOffset());
            var points = face.vertices().stream().map(plane::project).toList();
            var u = points.stream().mapToDouble(EntitySticker.Point::u).summaryStatistics();
            var v = points.stream().mapToDouble(EntitySticker.Point::v).summaryStatistics();
            int width = (int) Math.ceil((u.getMax() - u.getMin()) * 16);
            int height = (int) Math.ceil((v.getMax() - v.getMin()) * 16);
            var pixels = new int[width * height];
            for (int i = 0; i < pixels.length; i++) {
                pixels[i] = StickerSamples.noiseColor(300 + sheets.size(), Direction.UP, i, true);
            }
            var center = new EntitySticker.Point((u.getMin() + u.getMax()) / 2, (v.getMin() + v.getMax()) / 2);
            var patches = surface.paint(plane, center, new ImprintPattern(width, height, pixels));
            assertFalse(patches.isEmpty());
            sheets.add(new EntitySticker(UUID.randomUUID(), PlasticMaterial.CLEAR, DyeColor.WHITE, plane, patches));
        }
        return List.copyOf(sheets);
    }

    private static void placePair(int index, PoseStack pose, boolean intersect) {
        int lane = index % 16;
        int second = index / 16;
        double depth = 12 + second * (intersect ? 0.25 : 3);
        pose.translate((lane % 4 - 1.5) * 0.2 * depth, (lane / 4 - 1.5) * 0.2 * depth, -depth);
        if (second != 0) {
            pose.rotate(Axis.YP.rotationDegrees(27));
        }
        pose.translate(-0.5, -0.5, -0.5);
    }

    private static void scene(StickerFrames frames, String name, int count, int faces, boolean glass,
                              StickerFrames.Placement placement, StickerFrames.Shell shell, @Nullable PlasticConvexShape shape,
                              IntFunction<List<EntitySticker>> stickers, boolean distinct) {
        var atlas = new StickerAtlas(1024, new StickerRenderBenchmarkTest.Pages());
        var cache = new StickerAppearance<>(sheets -> StickerRenderBenchmarkTest.prepare(sheets, frames, atlas));
        StickerFrames.Paint paint = (sheets, pose, buffers, transparent, depth) -> {
            var pass = !transparent ? EntityStickerRenderer.Pass.OPAQUE_HOST
                : depth ? EntityStickerRenderer.Pass.OPAQUE_DEPTH : EntityStickerRenderer.Pass.TRANSLUCENT_SHELL;
            cache.get(sheets).render(pose, buffers, StickerFrames.LIGHT, StickerFrames.OVERLAY, pass);
        };
        try {
            String label = name + " glass=" + glass;
            var ordinary = frames.measure(label + " plain", Collections.nCopies(count, List.of()),
                glass, paint, 1, placement, shell, shape);
            assertEquals(faces * 4 * count, ordinary.vertices());
            var shared = stickers.apply(0);
            if (glass) {
                assertNotNull(cache.get(shared).bounds(shape), "真实壳面与贴图必须通过凸宿主外表面检查");
            }
            for (int variant = 0; variant < (distinct ? 2 : 1); variant++) {
                var hosts = new ArrayList<List<EntitySticker>>();
                for (int i = 0; i < count; i++) {
                    var sheets = variant == 0 ? StickerSamples.copies(shared) : stickers.apply(i);
                    hosts.add(sheets);
                    cache.get(sheets);
                }
                String mode = label + " shared=" + (variant == 0);
                var actual = frames.measure(mode, hosts, glass, paint, 1, placement, shell, shape);
                assertTrue(actual.vertices() > ordinary.vertices());
                System.out.printf(Locale.ROOT, "%s cpu_ratio=%.2f%n", mode, actual.micros() / ordinary.micros());
            }
        } finally {
            cache.clear();
            atlas.clear();
        }
    }
}
