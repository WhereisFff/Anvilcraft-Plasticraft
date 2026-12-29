package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.platform.NativeImage;
import dev.anvilcraft.plasticraft.client.molding.scene.ModelAtlasLayout;
import dev.anvilcraft.plasticraft.molding.machine.PrintingPalette;
import dev.anvilcraft.plasticraft.molding.model.MoldingTextures;
import net.minecraft.util.FastColor;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MoldingAtlasTest {
    @Test
    void twoPigmentPrintsKeepAlphaAndGraysButReplaceUnsupportedPrimaries() {
        for (var palette : List.of(PrintingPalette.FULL, PrintingPalette.RED_YELLOW, PrintingPalette.RED_BLUE,
            PrintingPalette.YELLOW_BLUE)) {
            assertEquals(0x80444444, MoldingAtlas.convert(0x80444444, palette));
            assertEquals(0, MoldingAtlas.convert(0, palette));
        }
        assertEquals(0x80112233, MoldingAtlas.convert(0x80112233, PrintingPalette.FULL));
        int warm = MoldingAtlas.convert(0x800000FF, PrintingPalette.RED_YELLOW);
        assertEquals(0x80FF0000, warm & 0xFFFF00FF);
        assertTrue((warm & 0x0000FF00) != 0);
        assertEquals(0x80FF00FF, MoldingAtlas.convert(0x8000FF00, PrintingPalette.RED_BLUE));
        assertEquals(0x8000FF00, MoldingAtlas.convert(0x80FF0000, PrintingPalette.YELLOW_BLUE));
        assertEquals(0x80FFFF00, MoldingAtlas.convert(0x80FFFF00, PrintingPalette.YELLOW_BLUE));
    }

    @Test
    void animationUploadsOnlyWhenDueAndInterpolatesAcrossTheLoop() {
        var frames = List.of(new MoldingTextures.Frame(1, 4), new MoldingTextures.Frame(0, 2));
        var region = new ModelAtlasLayout.Region(1, 1, 1, 1);
        var pixels = new int[]{0xFF0000FF, 0xFFFF0000};
        try (var target = new NativeImage(3, 3, false)) {
            var animation = new MoldingAtlas.Animation(new MoldingTextures.Image(1, 1, 2, false, frames), region, pixels);
            assertFalse(animation.translucent());
            var cutout = new int[]{0, 0xFFFFFFFF};
            assertFalse(new MoldingAtlas.Animation(new MoldingTextures.Image(1, 1, 2, false, frames), region, cutout).translucent());
            assertTrue(new MoldingAtlas.Animation(new MoldingTextures.Image(1, 1, 2, true, frames), region, cutout).translucent());
            animation.draw(target, 0, 1, 1);
            assertEquals(pixels[1], FastColor.ABGR32.fromArgb32(target.getPixelRGBA(1, 1)));
            assertEquals(pixels[1], FastColor.ABGR32.fromArgb32(target.getPixelRGBA(0, 0)));
            assertFalse(animation.changed(3));
            assertTrue(animation.changed(4));
            animation.draw(target, 4, 1, 1);
            assertEquals(pixels[0], FastColor.ABGR32.fromArgb32(target.getPixelRGBA(1, 1)));
            var smooth = new MoldingAtlas.Animation(new MoldingTextures.Image(1, 1, 2, true, frames), region, pixels);
            smooth.draw(target, 5, 1, 1);
            assertEquals(0xFF800080, FastColor.ABGR32.fromArgb32(target.getPixelRGBA(1, 1)));
            smooth.draw(target, 6, 1, 1);
            assertEquals(pixels[1], FastColor.ABGR32.fromArgb32(target.getPixelRGBA(1, 1)));
        }
    }
}
