package dev.anvilcraft.plasticraft.client.selection;

import dev.anvilcraft.lib.v2.cube.client.SelectionPart;
import dev.anvilcraft.lib.v2.cube.geometry.ConvexShape;
import dev.anvilcraft.lib.v2.cube.geometry.OutlineBuilder;
import dev.anvilcraft.lib.v2.cube.geometry.PackedOutline;
import dev.anvilcraft.lib.v2.cube.geometry.SelectionGeometry;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MultipartPlacementOutlineTest {
    private static final float HEIGHT = 1f / 1024;
    private static final SelectionGeometry UNIT_BOX = new SelectionGeometry(List.of(
        ConvexShape.box(new AABB(0, 0, 0, 1, 1, 1))));

    @Test
    void adjacentThinPartsHaveOnlyTheTwelveExteriorEdges() {
        List<SelectionPart> parts = List.of(box(0, 0.5f, HEIGHT), box(0.5f, 0.5f, HEIGHT));
        MultipartPlacementOutline merged = Objects.requireNonNull(MultipartPlacementOutline.getIfSupported(parts));
        assertEquals(new AABB(0, 0, 0, 1, HEIGHT, 1), merged.part().bounds());
        assertEquals(2, merged.part().geometry().shapes().size());
        for (PackedOutline lines : outlines(merged)) {
            assertEquals(12, lines.segmentCount());
            for (int i = 0; i < lines.segmentCount(); i++) {
                float x = lines.coordinate(i, 0);
                assertTrue(x == 0 || x == merged.part().localPosition(new Vec3(1, 0, 0)).x);
            }
        }
        assertSame(merged, MultipartPlacementOutline.getIfSupported(List.copyOf(parts)));
        MultipartPlacementOutline.clear();
        assertNotSame(merged, Objects.requireNonNull(MultipartPlacementOutline.getIfSupported(parts)));
    }

    @Test
    void overlappingThinPartsKeepExposedStepButRemoveBuriedEdges() {
        MultipartPlacementOutline merged = Objects.requireNonNull(MultipartPlacementOutline.getIfSupported(List.of(
            box(0, 0.5f, HEIGHT), box(0.25f, 0.75f, HEIGHT / 2))));
        for (PackedOutline lines : outlines(merged)) {
            assertTrue(hasEdge(lines, merged.part(), new Vec3(0.5, HEIGHT / 2, 0), new Vec3(0.5, HEIGHT, 0)));
            assertTrue(hasEdge(lines, merged.part(), new Vec3(0.5, HEIGHT, 0), new Vec3(0.5, HEIGHT, 1)));
            assertFalse(hasEdge(lines, merged.part(), new Vec3(0.25, HEIGHT / 2, 0), new Vec3(0.25, HEIGHT / 2, 1)));
        }
    }

    @Test
    void manyAlignedPiecesStillShowTheStepOnTheFirstFrame() {
        List<SelectionPart> parts = new ArrayList<>();
        for (int i = 0; i < 32; i++) {
            parts.add(box(i / 32f, 1f / 32, i < 16 ? HEIGHT : HEIGHT / 2));
        }
        MultipartPlacementOutline merged = Objects.requireNonNull(MultipartPlacementOutline.getIfSupported(parts));
        assertTrue(hasEdge(merged.initial(), merged.part(), new Vec3(0.5, HEIGHT / 2, 0), new Vec3(0.5, HEIGHT, 0)));
    }

    @Test
    void oversizedCombinationLeavesTheOriginalPartsForRendering() {
        SelectionPart segment = box(0, 0.25f, HEIGHT);
        List<SelectionPart> parts = new ArrayList<>(Collections.nCopies(SelectionGeometry.MAX_SHAPES, segment));
        parts.add(box(0.75f, 0.25f, HEIGHT));
        assertNull(MultipartPlacementOutline.getIfSupported(parts));
    }

    @Test
    void inactivePartListsAreEvicted() {
        MultipartPlacementOutline.clear();
        List<SelectionPart> first = List.of(box(0, 0.25f, HEIGHT), box(0.25f, 0.25f, HEIGHT));
        var retained = Objects.requireNonNull(MultipartPlacementOutline.getIfSupported(first));
        for (int i = 1; i <= 16; i++) {
            MultipartPlacementOutline.getIfSupported(List.of(box(i, 0.25f, HEIGHT), box(i + 0.25f, 0.25f, HEIGHT)));
        }
        assertNotSame(retained, MultipartPlacementOutline.getIfSupported(first));
        assertNull(MultipartPlacementOutline.getIfSupported(List.of()));
    }

    private static SelectionPart box(float x, float width, float height) {
        return new SelectionPart(UNIT_BOX, new Matrix4f().translation(x, 0, 0).scale(width, height, 1));
    }

    private static List<PackedOutline> outlines(MultipartPlacementOutline merged) {
        return List.of(merged.initial(), OutlineBuilder.build(merged.part().geometry(), 2_000_000_000L, 1_000_000));
    }

    private static boolean hasEdge(PackedOutline lines, SelectionPart part, Vec3 blockStart, Vec3 blockEnd) {
        Vec3 start = part.localPosition(blockStart);
        Vec3 end = part.localPosition(blockEnd);
        for (int i = 0; i < lines.segmentCount(); i++) {
            Vec3 a = new Vec3(lines.coordinate(i, 0), lines.coordinate(i, 1), lines.coordinate(i, 2));
            Vec3 b = new Vec3(lines.coordinate(i, 3), lines.coordinate(i, 4), lines.coordinate(i, 5));
            if (a.distanceToSqr(start) < 1e-12 && b.distanceToSqr(end) < 1e-12
                || a.distanceToSqr(end) < 1e-12 && b.distanceToSqr(start) < 1e-12) {
                return true;
            }
        }
        return false;
    }
}
