package dev.anvilcraft.plasticraft.client.hud;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ImprintScrollTest {
    @Test
    void fineAdjustmentsReachEveryDegreeAndWrapBothWays() {
        var scroll = new ImprintHud.Scroll();
        int angle = 0;
        for (int step = 1; step <= 360; step++) {
            angle = scroll.rotate(angle, 1, step * 500L);
            assertEquals(step % 360, angle);
        }
        assertEquals(359, scroll.rotate(angle, -1, 180001));
    }

    @Test
    void fasterScrollingAcceleratesInBothDirectionsUntilPausedOrReversed() {
        for (int direction : new int[]{-1, 1}) {
            var scroll = new ImprintHud.Scroll();
            int first = scroll.rotate(180, direction, 0);
            int next = scroll.rotate(first, direction, 60);
            int fast = scroll.rotate(next, direction, 80);
            assertEquals(180 + direction, first);
            assertTrue((next - first) * direction > 1);
            assertTrue((fast - next) * direction > (next - first) * direction);
            assertEquals(fast - direction, scroll.rotate(fast, -direction, 81));
            assertEquals(fast - 2 * direction, scroll.rotate(fast - direction, -direction, 1081));
        }
    }
}
