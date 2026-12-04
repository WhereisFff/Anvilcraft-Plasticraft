package dev.anvilcraft.plasticraft.client.molding.editor;

import net.minecraft.client.renderer.Rect2i;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MoldingGuiTransformTest {
    @Test
    void scaledSlotBoundsUseScreenCoordinatesIncludingPartiallyCoveredPixels() {
        MoldingGuiTransform transform = new MoldingGuiTransform(0.75, 17, 23);
        Rect2i slot = transform.screenBounds(11, 7, 16, 16);
        assertEquals(25, slot.getX());
        assertEquals(28, slot.getY());
        assertEquals(13, slot.getWidth());
        assertEquals(13, slot.getHeight());
        assertTrue(MoldingGuiTransform.containsScreenPoint(slot, 25, 28));
        assertTrue(MoldingGuiTransform.containsScreenPoint(slot, 37.9, 40.9));
        assertFalse(MoldingGuiTransform.containsScreenPoint(slot, 38, 40));
        assertFalse(MoldingGuiTransform.containsScreenPoint(slot, 37, 41));
    }

    @Test
    void ingredientListSpaceStaysOutsideTheFittedChamberAfterResize() {
        for (int windowWidth : new int[]{320, 480, 960}) {
            int available = MoldingGuiTransform.availableWidth(windowWidth, true);
            MoldingGuiTransform transform = MoldingGuiTransform.fit(available, 300, 400, 240, 4, 3);
            Rect2i chamber = transform.screenBounds(0, 0, 400, 240);
            assertTrue(chamber.getX() + chamber.getWidth() <= available);
            assertFalse(MoldingGuiTransform.containsScreenPoint(chamber, available, 150));
            assertEquals(windowWidth, MoldingGuiTransform.availableWidth(windowWidth, false));
        }
    }
}
