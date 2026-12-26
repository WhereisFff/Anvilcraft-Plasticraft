package dev.anvilcraft.plasticraft.entity;

import dev.anvilcraft.plasticraft.entity.collision.PlasticEntityGeometry;
import dev.anvilcraft.plasticraft.molding.model.MoldingModelBounds;
import dev.anvilcraft.plasticraft.molding.type.MoldingSeat;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MoldedSeatLayoutTest {
    @Test
    void armrestsAndBackDoNotCreateExtraPlaces() {
        VoxelShape chair = Shapes.or(
            Shapes.box(0, 0.5, 0, 1, 0.625, 1),
            Shapes.box(0, 0.625, 0, 1, 1.5, 0.125),
            Shapes.box(0, 0.625, 0.125, 0.125, 1, 1),
            Shapes.box(0.875, 0.625, 0.125, 1, 1, 1)
        );
        var geometry = PlasticEntityGeometry.of(chair, chair, new Vec3(0.5, 0.75, 0.5), Vec3.ZERO);
        for (int turn = 0; turn < 4; turn++) {
            var orientation = new PlasticEntityOrientation(Direction.UP, turn);
            var places = MoldedSeatLayout.analyze(geometry, orientation);
            assertEquals(1, places.size());
            Vec3 expected = geometry.worldPointAt(Vec3.ZERO, orientation, new Vec3(0.5, 0.625, 0.5625));
            assertEquals(List.of(expected), places.getFirst().places(0.6));
        }
    }

    @Test
    void largeRidersUseTheWholeSeatAndSlatsStayConnected() {
        var slats = Shapes.or(Shapes.box(0, 0, 0, 3, 0.125, 0.5), Shapes.box(0, 0, 0.5625, 3, 0.125, 1));
        var bench = MoldedSeatLayout.analyze(PlasticEntityGeometry.of(slats), PlasticEntityOrientation.DEFAULT);
        assertEquals(3, bench.getFirst().places(0.6).size());
        assertTrue(bench.getFirst().places(1.4).isEmpty());
        var broad = PlasticEntityGeometry.of(Shapes.box(0, 0, 0, 2, 0.125, 2));
        var platform = MoldedSeatLayout.analyze(broad, PlasticEntityOrientation.DEFAULT).getFirst();
        assertEquals(4, platform.places(0.6).size());
        assertEquals(List.of(new Vec3(0, 0.125, 0)), platform.places(1.4));
    }

    @Test
    void missingCornersOnlyRemoveUnsupportedPlaces() {
        var bench = Shapes.or(Shapes.box(0, 0, 0, 3, 0.125, 0.9375), Shapes.box(0.0625, 0, 0.9375, 3, 0.125, 1));
        var corner = Shapes.or(Shapes.box(0, 0, 0, 2, 0.125, 1), Shapes.box(0, 0, 1, 1, 0.125, 2));
        for (int turn = 0; turn < 4; turn++) {
            var orientation = new PlasticEntityOrientation(Direction.UP, turn);
            var seats = MoldedSeatLayout.analyze(PlasticEntityGeometry.of(bench), orientation);
            assertEquals(3, seats.getFirst().places(0.6).size());
            var geometry = PlasticEntityGeometry.of(corner);
            var places = MoldedSeatLayout.analyze(geometry, orientation).getFirst().places(0.6);
            assertEquals(3, places.size());
            for (Vec3 place : places) {
                Vec3 point = geometry.localPointAt(Vec3.ZERO, orientation, place);
                assertTrue(point.x < 1 || point.z < 1);
            }
        }
    }

    @Test
    void defaultChairFitsBothProductionModes() {
        var bounds = MoldingModelBounds.all(MoldingSeat.defaultModel()).orElseThrow();
        assertTrue(bounds.fitsWorkspaceSize());
        assertTrue(bounds.fitsPrintingWorkspace());
    }
}
