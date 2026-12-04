package dev.anvilcraft.plasticraft.client.selection;

import dev.anvilcraft.lib.v2.cube.client.SelectionPart;
import dev.anvilcraft.lib.v2.cube.geometry.ConvexShape;
import dev.anvilcraft.lib.v2.cube.geometry.OutlineBuilder;
import dev.anvilcraft.lib.v2.cube.geometry.PackedOutline;
import dev.anvilcraft.lib.v2.cube.geometry.SelectionGeometry;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MultipartPlacementOutlineBenchmarkTest {
    private static final int HIT_BATCH = 128;

    @Test
    void measuresFirstMergeAndStableHits() {
        measure(false);
        measure(true);
    }

    private static void measure(boolean rotatedSuffix) {
        var cube = new SelectionGeometry(List.of(ConvexShape.box(new AABB(0, 0, 0, 1, 1, 1))));
        List<SelectionPart> parts = new ArrayList<>();
        for (int x = 0; x < 8; x++) {
            for (int z = 0; z < 8; z++) {
                float height = (1 + (x + z) % 4) / 8f;
                var transform = new Matrix4f().translation(x / 8f, 0, z / 8f);
                if (rotatedSuffix && x == 7 && z == 7) {
                    transform.rotateY(0.3f);
                }
                parts.add(new SelectionPart(cube, transform.scale(1f / 8, height, 1f / 8)));
            }
        }
        var cold = new long[61];
        var hits = new long[cold.length];
        int segments = 0;
        for (int i = -24; i < cold.length; i++) {
            MultipartPlacementOutline.clear();
            long start = System.nanoTime();
            var merged = Objects.requireNonNull(MultipartPlacementOutline.getIfSupported(parts));
            final long coldNanos = System.nanoTime() - start;
            segments = merged.initial().segmentCount();
            if (i == 0) {
                verifyEdges(merged, rotatedSuffix);
            }
            if (rotatedSuffix) {
                assertEquals(12, segments);
            } else {
                assertTrue(segments > 12);
            }
            start = System.nanoTime();
            for (int j = 0; j < HIT_BATCH; j++) {
                assertSame(merged, MultipartPlacementOutline.getIfSupported(parts));
            }
            long hitNanos = System.nanoTime() - start;
            if (i >= 0) {
                cold[i] = coldNanos;
                hits[i] = hitNanos / HIT_BATCH;
            }
        }
        Arrays.sort(cold);
        Arrays.sort(hits);
        System.out.printf(Locale.ROOT, "multipart rotatedSuffix=%s parts=%d segments=%d "
                + "cold_p50_ns=%d cold_p95_ns=%d hit_p50_ns=%d hit_p95_ns=%d%n",
            rotatedSuffix, parts.size(), segments, cold[30], cold[57], hits[30], hits[57]);
        MultipartPlacementOutline.clear();
    }

    private static void verifyEdges(MultipartPlacementOutline merged, boolean rotatedSuffix) {
        var geometry = merged.part().geometry();
        var union = Shapes.empty();
        if (rotatedSuffix) {
            union = Shapes.create(geometry.bounds());
        } else {
            for (ConvexShape shape : geometry.shapes()) {
                union = Shapes.joinUnoptimized(union, Shapes.create(shape.bounds()), BooleanOp.OR);
            }
        }
        List<OutlineBuilder.Segment> edges = new ArrayList<>();
        union.forAllEdges((x0, y0, z0, x1, y1, z1) ->
            edges.add(new OutlineBuilder.Segment(new Vec3(x0, y0, z0), new Vec3(x1, y1, z1))));
        var expected = PackedOutline.of(edges);
        assertEquals(expected.segmentCount(), merged.initial().segmentCount());
        for (int i = 0; i < expected.segmentCount(); i++) {
            for (int j = 0; j < 6; j++) {
                assertEquals(expected.coordinate(i, j), merged.initial().coordinate(i, j));
            }
        }
    }
}
