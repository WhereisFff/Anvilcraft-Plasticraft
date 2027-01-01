package dev.anvilcraft.plasticraft.molding.imprint;

import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintTile.Area;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.neoforged.neoforge.attachment.AttachmentHolder;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ImprintCoverageTest {
    @Test
    void rotationKeepsTransparencyAndPixelOrderAcrossQuarterTurns() {
        var pattern = new ImprintPattern(3, 2, new int[]{-1, 0, -2, -3, 0x804488CC, -4});
        var turned = pattern.clockwise();
        assertEquals(new ImprintPattern(2, 3, new int[]{-3, -1, 0x804488CC, 0, -4, -2}), turned);
        assertEquals(pattern, turned.clockwise().clockwise().clockwise());
    }

    @Test
    void rotatedInkKeepsItsAreaAcrossCellsAndSurvivesSaving() {
        var source = new ImprintPattern(3, 1, new int[]{0x80992266, 0, -1});
        var frame = new ImprintPlacement.Frame(BlockPos.ZERO, Direction.UP, 14.5, 15.5, 1);
        for (int degrees : new int[]{1, 17, 45, 89}) {
            var print = new ImprintPlacement.Print(source, degrees);
            var parts = ImprintPlacement.split(frame, print.ink());
            var grid = ImprintPlacement.split(frame, print);
            assertEquals(parts, grid);
            grid.forEach((pos, areas) -> {
                var saved = ImprintAreaCodec.CODEC.encodeStart(NbtOps.INSTANCE, areas).getOrThrow();
                var restored = ImprintAreaCodec.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow();
                assertEquals(parts.get(pos), restored);
            });
            double total = 0;
            for (var part : parts.values()) {
                var saved = ImprintAreaCodec.CODEC.encodeStart(NbtOps.INSTANCE, part).getOrThrow();
                var restored = ImprintAreaCodec.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow();
                assertEquals(part, restored);
                for (var area : restored) {
                    total += StickerSurface.signedArea(area.vertices());
                }
            }
            assertEquals(2, total, 1e-10);
            assertTrue(parts.containsKey(BlockPos.ZERO));
            assertTrue(parts.containsKey(BlockPos.ZERO.east().south()));
        }
    }

    @Test
    void mixedInkKeepsItsOutlineWhenPickingNearADiagonalEdge() {
        var pattern = new ImprintPattern(1, 1, new int[]{-1});
        var pixel = new ImprintPlacement.Print(pattern, 45).ink().getFirst().move(7.5, 7.5);
        var ink = List.of(pixel, new Area(1, 1, 2, 2, -1));
        var saved = ImprintAreaCodec.CODEC.encodeStart(NbtOps.INSTANCE, ink).getOrThrow();
        var decoded = ImprintAreaCodec.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow();
        assertEquals(ink, decoded);
        var tile = ImprintTileSamples.tile(BlockPos.ZERO, Direction.UP, true, PlasticMaterial.UNIVERSAL, decoded);
        var corner = tile.point(8.37, 8.37, 2);
        var center = tile.point(8, 8, 2);
        assertNull(tile.clipSelection(corner, corner.add(0, -2, 0)));
        assertNotNull(tile.clipSelection(center, center.add(0, -2, 0)));
    }

    @Test
    void diagonalOverpaintLeavesTheOldInkInTheCornersAndHole() {
        var pattern = new ImprintPattern(3, 1, new int[]{-1, 0, -1});
        var mask = new ImprintPlacement.Print(pattern, 45).mask().stream().map(a -> a.move(6.5, 7.5)).toList();
        var remaining = Area.subtract(List.of(new Area(6, 6, 10, 10, 0x80992266)), mask);
        var tile = ImprintTileSamples.tile(BlockPos.ZERO, Direction.UP, false, PlasticMaterial.UNIVERSAL, remaining);
        assertEquals(14, remaining.stream().mapToDouble(a -> StickerSurface.signedArea(a.vertices())).sum(), 1e-10);
        assertTrue(tile.contains(8, 8));
        assertTrue(tile.contains(7, 9));
        assertFalse(tile.contains(7.3, 7.3));
        assertFalse(Area.anyOverlap(remaining, mask));
        assertFalse(tile.selectionShape().isEmpty());
    }

    @Test
    void denseChunkSyncPreservesUnchangedTilesAndRemovesOldOnes() {
        int[] pixels = new int[16 * 16];
        for (int i = 0; i < pixels.length; i++) {
            pixels[i] = (i % 16 + i / 16) % 2 == 0 ? -1 : 0xff000000;
        }
        var ink = ImprintTile.rectangles(new ImprintPattern(16, 16, pixels));
        var tiles = new ArrayList<ImprintTile>();
        for (int layer = 0; layer < 5; layer++) {
            for (int x = 0; x < 15; x++) {
                for (int z = 0; z < 15; z++) {
                    tiles.add(ImprintTileSamples.tile(new BlockPos(x, layer * 3, z), Direction.UP, true, PlasticMaterial.UNIVERSAL, ink));
                }
            }
        }
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY, ConnectionType.NEOFORGE);
        var holder = new AttachmentHolder() {};
        try {
            var initial = new ImprintedSurfaces(tiles);
            ImprintedSurfaces.SYNC.write(buf, initial, true);
            var client = ImprintedSurfaces.SYNC.read(holder, buf, null);
            assertNotNull(client);
            assertEquals(tiles.size(), client.section(0).size());
            var removed = tiles.removeFirst();
            var kept = client.tilesAt(tiles.getFirst().pos()).getFirst();
            var replacement = ImprintTileSamples.tile(new BlockPos(15, 0, 15), Direction.UP, true, PlasticMaterial.UNIVERSAL, ink);
            tiles.add(replacement);
            var updated = new ImprintedSurfaces(tiles, initial);
            ImprintedSurfaces.SYNC.write(buf, updated, false);
            var changed = ImprintedSurfaces.SYNC.read(holder, buf, client);
            assertNotNull(changed);
            assertTrue(changed.tilesAt(removed.pos()).isEmpty());
            assertSame(kept, changed.tilesAt(kept.pos()).getFirst());
            assertEquals(ink, changed.tilesAt(replacement.pos()).getFirst().areas());
        } finally {
            buf.release();
        }
    }

    @Test
    void colorsMergeAtExactFractionalBoundaries() {
        double seam = 3.141592653589793;
        double edge = Math.nextUp(seam);
        var merged = ImprintTile.coverageOf(List.of(new Area(0.125, 0.25, seam, 5, 0x800000FF),
            new Area(seam, 0.25, 9.75, 3, 0x4000FF00), new Area(seam, 3, 9.75, 5, 0xFF00CC00)));
        assertEquals(List.of(new Area(0.125, 0.25, 9.75, 5, -1)), merged);
        var slit = ImprintTile.coverageOf(List.of(new Area(0, 0, seam, 2, -1), new Area(edge, 0, 6, 2, -1)));
        assertEquals(2, slit.size());
        assertEquals(seam, slit.getFirst().endX());
        assertEquals(edge, slit.getLast().x());
    }

    @Test
    void integerRunsIgnoreInkColorAndPreserveHoles() {
        var pixels = new ArrayList<Area>();
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                pixels.add(new Area(x, y, x + 1, y + 1, 0x80000000 | x | y << 8));
            }
        }
        assertEquals(List.of(new Area(0, 0, 16, 16, -1)), ImprintTile.coverageOf(pixels));
        var hole = pixels.remove(8 * 16 + 9);
        var coverage = ImprintTile.coverageOf(pixels);
        assertTrue(Area.intersect(coverage, List.of(hole)).isEmpty());
        assertEquals(255, coverage.stream().mapToDouble(ImprintCoverageTest::size).sum());
    }

    @Test
    void repeatedOverpaintCompactsInkAndKeepsFractionalSlit() {
        int ink = 0x806688AA;
        var tile = ImprintTileSamples.tile(BlockPos.ZERO, Direction.UP, false, PlasticMaterial.UNIVERSAL,
            List.of(new Area(0, 0, 16, 16, ink)));
        for (var cut : List.of(new Area(8, 4, 16, 8, -1), new Area(8, 0, 16, 4, -1), new Area(8, 8, 16, 16, -1))) {
            tile = tile.withAreas(Area.subtract(tile.areas(), List.of(cut)));
        }
        assertEquals(List.of(new Area(0, 0, 8, 16, ink)), tile.areas());
        double seam = 3.125;
        double edge = Math.nextUp(seam);
        var split = tile.withAreas(List.of(new Area(0, 0, seam, 1, ink), new Area(0, 1, seam, 2, ink),
            new Area(edge, 0, 8, 1, ink), new Area(edge, 1, 8, 2, ink)));
        assertEquals(List.of(new Area(0, 0, seam, 2, ink), new Area(edge, 0, 8, 2, ink)), split.areas());
    }

    @Test
    void complementaryCheckerboardsOnlyOverlapAfterCrossingTheirBoundary() {
        List<Area> black = new ArrayList<>();
        List<Area> white = new ArrayList<>();
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                var cells = (x + y) % 2 == 0 ? black : white;
                cells.add(new Area(x, y, x + 1, y + 1, -1));
            }
        }
        assertFalse(Area.anyOverlap(black, white));
        white.set(0, white.getFirst().move(-0.125, 0));
        assertTrue(Area.anyOverlap(black, white));
    }

    @Test
    void maskLeavesHolesAndRetainsUnderlyingInk() {
        var paint = new Area(0.25, 0.375, 15.75, 15.625, 0x7F765432);
        List<Area> mask = new ArrayList<>();
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                if ((x + y) % 2 == 0) {
                    mask.add(new Area(x, y, x + 1, y + 1, -1));
                }
            }
        }
        var remaining = Area.subtract(List.of(paint), mask);
        assertTrue(remaining.stream().allMatch(area -> area.color() == paint.color()));
        assertTrue(Area.intersect(remaining, mask).isEmpty());
        double removed = Area.intersect(List.of(paint), mask).stream().mapToDouble(ImprintCoverageTest::size).sum();
        assertEquals(size(paint) - removed, remaining.stream().mapToDouble(ImprintCoverageTest::size).sum(), 1e-10);
    }

    @Test
    void fractionalPlacementKeepsBothHalvesAcrossSectionBoundary() {
        var anchor = new BlockPos(15, -1, 0);
        var frame = new ImprintPlacement.Frame(anchor, Direction.SOUTH, 15.625, -0.25, 1);
        var split = ImprintPlacement.split(frame, List.of(new Area(0, 0, 1, 1, 0x80ABCDEF)));
        assertEquals(4, split.size());
        assertEquals(List.of(new Area(15.625, 15.75, 16, 16, 0x80ABCDEF)), split.get(anchor.above()));
        assertEquals(List.of(new Area(0, 0, 0.625, 0.75, 0x80ABCDEF)), split.get(anchor.east()));
        assertEquals(1, split.values().stream().flatMap(List::stream).mapToDouble(ImprintCoverageTest::size).sum());
    }

    @Test
    void sectionLookupAndCodecKeepLayerOrderAndBackFragments() {
        var pos = new BlockPos(3, -1, 4);
        var ink = List.of(new Area(0.17, 0.29, 2.83, 3.91, 0x80345678));
        var sheet = new UUID(1, 9);
        var wall = new ImprintTile(pos, pos, sheet, Direction.UP, 0.01, true, PlasticMaterial.UNIVERSAL, DyeColor.WHITE, ink);
        var back = new ImprintTile(pos.below(), pos, sheet, Direction.UP, 1.01, true, PlasticMaterial.UNIVERSAL, DyeColor.WHITE, ink);
        var sticker = ImprintTileSamples.tile(pos, Direction.UP, false, PlasticMaterial.CLEAR, ink);
        var next = ImprintTileSamples.tile(pos.above(), Direction.NORTH, false, PlasticMaterial.UNIVERSAL, ink);
        var encoded = ImprintTile.CODEC.listOf().encodeStart(NbtOps.INSTANCE, List.of(wall, back, sticker, next)).getOrThrow();
        var data = ImprintedSurfaces.CODEC.parse(NbtOps.INSTANCE, encoded).getOrThrow();
        assertEquals(List.of(sheet, sticker.sheetId()), data.section(-16).stream().map(ImprintTile::sheetId).toList());
        assertEquals(List.of(next.sheetId()), data.section(0).stream().map(ImprintTile::sheetId).toList());
        assertEquals(ink, data.tilesAt(pos.below()).getFirst().areas());
        assertTrue(data.tilesAt(pos).getFirst().wallpaper());
        assertFalse(data.tilesAt(pos).getLast().wallpaper());
    }

    @Test
    void axeSegmentMatchesShapeClipOnEveryFace() {
        var pos = new BlockPos(29_999_980, -16, -29_999_980);
        var origin = Vec3.atLowerCornerOf(pos);
        var ink = List.of(new Area(1, 1, 15, 15, -1));
        for (var face : Direction.values()) {
            for (double depth : List.of(0.01, 1d, 1.01)) {
                var tile = new ImprintTile(pos, pos, new UUID(1, 2), face, depth, true,
                    PlasticMaterial.UNIVERSAL, DyeColor.WHITE, ink);
                double middle = (Math.max(0, tile.backDepth()) + Math.min(1, depth)) / 2;
                var outside = origin.add(tile.point(8, 8, 2));
                var across = origin.add(tile.point(8, 8, -1));
                var inside = origin.add(tile.point(8, 8, middle));
                var boundary = origin.add(tile.point(8, 8, 1));
                assertNotNull(tile.clipSelection(outside, across));
                for (var ray : List.of(
                    List.of(outside, across), List.of(across, outside), List.of(inside, outside), List.of(outside, boundary),
                    List.of(origin.add(tile.point(3, 4, 4)), origin.add(tile.point(14, 9, -2))),
                    List.of(origin.add(tile.point(8, 8, 3)), origin.add(tile.point(8, 8, 3 + (middle - 3) * 1000))),
                    List.of(origin.add(tile.point(-4, 8, middle)), origin.add(tile.point(18, 8, middle))),
                    List.of(origin.add(tile.point(-4, 8, 0.5)), origin.add(tile.point(18, 8, 0.5))),
                    List.of(origin.add(tile.point(0, 0, 2)), origin.add(tile.point(0, 0, -1)))
                )) {
                    var expected = tile.selectionShape().clip(ray.getFirst(), ray.getLast(), pos);
                    var actual = tile.clipSelection(ray.getFirst(), ray.getLast());
                    if (expected == null || actual == null) {
                        assertSame(expected, actual);
                    } else {
                        assertEquals(expected.getLocation(), actual.getLocation());
                        assertEquals(expected.getBlockPos(), actual.getBlockPos());
                        assertEquals(expected.getDirection(), actual.getDirection());
                        assertEquals(expected.isInside(), actual.isInside());
                    }
                }
                assertNull(tile.withAreas(List.of()).clipSelection(outside, across));
            }
        }
    }

    @Test
    void selectionPreservesHolesAndThicknessOnAllFaces() {
        var ring = List.of(new Area(0.125, 0.25, 15.875, 4, -1), new Area(0.125, 4, 4, 12, 0xFF333333),
            new Area(12, 4, 15.875, 12, -1), new Area(0.125, 12, 15.875, 15.75, -1));
        for (var face : Direction.values()) {
            for (boolean wallpaper : List.of(true, false)) {
                var tile = ImprintTileSamples.tile(BlockPos.ZERO, face, wallpaper, PlasticMaterial.UNIVERSAL, ring);
                var shape = Shapes.empty();
                for (var area : ring) {
                    var first = tile.point(area.x(), area.y(), tile.backDepth());
                    var last = tile.point(area.endX(), area.endY(), tile.depth());
                    shape = Shapes.or(shape, Shapes.box(Math.min(first.x, last.x), Math.min(first.y, last.y), Math.min(first.z, last.z),
                        Math.max(first.x, last.x), Math.max(first.y, last.y), Math.max(first.z, last.z)));
                }
                assertFalse(Shapes.joinIsNotEmpty(shape, tile.selectionShape(), BooleanOp.NOT_SAME));
                assertSame(tile.selectionShape(), tile.selectionShape());
                assertFalse(tile.contains(8, 8));
            }
        }
    }

    private static double size(Area area) {
        return (area.endX() - area.x()) * (area.endY() - area.y());
    }
}
