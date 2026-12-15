package dev.anvilcraft.plasticraft.client.gui.floating;

import net.minecraft.client.gui.navigation.ScreenRectangle;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WindowBoundsTest {
    private static final double TOLERANCE = 1e-8;

    @Test
    void allEdgesKeepOppositePointAndPermitSubpixelScaling() {
        WindowBounds bounds = new WindowBounds(12, 40, 300, 222, 0.8);
        for (int x = -1; x <= 1; x++) {
            for (int y = -1; y <= 1; y++) {
                if (x == 0 && y == 0) {
                    continue;
                }
                var edge = bounds.edge(132 + 119 * x, 128.8 + 88 * y);
                var resized = bounds.drag(edge, x * 0.2, y * 0.3);
                assertTrue(resized.scale() > bounds.scale());
                double fixedX = 132 - 120 * x;
                double fixedY = 128.8 - 88.8 * y;
                assertEquals(bounds.localX(fixedX), resized.localX(fixedX), TOLERANCE);
                assertEquals(bounds.localY(fixedY), resized.localY(fixedY), TOLERANCE);
                assertTrue(resized.drag(edge, -x * 999, -y * 999).scale() > 0);
            }
        }
    }

    @Test
    void movingOffScreenKeepsNestedAnchorAndSlotHitAligned() {
        WindowBounds bounds = new WindowBounds(80, 20, 300, 222, 1.5);
        var moved = bounds.drag(bounds.edge(100, 40), -600.5, -500);
        var slot = moved.transform(new ScreenRectangle(8, 18, 18, 18));
        assertTrue(moved.x() + moved.width() * moved.scale() < 0);
        assertTrue(moved.y() + moved.height() * moved.scale() < 0);
        assertTrue(slot.contains(-495, -440));
        assertEquals(17, moved.localX(-495), TOLERANCE);
        assertFalse(slot.contains(100, 40));
    }

    @Test
    void centerLineEndsAtBothBoundariesAndVanishesUnderOverlap() {
        var anchor = new WindowBounds(10, 10, 20, 20, 1);
        var window = new WindowBounds(40, 50, 80, 60, 1);
        var link = Objects.requireNonNull(anchor.linkTo(window));
        assertEquals(30, link.segment(0).x0(), TOLERANCE);
        assertEquals(30, link.segment(0).y0(), TOLERANCE);
        assertEquals(50, link.segment(0).y1(), TOLERANCE);
        assertEquals(50, link.segment(-1).y1(), TOLERANCE);
        assertEquals(50, link.segment(1).y1(), TOLERANCE);
        assertNull(anchor.linkTo(new WindowBounds(14, 18, 40, 40, 1)));
        assertNull(anchor.linkTo(anchor));
        var vertical = Objects.requireNonNull(anchor.linkTo(new WindowBounds(0, 75, 40, 40, 1)));
        assertEquals(45, vertical.segment(0).y1() - vertical.segment(0).y0(), TOLERANCE);
    }

    @Test
    void bothSidesOfSlantedLinksMeetTheWindowEdges() {
        var anchor = new WindowBounds(250, 190, 18, 18, 1);
        for (int angle = 0; angle < 360; angle += 5) {
            double dx = Math.cos(Math.toRadians(angle)) * 310;
            double dy = Math.sin(Math.toRadians(angle)) * 310;
            var window = new WindowBounds(110 + dx, 70 + dy, 300, 222, 0.81).align(5);
            var link = Objects.requireNonNull(anchor.linkTo(window));
            for (int offset = -1; offset <= 1; offset++) {
                var segment = link.segment(offset);
                assertTrue(atEdge(anchor, segment.x0(), segment.y0()));
                assertTrue(atEdge(window, segment.x1(), segment.y1()));
            }
        }
    }

    private static boolean atEdge(WindowBounds bounds, double x, double y) {
        double dx = Math.abs(bounds.localX(x) - bounds.width() / 2d) - bounds.width() / 2d;
        double dy = Math.abs(bounds.localY(y) - bounds.height() / 2d) - bounds.height() / 2d;
        return Math.abs(Math.max(dx, dy)) < TOLERANCE;
    }

    @Test
    void multiPanelPlacementPreservesTheSlotAndFitsEverySibling() {
        var preview = new WindowBounds(0, 0, 164, 158, 1);
        for (int width : new int[]{320, 480, 720, 1024}) {
            int height = Math.max(240, width * 7 / 12);
            for (int offset : new int[]{-72, 0, 72}) {
                var source = new WindowBounds(width / 2d + offset - 9, height / 2d, 18, 18, 1);
                var tiles = new ArrayList<WindowGroup.Tile>();
                for (int i = 0; i < 9; i++) {
                    tiles.add(new WindowGroup.Tile(176, i % 3 == 0 ? 166 : 77, new ScreenRectangle(57, 63, 14, 14)));
                    if (tiles.size() < 2) {
                        continue;
                    }
                    var layout = WindowGroup.arrange(width, height, preview, source, tiles);
                    for (int j = 0; j < layout.size(); j++) {
                        var bounds = layout.get(j);
                        assertTrue(bounds.x() >= 0 && bounds.x() + bounds.width() * bounds.scale() <= width);
                        assertTrue(bounds.y() >= 0 && bounds.y() + bounds.height() * bounds.scale() <= height);
                        assertTrue(separate(source, bounds));
                        for (int k = 0; k < j; k++) {
                            assertTrue(separate(layout.get(k), bounds));
                        }
                    }
                }
            }
        }
    }

    private static boolean separate(WindowBounds first, WindowBounds second) {
        return first.x() + first.width() * first.scale() <= second.x() || second.x() + second.width() * second.scale() <= first.x()
            || first.y() + first.height() * first.scale() <= second.y() || second.y() + second.height() * second.scale() <= first.y();
    }

    @Test
    void asymmetricMarginsKeepTheWindowOnTheSideNearestTheSlot() {
        var source = new WindowBounds(270, 253, 18, 18, 1);
        var host = new ScreenRectangle(262, 142, 195, 136);
        var window = WindowBounds.beside(300, 222, 720, 421, source, host);
        assertTrue(window.x() + window.width() * window.scale() < host.left());
        assertTrue(window.y() >= 0 && window.y() + window.height() * window.scale() <= 421);
    }

    @Test
    void initialPlacementKeepsSourceAccessibleInSmallInventories() {
        for (int x : new int[]{0, 151, 302}) {
            for (int y : new int[]{0, 111, 222}) {
                var source = new WindowBounds(x, y, 18, 18, 1);
                var window = WindowBounds.place(300, 222, 320, 240, source);
                assertFalse(window.contains(x + 9, y + 9));
                assertTrue(window.x() >= 0 && window.x() + window.width() * window.scale() <= 320);
                assertTrue(window.y() >= 0 && window.y() + window.height() * window.scale() <= 240);
            }
        }
    }
}
