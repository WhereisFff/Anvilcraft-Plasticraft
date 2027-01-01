package dev.anvilcraft.plasticraft.entity.chute;

import dev.anvilcraft.plasticraft.molding.bake.ChutePort;
import dev.anvilcraft.plasticraft.molding.product.ChuteMode;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChuteLayoutTest {
    private static final List<ChutePort> PORTS = List.of(port(1, 1), port(0, 0), port(2, 4), port(1, 3), port(1, 2));

    @Test
    void midpointBelongsToLowerHalfAndPriorityFollowsGravity() {
        var down = ChuteLayout.resolve(PORTS, new Vec3(0, -1, 0), false, List.of());
        assertEquals(List.of(2, 3), down.inputs());
        assertEquals(List.of(1, 0, 4), down.outputs());
        var up = ChuteLayout.resolve(PORTS, new Vec3(0, 1, 0), false, List.of());
        assertEquals(List.of(1, 0), up.inputs());
        assertEquals(List.of(2, 3, 4), up.outputs());
        var west = ChuteLayout.resolve(PORTS, new Vec3(-1, 0, 0), false, List.of());
        assertEquals(List.of(2), west.inputs());
        assertEquals(List.of(1, 0, 3, 4), west.outputs());
        var diagonal = ChuteLayout.resolve(PORTS, new Vec3(-1, 1, 0).normalize(), false, List.of());
        assertEquals(List.of(0, 1), diagonal.inputs());
        assertEquals(List.of(2, 3, 4), diagonal.outputs());
    }

    @Test
    void horizontalAndWeightlessChutesRequireMagnetism() {
        var settings = List.of(ChuteMode.OUTPUT, ChuteMode.INPUT, ChuteMode.OVERFLOW, ChuteMode.INPUT, ChuteMode.OUTPUT);
        for (Vec3 gravity : List.of(Vec3.ZERO, new Vec3(0, 0, 1))) {
            var stopped = ChuteLayout.resolve(PORTS, gravity, false, settings);
            assertTrue(stopped.inputs().isEmpty() && stopped.outputs().isEmpty() && stopped.overflows().isEmpty());
            var manual = ChuteLayout.resolve(PORTS, gravity, true, settings);
            assertEquals(List.of(1, 3), manual.inputs());
            assertEquals(List.of(0, 4), manual.outputs());
            assertEquals(List.of(2), manual.overflows());
        }
        var reset = ChuteLayout.resolve(PORTS, new Vec3(0, -1, 0), false, settings);
        assertEquals(List.of(2, 3), reset.inputs());
        assertTrue(reset.overflows().isEmpty());
    }

    @Test
    void contactRequiresOverlapAlongBothTangentsAndAtMostOnePixelOfGap() {
        var outlet = port(0, 0);
        var mouth = new AABB(0, 0, 0, 1, 1, 0);
        for (double gap : List.of(0d, 1 / 16d, 0.063)) {
            var inlet = new ChutePort(Direction.NORTH, mouth.move(0, 0, gap));
            assertEquals(gap <= 1 / 16d, ChuteEndpoint.connects(outlet, inlet));
            assertFalse(ChuteEndpoint.connects(outlet, new ChutePort(Direction.NORTH, mouth.move(1, 0, gap))));
            assertFalse(ChuteEndpoint.connects(outlet, new ChutePort(Direction.NORTH, mouth.move(0, 1, gap))));
            assertFalse(ChuteEndpoint.contacts(outlet, new AABB(1, 0, gap, 2, 1, gap + 1)));
        }
    }

    @Test
    void contactUsesEachOpenSectionAndTheNormalOfAnInclinedEnd() {
        var first = new ChutePort(Direction.UP, new AABB(0, 0, 0, 1, 0, 0.25));
        var second = new ChutePort(Direction.UP, new AABB(0, 0, 0.25, 0.25, 0, 1));
        var concave = new ChutePort(Direction.UP, List.of(first.sections().getFirst(), second.sections().getFirst()));
        assertTrue(ChuteEndpoint.contacts(concave, new AABB(0, 0, 0.5, 0.125, 1, 1)));
        assertFalse(ChuteEndpoint.contacts(concave, new AABB(0.5, 0, 0.5, 1, 1, 1)));
        var inclined = first.transform(Direction.UP, point -> point.zRot((float) (Math.PI / 4)));
        assertTrue(ChuteEndpoint.contacts(inclined, AABB.ofSize(inclined.center().add(inclined.normal().scale(0.05)), 0.01, 0.01, 0.01)));
        assertFalse(ChuteEndpoint.contacts(inclined, AABB.ofSize(inclined.center().add(inclined.normal().scale(0.08)), 0.01, 0.01, 0.01)));
    }

    @Test
    void tinyAngledOpeningStillHasANormalAndDetectsContact() {
        var opening = new ChutePort(Direction.UP, new AABB(1, 1, 1, 1.002, 1, 1.002));
        var inclined = opening.transform(Direction.UP, point -> point.zRot((float) (Math.PI / 6)));
        assertEquals(1, inclined.normal().length(), 1e-7);
        var at = inclined.center().add(inclined.normal().scale(0.05));
        assertTrue(ChuteEndpoint.contacts(inclined, AABB.ofSize(at, 0.001, 0.001, 0.001)));
        assertFalse(ChuteEndpoint.contacts(inclined, AABB.ofSize(at.add(0.01, 0, 0), 0.001, 0.001, 0.001)));
    }

    private static ChutePort port(int x, int y) {
        return new ChutePort(Direction.SOUTH, new AABB(x, y, 0, x + 1, y + 1, 0));
    }
}
