package dev.anvilcraft.plasticraft.client.gui.floating;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WindowFadeTest {
    @Test
    void closingWhileOpeningStartsAtLastRenderedOpacity() {
        var fade = new WindowFade();
        assertEquals(0, fade.opacity(100));
        float partial = fade.opacity(145);
        assertTrue(partial > 0 && partial < 1);
        fade.close(156);
        assertEquals(partial, fade.opacity(156));
        assertFalse(fade.finished(156));
        float dimmer = fade.opacity(180);
        assertTrue(dimmer > 0 && dimmer < partial);
        fade.close(190);
        assertTrue(fade.opacity(190) < dimmer);
        assertTrue(fade.finished(500));
        assertEquals(0, fade.opacity(500));
    }

    @Test
    void lateContentsCannotBrightenWhileTheWindowCloses() {
        var window = new WindowFade();
        var contents = new WindowFade();
        window.opacity(0);
        window.opacity(200);
        contents.contentOpacity(200, window);
        float partial = contents.contentOpacity(220, window);
        window.close(230);
        assertEquals(partial, contents.contentOpacity(254, window));
        assertTrue(window.opacity(254) * partial < partial);
        assertEquals(0, new WindowFade().contentOpacity(255, window));
    }

    @Test
    void unopenedAndFullyOpenedWindowsCloseWithoutFlashing() {
        var unseen = new WindowFade();
        unseen.close(200);
        assertTrue(unseen.finished(200));
        assertEquals(0, unseen.opacity(201));

        var visible = new WindowFade();
        visible.opacity(5);
        assertEquals(1, visible.opacity(600));
        visible.close(701);
        assertEquals(1, visible.opacity(701));
        assertTrue(visible.opacity(735) < 1);
        assertEquals(0, visible.opacity(1000));
    }
}
