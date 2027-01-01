package dev.anvilcraft.plasticraft.client.renderer;

import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPattern;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPlacement;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintTile;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintTile.Area;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintTileSamples;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ImprintCornersTest {
    private static final double BIAS = 1d / 512;
    private static final Area FULL = new Area(0, 0, 16, 16, -1);
    private static final List<Area> PATCHES = List.of(new Area(0, 0, 8, 16, -1),
        new Area(8, 0, 16, 5, 0xFF445566), new Area(8, 5, 16, 16, 0xFF778899));

    @Test
    void uniformRotatedSheetOnlyJoinsAcrossFullySupportedEquallyLitCells() {
        int[] pixels = new int[256];
        Arrays.fill(pixels, -1);
        var tiles = ImprintTileSamples.place(new ImprintPlacement.Print(new ImprintPattern(16, 16, pixels), 45));
        var nearby = ImprintedSurfaceRenderer.neighboringTiles(BlockPos.ZERO, tiles, pos -> null);
        var full = new ImprintCorners.Section(nearby, tiles, tile -> 0);
        assertEquals(1, tiles.stream().mapToInt(tile -> full.visibleWallpaper(tile).size()).sum());
        assertEquals(4, tiles.stream().mapToInt(tile -> full.rim(tile).size()).sum());
        var shaded = new ImprintCorners.Section(nearby, tiles, tile -> tile.pos().getX());
        assertTrue(tiles.stream().allMatch(tile -> shaded.visibleWallpaper(tile) == tile.areas()));
        var partial = tiles.subList(1, tiles.size());
        var clipped = new ImprintCorners.Section(ImprintedSurfaceRenderer.neighboringTiles(BlockPos.ZERO, partial, pos -> null),
            partial, tile -> 0);
        assertTrue(partial.stream().allMatch(tile -> clipped.visibleWallpaper(tile) == tile.areas()));
    }

    @Test
    void rotatedPaintSharesJunctionsBetweenLongAndShortEdges() {
        var pattern = new ImprintPattern(4, 2, new int[]{-1, -1, -1, -1, -2, -3, -3, -3});
        var ink = new ImprintPlacement.Print(pattern, 1).ink();
        var tile = tile(BlockPos.ZERO, Direction.UP, ink);
        var section = new ImprintCorners.Section(Map.of(BlockPos.ZERO, List.of(tile)));
        var middle = ink.get(1).vertices().get(1);
        var junction = tile.point(middle.u(), middle.v(), tile.depth() + BIAS);
        double total = 0;
        for (var part : ink) {
            var patches = front(section, tile, part);
            assertTrue(patches.stream().flatMap(Arrays::stream).anyMatch(junction::equals));
            total += area(patches, tile.face());
        }
        assertEquals(8d / 256, total, 1e-12);
    }

    @Test
    void pairedEdgesCloseTrihedralCapsAndMismatchedPaint() {
        BlockPos pos = new BlockPos(29_999_984, 80, -29_999_985);
        var tiles = Arrays.stream(Direction.values())
            .map(face -> tile(pos, face, face == Direction.SOUTH ? PATCHES : List.of(FULL))).toList();
        var section = new ImprintCorners.Section(Map.of(pos, tiles));
        Map<Segment, Integer> uses = new HashMap<>();
        for (var tile : tiles) {
            var faces = new ArrayList<Vec3[]>();
            for (var area : tile.areas()) {
                List<Vec3[]> patches = front(section, tile, area);
                assertEquals((area.endX() - area.x()) * (area.endY() - area.y()) / 256, area(patches, tile.face()), 1e-12);
                faces.addAll(patches);
            }
            for (var edge : section.rim(tile)) {
                section.at(pos).emit(tile, edge, BIAS, faces::add);
            }
            for (Vec3[] polygon : faces) {
                for (int i = 0; i < 4; i++) {
                    Vec3 from = polygon[i];
                    Vec3 to = polygon[(i + 1) % 4];
                    if (!from.equals(to)) {
                        uses.merge(Segment.of(from, to), 1, Integer::sum);
                    }
                }
            }
        }
        assertTrue(uses.size() > 24);
        uses.forEach((segment, count) -> assertEquals(2, count.intValue(), segment.toString()));
    }

    @Test
    void coplanarSectionBoundarySharesFractionalVertex() {
        BlockPos pos = new BlockPos(-17, 3, 8);
        ImprintTile left = tile(pos, Direction.SOUTH, List.of(FULL));
        ImprintTile right = tile(pos.east(), Direction.SOUTH, List.of(new Area(0, 0, 16, 6.25, -1),
            new Area(0, 6.25, 16, 16, 0xFF778899)));
        var tiles = Map.of(pos, List.of(left), pos.east(), List.of(right));
        var section = new ImprintCorners.Section(tiles);
        Vec3 expected = left.point(16, 6.25, 1 + BIAS);
        List<Vec3[]> patches = front(section, left, FULL);
        assertEquals(2, patches.size());
        assertTrue(patches.stream().flatMap(Arrays::stream).anyMatch(expected::equals));
        assertEquals(1, area(patches, Direction.SOUTH), 1e-12);
        for (var area : right.areas()) {
            assertTrue(front(section, right, area).stream().flatMap(Arrays::stream)
                .map(point -> point.add(1, 0, 0)).anyMatch(expected::equals));
        }
    }

    @Test
    void fractionalCutSharesFloatCoordinatesWithInsertedVertex() {
        double cut = 41d / 3;
        BlockPos pos = new BlockPos(15, 48, -16);
        ImprintTile left = tile(pos, Direction.SOUTH, List.of(FULL));
        ImprintTile right = tile(pos.east(), Direction.SOUTH, List.of(new Area(0, 0, 16, cut, -1),
            new Area(0, cut, 16, 16, 0xFF778899)));
        var section = new ImprintCorners.Section(Map.of(pos, List.of(left), right.pos(), List.of(right)));
        Vec3 source = right.point(0, cut, 1 + BIAS);
        Vec3 inserted = front(section, left, FULL).stream().flatMap(Arrays::stream)
            .filter(point -> point.x == 1 && point.y > 0 && point.y < 1).findFirst().orElseThrow();
        assertTrue((float) source.y != (float) inserted.y);
        assertEquals(ImprintCorners.coordinate(source.y, 0), ImprintCorners.coordinate(inserted.y, 0));
        assertEquals(ImprintCorners.coordinate(source.x, 0) + 16, ImprintCorners.coordinate(inserted.x, 15));
        assertEquals(ImprintCorners.coordinate(source.z, 0), ImprintCorners.coordinate(inserted.z, 0));
    }

    @Test
    void bevelContinuesAcrossSectionBoundaryWithNoInternalCap() {
        BlockPos left = new BlockPos(15, 0, 15);
        BlockPos right = left.east();
        var leftTiles = List.of(tile(left, Direction.UP, List.of(FULL)), tile(left, Direction.SOUTH, List.of(FULL)));
        var rightTiles = List.of(tile(right, Direction.UP, List.of(FULL)), tile(right, Direction.SOUTH, List.of(FULL)));
        var section = new ImprintCorners.Section(Map.of(left, leftTiles, right, rightTiles));
        var crossings = new HashMap<Segment, Integer>();
        for (var tiles : List.of(leftTiles, rightTiles)) {
            for (var tile : tiles) {
                var side = tile.face() == Direction.UP ? ImprintRim.Side.BOTTOM : ImprintRim.Side.TOP;
                var edge = section.rim(tile).stream().filter(rim -> rim.side() == side).findFirst().orElseThrow();
                var patches = new ArrayList<Vec3[]>();
                section.at(tile.pos()).emit(tile, edge, BIAS, patches::add);
                double shift = tile.pos().getX() - left.getX();
                for (var patch : patches) {
                    assertTrue(Arrays.stream(patch).anyMatch(point -> point.x + shift != 1));
                    for (int i = 0; i < 4; i++) {
                        Vec3 a = patch[i].add(shift, 0, 0);
                        Vec3 b = patch[(i + 1) % 4].add(shift, 0, 0);
                        if (a.x == 1 && b.x == 1 && !a.equals(b)) {
                            crossings.merge(Segment.of(a, b), 1, Integer::sum);
                        }
                    }
                }
            }
        }
        assertEquals(2, crossings.size());
        crossings.forEach((segment, count) -> assertEquals(2, count.intValue(), segment.toString()));
    }

    @Test
    void reversedUnconnectedFaceAddsNoSplits() {
        ImprintTile front = tile(BlockPos.ZERO, Direction.SOUTH, List.of(FULL));
        ImprintTile behind = tile(BlockPos.ZERO.south(), Direction.NORTH, PATCHES);
        var section = new ImprintCorners.Section(Map.of(front.pos(), List.of(front), behind.pos(), List.of(behind)));
        assertEquals(1, front(section, front, FULL).size());
    }

    @Test
    void coveredWallpaperKeepsContourAcrossBothDepths() {
        var wallpaper = ImprintTileSamples.tile(BlockPos.ZERO, Direction.SOUTH, true, PlasticMaterial.UNIVERSAL, List.of(FULL));
        var sticker = tile(BlockPos.ZERO, Direction.SOUTH, List.of(new Area(4, 4, 8, 12, -1), new Area(8, 4, 12, 12, 0xFF334455)));
        var section = new ImprintCorners.Section(Map.of(BlockPos.ZERO, List.of(wallpaper, sticker)));
        var covered = section.coveredWallpaper(wallpaper);
        assertEquals(List.of(new Area(4, 4, 12, 12, -1)), covered);
        double lower = BIAS - 1d / 8192;
        var inset = front(section, wallpaper, covered.getFirst(), lower);
        var exposed = section.visibleWallpaper(wallpaper).stream().flatMap(part -> front(section, wallpaper, part).stream()).toList();
        assertEquals(0.25, area(inset, Direction.SOUTH), 1e-12);
        assertEquals(0.75, area(exposed, Direction.SOUTH), 1e-12);
        for (int x : new int[]{4, 12}) {
            for (int y : new int[]{4, 12}) {
                assertTrue(exposed.stream().flatMap(Arrays::stream).anyMatch(wallpaper.point(x, y, 1 + BIAS)::equals));
                assertTrue(inset.stream().flatMap(Arrays::stream).anyMatch(wallpaper.point(x, y, 1 + lower)::equals));
            }
        }
    }

    @Test
    void alignedNoiseRetainsOneQuadPerPixel() {
        List<Area> pixels = new ArrayList<>();
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                pixels.add(new Area(x, y, x + 1, y + 1, 0xFF000000 | x + 16 * y));
            }
        }
        ImprintTile tile = tile(BlockPos.ZERO, Direction.UP, pixels);
        var section = new ImprintCorners.Section(Map.of(tile.pos(), List.of(tile)));
        assertEquals(4, section.materialRim(tile).size());
        assertEquals(64, section.rim(tile).size());
        for (var pixel : pixels) {
            assertTrue(section.at(tile.pos()).isUnsplitPixel(pixel));
            assertEquals(1, front(section, tile, pixel).size());
        }
    }

    @Test
    void adjacentFractionalNodeSplitsAnIntegerPixel() {
        var pixel = new Area(15, 6, 16, 7, -1);
        var left = tile(BlockPos.ZERO, Direction.SOUTH, List.of(pixel));
        var right = tile(left.pos().east(), Direction.SOUTH, List.of(new Area(0, 6, 1, 6.5, -1)));
        var section = new ImprintCorners.Section(Map.of(left.pos(), List.of(left), right.pos(), List.of(right)));
        assertFalse(section.at(left.pos()).isUnsplitPixel(pixel));
        assertTrue(front(section, left, pixel).stream().flatMap(Arrays::stream)
            .anyMatch(left.point(16, 6.5, 1 + BIAS)::equals));
    }

    @Test
    void pixelSweepMatchesEveryOrderedEdgeAndNode() {
        Random random = new Random(0xFA165EEDL);
        int[] palette = {0, -1, 0x80123456, 0xFF882211};
        for (int sample = 0; sample < 32; sample++) {
            var areas = new ArrayList<Area>();
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    if (sample != 0 && random.nextInt(5) == 0) {
                        continue;
                    }
                    int color = sample == 0 ? 0 : palette[random.nextInt(palette.length)];
                    areas.add(new Area(x, y, x + 1, y + 1, color));
                }
            }
            Collections.shuffle(areas, random);
            assertSameBoundaries(areas);
            if (sample != 0) {
                areas.add(areas.getFirst());
                assertSameBoundaries(areas);
                areas.removeLast();
                var first = areas.getFirst();
                areas.set(0, new Area(first.x() + 0.25, first.y(), first.endX(), first.endY(), first.color()));
                assertSameBoundaries(areas);
            }
        }
    }

    private static void assertSameBoundaries(List<Area> areas) {
        List<Node> expectedNodes = new ArrayList<>();
        List<Node> actualNodes = new ArrayList<>();
        // 空邻片触发通用扫描，又不会给当前裁片增加任何边。
        var neighbor = new ImprintRim.Neighbor(ImprintRim.Side.LEFT, List.of());
        var expected = ImprintRim.boundaries(areas, List.of(neighbor),
            (side, line, coordinate) -> expectedNodes.add(new Node(side, line, coordinate)));
        var actual = ImprintRim.boundaries(areas, List.of(),
            (side, line, coordinate) -> actualNodes.add(new Node(side, line, coordinate)));
        assertEquals(expected, actual);
        assertEquals(expectedNodes, actualNodes);
    }

    private record Node(ImprintRim.Side orientation, double line, double coordinate) {
    }

    private static ImprintTile tile(BlockPos pos, Direction face, List<Area> areas) {
        return ImprintTileSamples.tile(pos, face, false, PlasticMaterial.UNIVERSAL, areas);
    }

    private static List<Vec3[]> front(ImprintCorners.Section section, ImprintTile tile, Area area) {
        return front(section, tile, area, BIAS);
    }

    private static List<Vec3[]> front(ImprintCorners.Section section, ImprintTile tile, Area area, double bias) {
        List<Vec3[]> result = new ArrayList<>();
        section.at(tile.pos()).front(tile, area, bias, result::add);
        return result;
    }

    private static double area(List<Vec3[]> faces, Direction direction) {
        Vec3 normal = Vec3.atLowerCornerOf(direction.getNormal());
        double total = 0;
        for (Vec3[] face : faces) {
            var diagonal = face[2].subtract(face[0]);
            total += face[1].subtract(face[0]).cross(diagonal).add(diagonal.cross(face[3].subtract(face[0]))).dot(normal) / 2;
        }
        return total;
    }

    private record Segment(Vec3 start, Vec3 end) {
        static Segment of(Vec3 a, Vec3 b) {
            int order = Double.compare(a.x, b.x);
            if (order == 0) {
                order = Double.compare(a.y, b.y);
            }
            if (order == 0) {
                order = Double.compare(a.z, b.z);
            }
            return order < 0 ? new Segment(a, b) : new Segment(b, a);
        }
    }
}
