package dev.anvilcraft.plasticraft.molding.bake;

import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.MoldingElement;
import dev.anvilcraft.plasticraft.molding.model.MoldingTransform;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;
import dev.anvilcraft.plasticraft.molding.type.MoldingChute;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductPreview;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MoldingChuteShapeTest {
    @Test
    void straightTubeHasTwoMouthsWithoutDependingOnWallThickness() {
        var tube = straightTube();
        var ports = openings(tube.elements());
        assertEquals(List.of(Direction.DOWN, Direction.UP), ports.stream().map(ChutePort::face).toList());
        assertEquals(new Vec3(1.5, 2, 1.5), ports.getLast().opening().getCenter());
        assertEquals(2, openings(List.of(
            part(0, 0, 0, 0, 16, 10), part(10, 0, 0, 10, 16, 10),
            part(0, 0, 0, 10, 16, 0), part(0, 0, 10, 10, 16, 10)
        )).size());
        assertEquals(2, openings(List.of(part(0, 0, 0, 10, 16, 10), part(6, 0, 4, 4, 16, 6))).size());
    }

    @Test
    void chuteChannelExcludesSealedDecoration() {
        var tube = straightTube();
        var walls = new ArrayList<>(tube.elements());
        walls.addAll(List.of(
            part(0, 16, 0, 8, 17, 8), part(0, 23, 0, 8, 24, 8),
            part(0, 17, 0, 1, 23, 8), part(7, 17, 0, 8, 23, 8),
            part(1, 17, 0, 7, 23, 1), part(1, 17, 7, 7, 23, 8)
        ));
        var channel = MoldingModelBaker.bake(tube.withElements(walls)).functionalAnalysis().cavityMask();
        assertTrue(channel.get(24, 20, 24));
        assertFalse(channel.get(4, 20, 4));
    }

    @Test
    void elbowAndForkKeepRecessedOpeningsConnectedAroundCorners() {
        var elbow = new ArrayList<>(List.of(
            part(0, 0, 0, 16, 6, 1), part(0, 0, 5, 16, 6, 6),
            part(0, 0, 1, 16, 1, 5), part(0, 1, 1, 1, 6, 5), part(5, 5, 1, 16, 6, 5),
            part(0, 6, 0, 6, 14, 1), part(0, 6, 5, 6, 14, 6),
            part(0, 6, 1, 1, 14, 5), part(5, 6, 1, 6, 14, 5)
        ));
        assertEquals(List.of(Direction.EAST, Direction.UP), openings(elbow).stream().map(ChutePort::face).toList());
        elbow.set(4, part(5, 5, 1, 9, 6, 5));
        elbow.addAll(List.of(part(13, 5, 1, 16, 6, 5), part(8, 6, 0, 14, 9, 1), part(8, 6, 5, 14, 9, 6),
            part(8, 6, 1, 9, 9, 5), part(13, 6, 1, 14, 9, 5)));
        var fork = openings(elbow);
        assertEquals(3, fork.size());
        assertTrue(fork.stream().anyMatch(port -> port.opening().getCenter().equals(new Vec3(11 / 16d, 9 / 16d, 3 / 16d))));
        elbow.add(part(6, 1, 1, 6, 5, 5));
        assertFalse(valid(elbow));
    }

    @Test
    void fractionalCapsAndConcaveOpeningsKeepRealContactSurface() {
        var tube = straightTube();
        var lowered = tube.elements().stream().map(wall -> MoldingElement.cube(wall.name(), wall.from(),
            new MoldingVec3(wall.to().x(), 31.6, wall.to().z()))).toList();
        var top = openings(lowered).getLast();
        assertEquals(31.6 / 16, top.center().y, 1e-7);
        var decorated = new ArrayList<>(lowered);
        decorated.add(part(1, 30, 1, 2, 32, 2));
        assertEquals(31.6 / 16, openings(decorated).getLast().center().y, 1e-7);
        var raised = tube.elements().stream().map(wall -> MoldingElement.cube(wall.name(),
            new MoldingVec3(wall.from().x(), 16.5, wall.from().z()), wall.to())).toList();
        assertEquals(16.5 / 16, openings(raised).getFirst().center().y, 1e-7);
        var walls = new ArrayList<>(tube.elements());
        walls.add(part(22, 31, 22, 28, 32, 28));
        top = openings(walls).getLast();
        assertTrue(top.center().x < 22 / 16d || top.center().z < 22 / 16d);
        assertEquals(28, top.sections().stream().mapToDouble(section -> section.u().cross(section.v()).length() * 1024).sum(), 1e-7);
    }

    @Test
    void rotatingWholePipeRetainsTwoTrueEndPlanes() {
        var tube = straightTube();
        for (double angle : List.of(30d, 45d, 60d)) {
            var rotation = new MoldingTransform(MoldingVec3.ZERO, new MoldingVec3(0, 0, angle),
                MoldingVec3.ONE, new MoldingVec3(24, 24, 24));
            var rotated = tube.elements().stream().map(wall -> new MoldingElement(wall.id(), wall.name(),
                wall.groupId(), wall.from(), wall.to(), rotation, true, false)).toList();
            var ports = openings(rotated);
            assertEquals(2, ports.size());
            var channel = MoldingModelBaker.bake(tube.withElements(rotated)).functionalAnalysis().cavityMask();
            assertTrue(channel.get(24, 24, 24), "斜管中心未计入管腔，角度 " + angle);
            assertFalse(channel.get(24, 24, 32), "斜管外壁旁的空气被计入管腔，角度 " + angle);
            var decorated = new ArrayList<>(rotated);
            decorated.add(part(0, 0, 0, 2, 2, 2));
            assertEquals(ports, openings(decorated));
            if (angle == 45) {
                var model = tube.withElements(rotated);
                var baked = MoldingModelBaker.bake(model);
                var partial = MoldingProductPreview.evaluate(model, baked, baked.analysis().minimumMeltMillibuckets() - 1);
                assertEquals(ports, partial.analysis().chutePorts());
            }
            var center = rotation.apply(new MoldingVec3(24, 32, 24)).scale(1 / 16d);
            var point = new Vec3(center.x(), center.y(), center.z());
            assertTrue(ports.stream().anyMatch(port -> port.center().distanceTo(point) < 1e-7
                && port.normal().distanceTo(point.subtract(1.5, 1.5, 1.5).normalize()) < 1e-7));
        }
    }

    @Test
    void inclinedBranchKeepsItsOwnEndPlaneAfterTheBend() {
        for (double angle : List.of(22.5, 30d, 45d)) {
            var turn = new MoldingTransform(MoldingVec3.ZERO, new MoldingVec3(0, 0, angle),
                MoldingVec3.ONE, new MoldingVec3(24, 24, 24));
            var walls = new ArrayList<MoldingElement>();
            for (var wall : straightTube().elements()) {
                walls.add(MoldingElement.cube(wall.name(), new MoldingVec3(wall.from().x(), 8, wall.from().z()),
                    new MoldingVec3(wall.to().x(), 27, wall.to().z())));
                walls.add(new MoldingElement(wall.id(), wall.name(), wall.groupId(),
                    new MoldingVec3(wall.from().x(), 21, wall.from().z()), new MoldingVec3(wall.to().x(), 40, wall.to().z()),
                    turn, true, false));
            }
            var ports = openings(walls);
            assertEquals(2, ports.size(), "转角 " + angle);
            var end = turn.apply(new MoldingVec3(24, 40, 24)).scale(1 / 16d);
            var point = new Vec3(end.x(), end.y(), end.z());
            assertTrue(ports.stream().anyMatch(port -> port.center().distanceTo(point) < 1e-7
                && port.normal().distanceTo(point.subtract(1.5, 1.5, 1.5).normalize()) < 1e-7));
        }
    }

    @Test
    void inclinedPipeAndOffsetFootCannotMoveOpeningsOutsideWorkspace() {
        var rotation = new MoldingTransform(new MoldingVec3(0, -1.5, 0), new MoldingVec3(0, 0, 10), MoldingVec3.ONE,
            new MoldingVec3(4, 1.5, 0));
        var walls = new ArrayList<MoldingElement>();
        for (var box : List.of(part(4, 0, 0, 16, 16, 1), part(4, 0, 11, 16, 16, 12),
            part(4, 0, 1, 5, 16, 11), part(15, 0, 1, 16, 16, 11))) {
            var offset = new MoldingVec3(0, 1.5, 0);
            walls.add(new MoldingElement(box.id(), box.name(), box.groupId(), box.from().add(offset), box.to().add(offset),
                rotation, true, false));
        }
        var foot = part(15, 0, 5, 16, 1, 6);
        walls.add(new MoldingElement(foot.id(), foot.name(), foot.groupId(), foot.from(), foot.to(), rotation, true, false));
        var ports = openings(walls);
        assertEquals(2, ports.size());
        assertEquals(Math.sin(Math.toRadians(10)) / 16, ports.getFirst().opening().minY, 1e-7);
    }

    @Test
    void fractionalTubeWithSheetWallsRetainsBothOpenings() {
        var sheets = List.of(part(0, 0, 0, 0, 16, 10), part(10, 0, 0, 10, 16, 10),
            part(0, 0, 0, 10, 16, 0), part(0, 0, 10, 10, 16, 10));
        var offset = new MoldingVec3(0.5, 0.5, 0.5);
        var moved = sheets.stream().map(wall -> MoldingElement.cube(wall.name(), wall.from().add(offset),
            wall.to().add(offset))).toList();
        var ports = openings(moved);
        assertEquals(2, ports.size());
        assertEquals(0.5 / 16, ports.getFirst().center().y, 1e-7);
        assertEquals(16.5 / 16, ports.getLast().center().y, 1e-7);
    }

    @Test
    void solidSealedAndDisconnectedModelsCannotTransport() {
        assertFalse(valid(List.of(part(0, 0, 0, 16, 16, 16))));
        var walls = new ArrayList<>(straightTube().elements());
        assertFalse(valid(walls.subList(0, 3)));
        walls.add(part(20, 16, 20, 28, 16, 28));
        assertFalse(valid(walls));
        walls.add(part(20, 32, 20, 28, 32, 28));
        assertFalse(valid(walls));
        walls = new ArrayList<>(straightTube().elements());
        walls.addAll(List.of(part(0, 0, 0, 0, 16, 10), part(10, 0, 0, 10, 16, 10),
            part(0, 0, 0, 10, 16, 0), part(0, 0, 10, 10, 16, 10)));
        assertFalse(valid(walls));
    }

    private static EditableMoldingModel straightTube() {
        return MoldingChute.defaultModel().withElements(List.of(
            part(18, 16, 18, 30, 32, 20), part(18, 16, 28, 30, 32, 30),
            part(18, 16, 20, 20, 32, 28), part(28, 16, 20, 30, 32, 28)
        ));
    }

    private static List<ChutePort> openings(List<MoldingElement> walls) {
        var model = MoldingChute.defaultModel().withElements(walls);
        var baked = MoldingModelBaker.bake(model);
        var preview = MoldingProductPreview.evaluate(model, baked, baked.analysis().minimumMeltMillibuckets());
        assertEquals(MoldingProductTypes.CHUTE_ID, preview.finalType());
        return preview.analysis().chutePorts();
    }

    private static boolean valid(List<MoldingElement> walls) {
        EditableMoldingModel model = MoldingChute.defaultModel().withElements(walls);
        return MoldingProductTypes.validate(model.requestedType(), model, MoldingModelBaker.bake(model)).valid();
    }

    private static MoldingElement part(int x, int y, int z, int x2, int y2, int z2) {
        return MoldingElement.cube("管壁", new MoldingVec3(x, y, z), new MoldingVec3(x2, y2, z2));
    }
}
