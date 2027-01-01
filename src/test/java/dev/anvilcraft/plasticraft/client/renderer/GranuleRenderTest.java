package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GranuleRenderTest {
    @Test
    void interruptedRollKeepsItsPhaseAcrossFrameRates() {
        var slow = new GranuleRoll(0);
        var fast = new GranuleRoll(0);
        for (int tick = 1; tick <= 32; tick++) {
            boolean held = tick <= 10 || tick > 12 && tick <= 21;
            var expected = slow.sample(tick, held);
            for (int frame = 1; frame < 8; frame++) {
                fast.sample(tick - 1 + frame / 8f, held);
            }
            var actual = fast.sample(tick, held);
            assertEquals(expected.angle(), actual.angle(), 1e-5f);
            assertEquals(expected.amount(), actual.amount(), 1e-5f);
            assertEquals(actual, fast.sample(tick, !held));
            assertEquals(actual, fast.sample(tick - 0.25f, held));
        }
        var stopped = slow.sample(33, false);
        assertEquals(stopped, slow.sample(50, false));
        assertTrue(stopped.angle() > 0);
        assertEquals(0f, stopped.amount());
    }

    @Test
    void eachGrainFormsAClosedSolidAndTouchesThePalm() {
        record Edge(Vec3 from, Vec3 to) {
        }
        for (var cut : GranuleRenderer.Cut.values()) {
            for (int step = 0; step <= 16; step++) {
                var roll = new GranuleRoll.Frame((float) (Math.TAU * step / 16), step == 0 ? 0 : 1);
                var mesh = new PlasticRenderGeometry.Batch(RenderTypes.entitySolid(TextureAtlas.LOCATION_BLOCKS), 0);
                cut.render(new PoseStack().last(), mesh, 0xFF26C2EB, 0, 0, roll);
                var faces = new ArrayList<StickerLayers.Polygon>();
                mesh.collectPolygons(faces, null, mesh.type);
                var edges = new HashMap<Edge, Integer>();
                var grains = new ArrayList<Set<Vec3>>();
                for (var face : faces) {
                    var points = face.vertices();
                    Vec3 a = points.getFirst().position();
                    Vec3 b = points.get(1).position();
                    Vec3 c = points.get(2).position();
                    Vec3 normal = b.subtract(a).cross(c.subtract(a));
                    var positions = new HashSet<Vec3>();
                    for (int i = 0; i < points.size(); i++) {
                        var point = points.get(i);
                        assertTrue(normal.dot(point.normal()) > 0, cut.name());
                        positions.add(point.position());
                        Vec3 end = points.get((i + 1) % points.size()).position();
                        edges.merge(new Edge(point.position(), end), 1, Integer::sum);
                    }
                    joinFaces(grains, positions);
                }
                edges.forEach((edge, count) -> {
                    assertEquals(1, count);
                    assertEquals(count, edges.get(new Edge(edge.to(), edge.from())), cut.name());
                });
                assertTrue(grains.size() > 1);
                for (var grain : grains) {
                    assertEquals(0.5, grain.stream().mapToDouble(Vec3::y).min().orElseThrow(), 1e-5, cut.name());
                    var center = grain.stream().reduce(Vec3.ZERO, Vec3::add).scale(1d / grain.size());
                    for (var face : faces) {
                        var vertex = face.vertices().getFirst();
                        if (grain.contains(vertex.position())) {
                            assertTrue(vertex.normal().dot(vertex.position().subtract(center)) > 0, cut.name());
                        }
                    }
                }
            }
        }
    }

    private static void joinFaces(List<Set<Vec3>> grains, Set<Vec3> positions) {
        for (var iterator = grains.iterator(); iterator.hasNext();) {
            var grain = iterator.next();
            if (grain.stream().anyMatch(positions::contains)) {
                positions.addAll(grain);
                iterator.remove();
            }
        }
        grains.add(positions);
    }
}
