package dev.anvilcraft.plasticraft.client.gui.floating;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WindowLayoutsTest {
    private final WindowBounds initial = new WindowBounds(20, 40, 300, 222, 1);

    @Test
    void keepsTheLatestBoundsPerPlayerItemAndPanelAcrossRestarts(@TempDir Path directory) {
        var path = directory.resolve("windows.json");
        var layouts = new WindowLayouts(path);
        var resized = this.initial.drag(new WindowBounds.Edge(1, 1), 30, 40);
        var moved = resized.drag(new WindowBounds.Edge(0, 0), 155, 60);
        layouts.remember("a/crate", resized, 800, 480, true);
        layouts.remember("a/tray/1", moved, 800, 480, true);
        layouts.save();
        layouts.remember("a/crate", moved, 800, 480, true);
        layouts.save().join();

        var restored = new WindowLayouts(path);
        assertEquals(moved, restored.restore("a/crate", this.initial, 800, 480));
        assertEquals(this.initial, restored.restore("b/crate", this.initial, 800, 480));
        assertEquals(moved, restored.restore("a/tray/1", this.initial, 800, 480));
        assertEquals(this.initial, restored.restore("a/tray/2", this.initial, 800, 480));
        var other = new WindowBounds(80, 90, 176, 77, 1);
        assertEquals(other, restored.restore("a/crate", other, 800, 480));
    }

    @Test
    void rescuesUnreachableWindowsAndFitsSmallerDisplays(@TempDir Path directory) {
        var layouts = new WindowLayouts(directory.resolve("windows.json"));
        var offScreen = this.initial.drag(new WindowBounds.Edge(0, 0), -500, -600);
        layouts.remember("a", offScreen, 800, 480, true);
        var restored = layouts.restore("a", this.initial, 800, 480);
        assertNotEquals(offScreen, restored);
        assertTrue(restored.x() >= 0 && restored.y() >= 0);
        var right = this.initial.drag(new WindowBounds.Edge(0, 0), 470, 200);
        layouts.remember("a", right, 800, 480, true);
        var smaller = layouts.restore("a", this.initial, 240, 180);
        assertTrue(smaller.x() >= 0 && smaller.y() >= 0);
        assertTrue(smaller.x() + smaller.width() * smaller.scale() <= 240);
        assertTrue(smaller.y() + smaller.height() * smaller.scale() <= 180);
        assertTrue(smaller.centerX() >= 120);
    }

    @Test
    void changingGuiScalePreservesTheGapBetweenTrayPanels(@TempDir Path directory) {
        var layouts = new WindowLayouts(directory.resolve("windows.json"));
        var preview = new WindowBounds(318, 161, 164, 158, 1);
        var left = new WindowBounds(100, 190, 176, 100, 1);
        var right = new WindowBounds(530, 190, 176, 100, 1);
        layouts.remember("a", preview, 800, 480, true);
        layouts.remember("a/1", left, 800, 480, true);
        layouts.remember("a/2", right, 800, 480, true);
        var smaller = layouts.restore("a", preview, 320, 240);
        var first = layouts.restore("a/1", left, 320, 240);
        var last = layouts.restore("a/2", right, 320, 240);
        assertTrue(first.x() + first.width() * first.scale() < smaller.x());
        assertTrue(smaller.x() + smaller.width() * smaller.scale() < last.x());
        layouts.remember("a", smaller, 320, 240, false);
        assertEquals(preview, layouts.restore("a", smaller, 800, 480));
    }

    @Test
    void brokenSettingsDoNotPreventOpeningOrSavingAgain(@TempDir Path directory) throws IOException {
        Path path = directory.resolve("windows.json");
        Files.writeString(path, "[");
        var layouts = new WindowLayouts(path);
        assertEquals(this.initial, layouts.restore("a", this.initial, 800, 480));
        var next = this.initial.drag(new WindowBounds.Edge(0, 0), 120, 50);
        layouts.remember("a", next, 800, 480, true);
        layouts.save().join();
        assertEquals(next, new WindowLayouts(path).restore("a", this.initial, 800, 480));
    }
}
