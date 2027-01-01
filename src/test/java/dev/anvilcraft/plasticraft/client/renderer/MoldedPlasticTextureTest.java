package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.platform.NativeImage;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MoldedPlasticTextureTest {
    @Test
    void magneticOverlayBlendsEachSpriteFrameWithoutChangingItsTransparency() {
        try (var mask = new NativeImage(16, 16, true);
             var image = new NativeImage(32, 32, false)) {
            mask.setPixelRGBA(2, 2, 0x80602010);
            var overlay = new MagneticOverlay(mask);
            int base = 0xC0E0D0B0;
            image.fillRect(0, 0, 32, 32, base);
            overlay.apply(image, 16, 16, 0.5f);
            for (int y = 0; y < 32; y++) {
                for (int x = 0; x < 32; x++) {
                    int color = image.getPixelRGBA(x, y);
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
}
