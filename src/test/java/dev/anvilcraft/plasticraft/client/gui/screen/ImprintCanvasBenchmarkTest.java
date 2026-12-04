package dev.anvilcraft.plasticraft.client.gui.screen;

import com.mojang.blaze3d.platform.NativeImage;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ImprintCanvasBenchmarkTest {
    @Test
    void brushUpdatesMatchFullRepaint() {
        int size = ImprintCanvas.SIZE;
        int[] previous = new int[size * size];
        int[] display = previous.clone();
        long[] samples = new long[9];
        try (var image = new NativeImage(size, size, false); var reference = new NativeImage(size, size, false)) {
            ImprintCanvas.updateImage(image, display, null);
            for (int run = -4; run < samples.length; run++) {
                long start = System.nanoTime();
                for (int i = 0; i < 512; i++) {
                    int index = i * 31 % display.length;
                    display[index] ^= 0x8080ccff;
                    ImprintCanvas.updateImage(image, display, previous);
                    System.arraycopy(display, 0, previous, 0, display.length);
                }
                long elapsed = System.nanoTime() - start;
                ImprintCanvas.updateImage(reference, display, null);
                for (int y = 0; y < size; y++) {
                    for (int x = 0; x < size; x++) {
                        assertEquals(reference.getPixelRGBA(x, y), image.getPixelRGBA(x, y));
                    }
                }
                if (run >= 0) {
                    samples[run] = elapsed;
                }
            }
        }
        Arrays.sort(samples);
        System.out.printf(Locale.ROOT, "canvas brush_48x48_cpu_us=%.3f%n", samples[samples.length / 2] / 512e3);
    }
}
