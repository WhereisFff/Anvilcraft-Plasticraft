package dev.anvilcraft.plasticraft.client.renderer;

import dev.anvilcraft.plasticraft.recipe.GasEnvironment;
import dev.anvilcraft.plasticraft.recipe.GasEnvironment.Volume;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GasEnvironmentRendererTest {
    private static final Vec3 CENTER = Vec3.atCenterOf(BlockPos.ZERO);
    private static final Volume WATER = new Volume(BlockPos.ZERO, GasEnvironment.WATER, 10);
    private static final GasOutline FRONT = view(0, 0, 14);

    private static GasOutline view(double x, double y, double z) {
        var offset = new Vec3(x, y, z);
        var right = new Vec3(z, 0, -x).normalize();
        return new GasOutline(CENTER.add(offset), right, offset.cross(right).normalize());
    }

    @Test
    void onlyTheOuterSilhouetteSurvivesProjection() {
        var box = new AABB(WATER.center()).inflate(WATER.radius());
        var front = FRONT.rings(List.of(box));
        assertEquals(1, front.size());
        assertEquals(4, front.getFirst().size());
        for (var point : front.getFirst()) {
            assertEquals(box.maxZ, FRONT.position(point).z + FRONT.eye().z, 1e-8);
        }
        for (int sign : List.of(-1, 1)) {
            var diagonal = view(10 * sign, 8, -12).rings(List.of(box));
            assertEquals(1, diagonal.size());
            assertEquals(6, diagonal.getFirst().size());
        }
        assertTrue(view(1, 1, 1).rings(List.of(box)).isEmpty());
        assertTrue(FRONT.rings(List.of(box.move(0, 0, 20))).isEmpty());
    }

    @Test
    void cornersJoinStraightEdgesWithoutKinks() {
        var box = new AABB(WATER.center()).inflate(WATER.radius());
        var ring = FRONT.rings(List.of(box)).getFirst();
        var curve = GasOutline.round(ring);
        double extent = Math.abs(ring.getFirst().x);
        assertTrue(curve.size() > ring.size());
        for (int i = 0; i < curve.size(); i++) {
            var point = curve.get(i);
            var towards = curve.get((i + 1) % curve.size()).subtract(point).normalize();
            var from = point.subtract(curve.get(Math.floorMod(i - 1, curve.size()))).normalize();
            assertTrue(from.dot(towards) > 0.94);
            assertTrue(Math.min(Math.abs(point.x), Math.abs(point.y)) < extent * 0.96);
        }
        assertEquals(extent, curve.stream().mapToDouble(p -> p.x).max().orElseThrow(), 1e-8);
        assertEquals(-extent, curve.stream().mapToDouble(p -> p.y).min().orElseThrow(), 1e-8);
    }

    @Test
    void movingAcrossTheSideFaceKeepsTheOuterEdgeInPlace() {
        var box = new AABB(WATER.center()).inflate(WATER.radius());
        double[] edge = new double[3];
        for (int i = 0; i < edge.length; i++) {
            var eye = new Vec3(box.maxX + (i - 1) * 1e-5, CENTER.y, 10);
            var camera = new GasOutline(eye, FRONT.right(), FRONT.up());
            var curve = GasOutline.round(camera.rings(List.of(box)).getFirst());
            edge[i] = curve.stream().mapToDouble(p -> p.x).max().orElseThrow();
        }
        assertEquals(edge[0], edge[1], 1e-5);
        assertEquals(edge[1], edge[2], 1e-5);
    }

    @Test
    void nearPlaneAndOverlappingOutletsKeepAllSamplesInFrontOfTheCamera() {
        var box = new AABB(WATER.center()).inflate(WATER.radius());
        var boxes = List.of(box, box.move(3, 2, -1), box.move(-3, 2, 1));
        for (int i = 0; i < 120; i++) {
            var eye = CENTER.add(4 * Math.cos(i), 3 + 2 * Math.sin(i), 3 * Math.cos(i * 0.3));
            var camera = new GasOutline(eye, FRONT.right(), FRONT.up());
            for (var ring : camera.rings(boxes)) {
                for (var point : GasOutline.round(ring)) {
                    assertTrue(point.z > 0 && Double.isFinite(camera.position(point).lengthSqr()));
                }
            }
        }
    }

    @Test
    void touchingAndIntersectingCubesHaveNoInteriorSeams() {
        var box = new AABB(WATER.center()).inflate(WATER.radius());
        for (int distance : List.of(0, 3, 5)) {
            var rings = FRONT.rings(List.of(box, box.move(distance, 0, 0)));
            assertEquals(1, rings.size());
            assertEquals(4, rings.getFirst().size());
        }
        var merged = FRONT.rings(List.of(box, box.move(2, 2, 0)));
        assertEquals(1, merged.size());
        assertEquals(8, merged.getFirst().size());
        var offset = FRONT.rings(List.of(box, box.move(3, 3, 0)));
        assertEquals(1, offset.size());
        assertEquals(10, offset.getFirst().size());
        assertEquals(2, FRONT.rings(List.of(box, box.move(7, 0, 0))).size());
    }

    @Test
    void dominantGasAndSharedVolumeAreIndependentOfArrivalOrder() {
        var water = WATER;
        var oil = new Volume(BlockPos.ZERO, GasEnvironment.OIL, 11);
        var onlyOil = GasCloud.regions(List.of(oil));
        assertEquals(onlyOil, GasCloud.regions(List.of(water, oil)));
        assertEquals(onlyOil, GasCloud.regions(List.of(oil, water)));
        assertFalse(onlyOil.isEmpty());
        var other = new Volume(new BlockPos(2, 1, 2), GasEnvironment.EXPERIENCE, 40);
        var regions = GasCloud.regions(List.of(water, other));
        for (var pos : BlockPos.betweenClosed(-4, -4, -4, 6, 5, 6)) {
            var expected = other.covers(pos) ? List.of(GasEnvironment.EXPERIENCE)
                : WATER.covers(pos) ? List.of(GasEnvironment.WATER) : List.of();
            assertEquals(expected, regions.stream().filter(r -> r.boxes().stream()
                .anyMatch(box -> box.contains(Vec3.atCenterOf(pos)))).map(GasCloud::gas).toList());
        }
    }

    @Test
    void fadingAndResizingContinueFromTheCurrentFrame() {
        var scene = new GasCloud.Scene();
        scene.update(List.of(WATER), 0);
        assertTrue(scene.sample(0).isEmpty());
        var growing = scene.sample(6.5).getFirst();
        assertTrue(growing.opacity() > 0 && growing.opacity() < 1);
        var sameSize = new Volume(BlockPos.ZERO, GasEnvironment.WATER, 11);
        scene.update(List.of(sameSize), 6.5);
        assertEquals(growing, scene.sample(6.5).getFirst());
        var full = scene.sample(50).getFirst();
        assertEquals(GasCloud.regions(List.of(WATER)).getFirst(), full);
        var larger = new Volume(BlockPos.ZERO, GasEnvironment.WATER, 40);
        scene.update(List.of(larger), 50);
        assertEquals(full, scene.sample(50).getFirst());
        var resizing = scene.sample(55.5).getFirst();
        double size = resizing.boxes().getFirst().getSize();
        assertTrue(size > full.boxes().getFirst().getSize());
        assertTrue(size < GasCloud.regions(List.of(larger)).getFirst().boxes().getFirst().getSize());
        scene.update(List.of(), 55.5);
        assertEquals(resizing, scene.sample(55.5).getFirst());
        var dim = scene.sample(62).getFirst();
        assertTrue(dim.opacity() > 0 && dim.opacity() < resizing.opacity());
        scene.update(List.of(larger), 62);
        assertEquals(dim, scene.sample(62).getFirst());
        assertTrue(scene.sample(85).getFirst().opacity() > dim.opacity());
        scene.update(List.of(), 90);
        assertTrue(scene.sample(150).isEmpty());
        assertTrue(scene.isEmpty());
    }

    @Test
    void fluctuatingRateDoesNotRestartAppearance() {
        var scene = new GasCloud.Scene();
        for (int tick = 0; tick < 60; tick++) {
            var next = new Volume(BlockPos.ZERO, GasEnvironment.WATER, 9 + tick % 2);
            scene.update(List.of(next), tick);
        }
        assertEquals(1, scene.sample(60).getFirst().opacity());
    }

    @Test
    void repeatedlyConnectingOutletsKeepTheirCombinedVisibility() {
        var scene = new GasCloud.Scene();
        for (int tick = 0; tick < 70; tick++) {
            var neighbor = new Volume(WATER.center().east(5), GasEnvironment.WATER, 9 + tick % 2);
            scene.update(List.of(WATER, neighbor), tick);
            var clouds = scene.sample(tick + 0.5);
            if (tick > 40) {
                for (var center : List.of(CENTER, Vec3.atCenterOf(neighbor.center()))) {
                    double total = clouds.stream().filter(c -> c.boxes().stream().anyMatch(b -> b.contains(center)))
                        .mapToDouble(GasCloud::opacity).sum();
                    assertEquals(1, total, 1e-8);
                }
            }
        }
    }

    @Test
    void mergingFadesBetweenOldAndNewSilhouettes() {
        for (int offset : List.of(3, 5)) {
            var scene = new GasCloud.Scene();
            scene.update(List.of(WATER), 0);
            var adjacent = new Volume(BlockPos.ZERO.east(offset), GasEnvironment.WATER, 10);
            scene.update(List.of(WATER, adjacent), 50);
            var regions = scene.sample(58);
            assertEquals(2, regions.size());
            assertTrue(regions.stream().allMatch(r -> r.opacity() > 0 && r.opacity() < 1));
            assertEquals(1, regions.stream().mapToDouble(GasCloud::opacity).sum(), 1e-8);
            var merged = scene.sample(100);
            assertEquals(1, merged.size());
            assertEquals(1, FRONT.rings(merged.getFirst().boxes()).size());
        }
    }

    @Test
    void changingTheDominantGasCrossFadesTheBoundary() {
        var scene = new GasCloud.Scene();
        var oil = new Volume(BlockPos.ZERO, GasEnvironment.OIL, 11);
        scene.update(List.of(WATER, oil), 0);
        var before = scene.sample(50);
        assertEquals(GasEnvironment.OIL, before.getFirst().gas());
        scene.update(List.of(new Volume(BlockPos.ZERO, GasEnvironment.WATER, 12), oil), 50);
        assertEquals(before, scene.sample(50));
        var changing = scene.sample(58);
        assertEquals(2, changing.size());
        assertEquals(1, changing.stream().mapToDouble(GasCloud::opacity).sum(), 1e-8);
        assertEquals(GasEnvironment.WATER, scene.sample(100).getFirst().gas());
    }

    @Test
    void rateThresholdsCoverTheLastDiagonalCell() {
        var pos = new BlockPos(-3, 23, 100);
        var below = new Volume(pos, GasEnvironment.EXPERIENCE, 4);
        assertFalse(below.covers(pos));
        assertTrue(GasCloud.regions(List.of(below)).isEmpty());
        int[] rates = {5, 10, 20, 40, 80, 160, 320};
        for (int r = 1; r <= rates.length; r++) {
            var inside = pos.offset(-r, r, -r);
            var volume = new Volume(pos, GasEnvironment.WATER, rates[r - 1]);
            assertTrue(volume.covers(inside));
            assertFalse(volume.covers(inside.above()));
            assertFalse(new Volume(pos, GasEnvironment.WATER, rates[r - 1] - 1).covers(inside));
        }
    }
}
