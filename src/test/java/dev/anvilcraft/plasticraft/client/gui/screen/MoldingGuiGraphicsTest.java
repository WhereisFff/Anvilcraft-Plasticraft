package dev.anvilcraft.plasticraft.client.gui.screen;

import dev.anvilcraft.plasticraft.client.molding.editor.MoldingGuiTransform;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MoldingGuiGraphicsTest {
    @Test
    void visibleCanvasPixelsStayUnderThePointerWhenZoomingAndPanning() {
        int size = ImprintCanvas.SIZE;
        var view = new ImprintViewport();
        view.layout(230, 115, size, size, false);
        var frame = view.frame();
        var transform = new MoldingGuiTransform(0.75, 36, 23);
        var pose = new Matrix4f().translation(36, 23, 0).scale(0.75f, 0.75f, 1);
        var clip = MoldingGuiGraphics.scissorBounds(pose, 32, 18, 262, 133);
        for (int i = 0; i < size; i++) {
            double localX = frame.x() + (i + 0.5) * frame.width() / size;
            double localY = frame.y() + (i + 0.5) * frame.height() / size;
            double screenX = transform.toScreenX(32 + localX);
            double screenY = transform.toScreenY(18 + localY);
            assertTrue(screenX >= clip.left() && screenX < clip.right());
            assertTrue(screenY >= clip.top() && screenY < clip.bottom());
            assertEquals(i, frame.columnAt(transform.toLogicalX(screenX) - 32, size));
            assertEquals(i, frame.rowAt(transform.toLogicalY(screenY) - 18, size));
        }
        double pointerX = frame.x() + frame.width() - 1;
        double pointerY = frame.y() + frame.height() - 1;
        assertTrue(view.zoomAt(pointerX, pointerY, 1));
        assertEquals(size - 1, view.frame().columnAt(pointerX, size));
        assertEquals(size - 1, view.frame().rowAt(pointerY, size));
        view.pan(-7, -3);
        assertEquals(size - 1, view.frame().columnAt(pointerX - 7, size));
        assertEquals(size - 1, view.frame().rowAt(pointerY - 3, size));
    }

    @Test
    void clipsPannedCanvasAgainstTranslatedScaledViewport() {
        var pose = new Matrix4f().translation(36, 23, 0).scale(0.75f);
        var viewport = MoldingGuiGraphics.scissorBounds(pose, 13, 19, 113, 119);
        var centered = MoldingGuiGraphics.scissorBounds(pose, 15, 21, 111, 117);
        var panned = MoldingGuiGraphics.scissorBounds(pose, 47, 53, 143, 149);

        assertEquals(new ScreenRectangle(47, 38, 73, 73), centered.intersection(viewport));
        assertEquals(new ScreenRectangle(71, 62, 50, 51), panned.intersection(viewport));
    }
}
