package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.platform.NativeImage;
import dev.anvilcraft.plasticraft.api.texture.GeneratedPlasticTexture;
import dev.anvilcraft.plasticraft.molding.bake.MoldingQuad;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticSurfaceAdapter;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MagneticOverlayTest {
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
    void magnetizingOneRowPreservesTheOtherColorsAndTransparency() throws IOException {
        var surfaces = MoldedPlasticSurfaceAdapter.adaptWithLayout(List.of(panel(16, 16), panel(48, 2), panel(11, 9)));
        var layout = surfaces.textureLayout();
        int width = layout.atlasWidth();
        int height = layout.atlasHeight();
        int[] pixels = new int[width * height];
        Arrays.fill(pixels, 0x60909090);
        var base = new GeneratedPlasticTexture(layout, pixels, new byte[pixels.length]);
        String path = "/assets/anvilcraftplasticraft/textures/entity/plastic_magnetic_overlay.png";
        try (var stream = MagneticOverlayTest.class.getResourceAsStream(path);
             var overlay = NativeImage.read(Objects.requireNonNull(stream));
             var atlas = new NativeImage(width, height * 2, true)) {
            PlasticTextureSpriteSource.writePixels(atlas, 0, base, null);
            PlasticTextureSpriteSource.writePixels(atlas, height, base, new MagneticOverlay(overlay));
            int[] result = PlasticTextureSpriteSource.toArgbPixels(atlas);
            assertArrayEquals(pixels, Arrays.copyOf(result, pixels.length));
            for (var region : layout.regions().values()) {
                boolean warm = false;
                boolean cool = false;
                for (int y = -1; y <= region.height(); y++) {
                    for (int x = -1; x <= region.width(); x++) {
                        int start = pixels.length + region.y() * width + region.x();
                        int color = result[start + y * width + x];
                        assertEquals(base.argbAt(region.x() + x, region.y() + y) >>> 24, color >>> 24);
                        int u = Math.clamp(x, 0, region.width() - 1);
                        int v = Math.clamp(y, 0, region.height() - 1);
                        assertEquals(result[start + v * width + u], color);
                        if (x != u || y != v || color == pixels[0]) {
                            continue;
                        }
                        int opposite = start + (region.height() - 1 - y) * width + region.width() - 1 - x;
                        assertNotEquals(pixels[0], result[opposite]);
                        warm |= x < region.width() / 2 && (color >> 16 & 255) > (color & 255);
                        cool |= x >= region.width() / 2 && (color >> 16 & 255) < (color & 255);
                    }
                }
                assertTrue(warm && cool, region.toString());
            }
            PlasticTextureSpriteSource.writePixels(atlas, height, base, null);
            assertArrayEquals(pixels, Arrays.copyOfRange(PlasticTextureSpriteSource.toArgbPixels(atlas), pixels.length, 2 * pixels.length));
        }
    }

    private static MoldingQuad panel(int width, int height) {
        return new MoldingQuad(MoldingVec3.ZERO, new MoldingVec3(width, 0, 0), new MoldingVec3(width, height, 0),
            new MoldingVec3(0, height, 0), new MoldingVec3(0, 0, 1), true);
    }
}
