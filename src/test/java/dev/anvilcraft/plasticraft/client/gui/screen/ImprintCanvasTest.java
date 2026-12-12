package dev.anvilcraft.plasticraft.client.gui.screen;

import dev.anvilcraft.plasticraft.molding.imprint.ImprintPattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class ImprintCanvasTest {
    @Test
    void eraserReachesRadiusAndRespectsSelection() {
        int side = ImprintCanvas.SIZE;
        int[] pixels = new int[side * side];
        Arrays.fill(pixels, -1);
        var selection = new ImprintSelection(side, side);
        selection.begin(ImprintCanvas.SelectionMode.RECTANGLE, (x, y) -> pixels[y * side + x], 2, 2);
        selection.drag(20, 20, false, false);
        selection.finish();
        ImprintCanvas.eraseCircle(pixels, selection, 4, 4, 5);
        assertEquals(0, pixels[4 * side + 9]);
        assertEquals(0, pixels[8 * side + 7]);
        assertEquals(-1, pixels[8 * side + 8]);
        assertEquals(-1, pixels[4 * side + 1]);
        selection.clear();
        ImprintCanvas.eraseCircle(pixels, selection, 0, 0, 0);
        assertEquals(0, pixels[0]);
        assertEquals(-1, pixels[1]);
    }

    @Test
    void recoveringDraftPreservesAlphaAndEarlierExports(@TempDir Path directory) throws IOException {
        var first = new ImprintPattern(2, 2, new int[]{0, 0x80AA5533, 0xFFFFFFFF, 0xFF0055AA});
        var second = new ImprintPattern(2, 2, new int[]{-1, 0, 0x40005522, 0});
        Path firstFile = ImprintTextureBrowser.writePng(directory, first);
        Path secondFile = ImprintTextureBrowser.writePng(directory, second);
        assertNotEquals(firstFile, secondFile);
        assertArrayEquals(first.pixels(), ImprintTextureBrowser.readImage(firstFile).preview().getRGB(0, 0, 2, 2, null, 0, 2));
        assertArrayEquals(second.pixels(), ImprintTextureBrowser.readImage(secondFile).preview().getRGB(0, 0, 2, 2, null, 0, 2));
    }
}
