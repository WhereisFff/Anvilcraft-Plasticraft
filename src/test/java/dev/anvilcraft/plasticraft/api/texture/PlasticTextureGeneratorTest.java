package dev.anvilcraft.plasticraft.api.texture;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlasticTextureGeneratorTest {
    private static final List<PlasticSurface.Point> CORNERS = List.of(
        new PlasticSurface.Point(0, 0, 0), new PlasticSurface.Point(1, 0, 0),
        new PlasticSurface.Point(1, 1, 0), new PlasticSurface.Point(0, 1, 0)
    );
    private static final PlasticSurface.Point NORMAL = new PlasticSurface.Point(0, 0, 1);

    @Test
    void nativeSquaresPreserveTheArtistsPixels() throws IOException {
        for (String kind : List.of("universal", "engineering", "heat_resistant", "elastic", "clear")) {
            for (int size : List.of(8, 16, 32, 48)) {
                PlasticGrayscaleImage base = base(kind, size);
                for (int y = 0; y < size; y++) {
                    for (int x = 0; x < size; x++) {
                        assertEquals(base.normalizedLevelAt(x, y), base.normalizedLevelAtResampled(x, y, size, size));
                    }
                }
            }
        }
    }

    @Test
    void longGlassPanelsRetainBothDiagonalReflectionsAndEvenBorders() throws IOException {
        PlasticBaseTextureSet bases = bases("clear");
        for (int side : List.of(8, 16, 32)) {
            PlasticGrayscaleImage square = bases.select(side, side);
            for (int length : List.of(37, 48, 77)) {
                PlasticGrayscaleImage base = bases.select(length, side);
                for (int y = 0; y < side; y++) {
                    for (int x = 0; x < side; x++) {
                        int expected = square.normalizedLevelAt(x, y);
                        int offset = x < side / 2 ? x : length - side + x;
                        assertEquals(expected, base.normalizedLevelAtResampled(offset, y, length, side));
                        assertEquals(square.normalizedLevelAt(y, x), base.normalizedLevelAtResampled(y, offset, side, length));
                    }
                }
            }
        }
    }

    @Test
    void reducingGlassKeepsTheHighlightsPaired() throws IOException {
        var bases = bases("clear");
        for (int side = 6; side <= 16; side++) {
            for (int width : List.of(side, 36)) {
                var image = bases.select(width, side);
                int body = image.normalizedLevelAtResampled(1, 1, width, side);
                int highlights = 0;
                for (int y = 1; y < side / 2; y++) {
                    for (int x = 1; x < width / 2; x++) {
                        int pixel = image.normalizedLevelAtResampled(x, y, width, side);
                        int opposite = image.normalizedLevelAtResampled(width - 1 - x, side - 1 - y, width, side);
                        assertEquals(pixel, opposite);
                        if (pixel > body) {
                            highlights++;
                        }
                    }
                }
                assertTrue(highlights > 0, width + "x" + side);
            }
        }
    }

    @Test
    void extendingEngineeringPanelsDoesNotStretchAnIsolatedGlint() throws IOException {
        var image = bases("engineering").select(48, 8);
        int body = image.normalizedLevelAt(3, 4);
        for (int x = 4; x < 44; x++) {
            assertEquals(body, image.normalizedLevelAtResampled(x, 4, 48, 8));
        }
        assertTrue(body < image.normalizedLevelAtResampled(44, 4, 48, 8));
    }

    @Test
    void narrowRibsKeepTheirBodyAndEndCaps() throws IOException {
        var bases = bases("clear");
        for (int thickness = 1; thickness <= 4; thickness++) {
            var image = bases.select(36, thickness);
            int center = thickness / 2;
            int end = image.normalizedLevelAtResampled(0, center, 36, thickness);
            assertTrue(end > image.normalizedLevelAtResampled(18, center, 36, thickness));
            assertTrue(end > image.normalizedLevelAtResampled(center, 18, thickness, 36));
        }
        var pin = bases.select(1, 1);
        assertTrue(pin.normalizedLevelAtResampled(0, 0, 1, 1) < pin.normalizedLevelAt(0, 0));
    }

    @Test
    void reducedPanelsKeepTheRecessOnAllFourSides() throws IOException {
        var bases = bases("engineering");
        for (int side = 5; side <= 16; side++) {
            int center = side / 2;
            var image = bases.select(side, side);
            for (int edge : List.of(0, side - 1)) {
                int inner = edge == 0 ? 1 : edge - 1;
                assertTrue(image.normalizedLevelAtResampled(center, edge, side, side)
                    > image.normalizedLevelAtResampled(center, inner, side, side));
                assertTrue(image.normalizedLevelAtResampled(edge, center, side, side)
                    > image.normalizedLevelAtResampled(inner, center, side, side));
            }
        }
    }

    @Test
    void invalidCutsCannotProvideZeroLengthNormals() {
        var a = new PlasticSurface.Uv(0, 0);
        var b = new PlasticSurface.Uv(1, 1);
        var c = new PlasticSurface.Uv(0, 1);
        for (var broken : List.of(List.of(a, b, b, c), List.of(a, new PlasticSurface.Uv(0.5, 0.5), b))) {
            assertThrows(IllegalArgumentException.class, () ->
                new PlasticSurface("cut", CORNERS.subList(0, broken.size()), NORMAL, 8, 8, false, 0, 0, broken));
        }
    }

    @Test
    void glassRimsFollowTheCutInsteadOfTheAtlasBounds() throws IOException {
        var trapezoid = List.of(new PlasticSurface.Uv(0, 0), new PlasticSurface.Uv(1, 0),
            new PlasticSurface.Uv(0.75, 1), new PlasticSurface.Uv(0.25, 1));
        var bases = bases("clear");
        var palette = palette("clear");
        for (var outline : List.of(trapezoid, trapezoid.reversed())) {
            var panel = new PlasticSurface("glass", CORNERS, NORMAL, 24, 12, true, 0, 0, outline);
            assertNotEquals(input(panel).shapeHash(), input(surface("glass", 24, 12, 0)).shapeHash());
            var glass = PlasticTextureGenerator.generateTransparent(input(panel), bases, palette);
            var tile = glass.layout().regions().get(panel.id());
            int body = glass.argbAt(tile.x() + 12, tile.y() + 9) >>> 24;
            for (int left : List.of(3, 4, 5)) {
                int y = tile.y() + left * 2 - 1;
                assertTrue(glass.argbAt(tile.x() + left, y) >>> 24 > body);
                assertTrue(glass.argbAt(tile.x() + 23 - left, y) >>> 24 > body);
            }
        }
    }

    @Test
    void shadingChangesColorWithoutChangingTheAmountOfLightTransmitted() throws IOException {
        var bases = bases("clear");
        var lit = surface("lit", 37, 12, 0);
        var shaded = surface("shaded", 37, 12, 2);
        var palette = palette("clear");
        var texture = PlasticTextureGenerator.generateTransparent(input(lit, shaded), bases, palette);
        var first = texture.layout().regions().get(lit.id());
        var second = texture.layout().regions().get(shaded.id());
        int rim = texture.argbAt(first.x(), first.y());
        int shadow = texture.argbAt(second.x(), second.y());
        int body = texture.argbAt(first.x() + 18, first.y() + 6);
        assertTrue((rim >>> 24) > (body >>> 24));
        assertTrue((rim >>> 24) < 255 && (body >>> 24) > 0);
        assertEquals(rim >>> 24, shadow >>> 24);
        assertTrue((rim & 0xFFFFFF) > (shadow & 0xFFFFFF));
    }

    @Test
    void tallAndWideRibsFitTogetherWithoutOverlappingGutters() {
        List<PlasticSurface> panels = new ArrayList<>();
        for (int i = 0; i < 128; i++) {
            String prefix = "rib_" + i;
            panels.add(surface(prefix + "_west", 4, 192, 0));
            panels.add(surface(prefix + "_east", 192, 4, 0));
            panels.add(surface(prefix + "_top", 3, 4, 0));
            panels.add(surface(prefix + "_bottom", 4, 3, 0));
            panels.add(surface(prefix + "_north", 192, 3, 0));
            panels.add(surface(prefix + "_south", 3, 192, 0));
        }
        var layout = PlasticTextureGenerator.layout(panels);
        assertEquals(layout, PlasticTextureGenerator.layout(panels.reversed()));
        boolean[] occupied = new boolean[layout.atlasWidth() * layout.atlasHeight()];
        for (var panel : panels) {
            var tile = layout.regions().get(panel.id());
            assertEquals(panel.pixelWidth(), tile.width());
            assertEquals(panel.pixelHeight(), tile.height());
            assertTrue(tile.x() > 0 && tile.x() + tile.width() < layout.atlasWidth());
            assertTrue(tile.y() > 0 && tile.y() + tile.height() < layout.atlasHeight());
            for (int y = tile.y() - 1; y <= tile.y() + tile.height(); y++) {
                for (int x = tile.x() - 1; x <= tile.x() + tile.width(); x++) {
                    int pixel = y * layout.atlasWidth() + x;
                    assertFalse(occupied[pixel]);
                    occupied[pixel] = true;
                }
            }
        }
    }

    @Test
    void nearlyFullAtlasReusesNarrowGapsAcrossRows() {
        List<PlasticSurface> panels = new ArrayList<>();
        for (int i = 0; i < 32; i++) {
            panels.add(surface("wide_" + i, 512, 510, 0));
            panels.add(surface("narrow_" + i, 496, 509, 0));
        }
        var layout = PlasticTextureGenerator.layout(panels);
        assertEquals(layout, PlasticTextureGenerator.layout(panels.reversed()));
        for (var panel : panels) {
            var tile = layout.regions().get(panel.id());
            assertEquals(panel.pixelWidth(), tile.width());
            assertEquals(panel.pixelHeight(), tile.height());
        }
    }

    @Test
    void fullHeightStripsCanShareARowButOversizedFacesAreRejected() {
        int extent = PlasticTextureGenerator.MAX_ATLAS_SIZE - 2;
        var strip = surface("strip", 1, extent, 0);
        var ledge = surface("ledge", 1022, 1, 0);
        var layout = PlasticTextureGenerator.layout(List.of(strip, ledge));
        assertEquals(layout.regions().get("strip").y(), layout.regions().get("ledge").y());
        assertThrows(IllegalArgumentException.class, () ->
            PlasticTextureGenerator.layout(List.of(surface("oversized", Integer.MAX_VALUE, 1, 0))));
        assertThrows(IllegalArgumentException.class, () -> PlasticTextureGenerator.layout(List.of(strip, strip)));
    }

    @Test
    void opaqueAndTransparentSurfacesShareLayoutLevelsAndPadding() throws IOException {
        var bases = bases("elastic");
        var palette = palette("elastic");
        var sheet = surface("sheet", 27, 12, 1);
        var strip = surface("strip", 2, 20, 0);
        var data = input(sheet, strip);
        var solid = PlasticTextureGenerator.generate(data, bases, palette);
        var glass = PlasticTextureGenerator.generateTransparent(data, bases, palette);
        assertEquals(solid.layout(), glass.layout());
        var reordered = PlasticTextureGenerator.generateTransparent(input(strip, sheet), bases, palette);
        assertArrayEquals(glass.toRgbaBytes(), reordered.toRgbaBytes());
        for (var tile : glass.layout().regions().values()) {
            for (int y = -1; y <= tile.height(); y++) {
                for (int x = -1; x <= tile.width(); x++) {
                    int u = tile.x() + x;
                    int v = tile.y() + y;
                    int level = solid.grayscaleLevelAt(u, v);
                    assertEquals(level, glass.grayscaleLevelAt(u, v));
                    assertEquals(palette.colorAt(data.paletteRow(), level), solid.argbAt(u, v));
                    int innerU = tile.x() + Math.clamp(x, 0, tile.width() - 1);
                    int innerV = tile.y() + Math.clamp(y, 0, tile.height() - 1);
                    assertEquals(glass.argbAt(innerU, innerV), glass.argbAt(u, v));
                    assertEquals(solid.argbAt(innerU, innerV), solid.argbAt(u, v));
                }
            }
        }
    }

    private static PlasticSurface surface(String id, int width, int height, int shade) {
        return new PlasticSurface(id, CORNERS, NORMAL, width, height, true, 0, shade);
    }

    private static PlasticTextureInput input(PlasticSurface... surfaces) {
        var faces = List.of(surfaces);
        return new PlasticTextureInput(PlasticTextureGenerator.VERSION, PlasticTextureInput.computeShapeHash(faces), faces,
            "base", "baseHash", "palette", "paletteHash", 0);
    }

    private static PlasticBaseTextureSet bases(String kind) throws IOException {
        return PlasticBaseTextureSet.of(base(kind, 8), base(kind, 16), base(kind, 32), base(kind, 48));
    }

    private static PlasticGrayscaleImage base(String kind, int size) throws IOException {
        var image = image("entity/" + kind + "_plastic_base_" + size + "x" + size);
        return PlasticGrayscaleImage.fromArgb(size, size, image.getRGB(0, 0, size, size, null, 0, size));
    }

    private static PlasticColorPalette palette(String kind) throws IOException {
        var image = image("colormap/" + kind + "_plastic_palette");
        int levels = image.getWidth();
        int rows = image.getHeight();
        return PlasticColorPalette.fromArgb(rows, levels, image.getRGB(0, 0, levels, rows, null, 0, levels));
    }

    private static BufferedImage image(String path) throws IOException {
        String resource = "/assets/anvilcraftplasticraft/textures/" + path + ".png";
        try (var stream = PlasticTextureGeneratorTest.class.getResourceAsStream(resource)) {
            return ImageIO.read(Objects.requireNonNull(stream, resource));
        }
    }
}
