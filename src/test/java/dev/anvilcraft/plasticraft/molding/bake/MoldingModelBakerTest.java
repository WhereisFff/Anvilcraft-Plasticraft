package dev.anvilcraft.plasticraft.molding.bake;

import dev.anvilcraft.plasticraft.molding.machine.MoldingPrintingPlan;
import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.MoldingElement;
import dev.anvilcraft.plasticraft.molding.model.MoldingGroup;
import dev.anvilcraft.plasticraft.molding.model.MoldingTransform;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MoldingModelBakerTest {
    @Test
    void completelyRemovedBodyCannotBePrintedOrCast() {
        var model = EditableMoldingModel.empty().withElements(List.of(
            MoldingElement.cube("外壳", MoldingVec3.ZERO, new MoldingVec3(8, 8, 8)),
            MoldingElement.cube("切口", new MoldingVec3(0, 8, 0), new MoldingVec3(8, 0, 8))
        ));
        var baked = MoldingModelBaker.bake(model);
        assertTrue(baked.analysis().empty());
        assertFalse(baked.budgetExceeded());
        assertEquals(0, MoldingPrintingPlan.create(model, baked).size());
        assertTrue(MoldingModelBaker.createManufacturedGeometry(model, 1).collisionHulls().isEmpty());
    }

    @Test
    void flushCutSharesOneFloorWithTheSeparateBase() {
        var model = EditableMoldingModel.empty().withElements(List.of(
            MoldingElement.cube("底板", MoldingVec3.ZERO, new MoldingVec3(8, 1, 8)),
            MoldingElement.cube("侧墙", new MoldingVec3(0, 1, 0), new MoldingVec3(2, 8, 8)),
            MoldingElement.cube("切口", new MoldingVec3(1, 8, 1), new MoldingVec3(7, 1, 7))
        ));
        var geometry = MoldingModelBaker.createManufacturedGeometry(model, 1);
        assertEquals(6 * 8 + 6, topArea(geometry, 1), 1e-7);
    }

    @Test
    void adjacentAndOverlappingCutsOpenOnePassageAndKeepTheSeparateReversedWall() {
        for (int start : List.of(3, 4)) {
            var model = EditableMoldingModel.empty().withElements(List.of(
                MoldingElement.cube("外壳", MoldingVec3.ZERO, new MoldingVec3(8, 8, 8)),
                MoldingElement.cube("左半", new MoldingVec3(1, 8, 1), new MoldingVec3(4, 0, 7)),
                MoldingElement.cube("右半", new MoldingVec3(start, 8, 1), new MoldingVec3(7, 0, 7)),
                MoldingElement.cube("独立反向墙", new MoldingVec3(10, 6, 0), new MoldingVec3(11, 0, 8))
            ));
            var geometry = MoldingModelBaker.createManufacturedGeometry(model, 1);
            assertEquals(8 * 8 - 6 * 6, topArea(geometry, 8), 1e-7);
            assertEquals(8, topArea(geometry, 6), 1e-7);
            assertFalse(geometry.surfaceMesh().stream().anyMatch(q -> Math.abs(q.normal().x()) == 1
                && q.first().x() > 1 && q.first().x() < 7));
            var plan = MoldingPrintingPlan.create(model, MoldingModelBaker.bake(model));
            assertFalse(plan.voxelMask().get(4, 3, 4));
            assertTrue(plan.voxelMask().get(10, 3, 4));
        }
    }

    @Test
    void rotatedFractionalCutPreservesTheOpeningAndTheSolidFloor() {
        var rotation = new MoldingTransform(MoldingVec3.ZERO, new MoldingVec3(0, 45, 0), MoldingVec3.ONE, new MoldingVec3(8, 0, 8));
        var model = EditableMoldingModel.empty().withElements(List.of(
            MoldingElement.cube("外壳", MoldingVec3.ZERO, new MoldingVec3(16, 16, 16)),
            new MoldingElement(UUID.randomUUID(), "斜切", Optional.empty(), new MoldingVec3(4.5, 16, 4.5),
                new MoldingVec3(11.5, 1.5, 11.5), rotation, true, false)
        ));
        var geometry = MoldingModelBaker.createManufacturedGeometry(model, 1);
        assertEquals(16 * 16 - 7 * 7, topArea(geometry, 16), 1e-7);
        assertEquals(7 * 7, topArea(geometry, 1.5), 1e-7);
        assertFalse(geometry.collisionHulls().stream().anyMatch(h -> MoldingModelBaker.convexHullIntersectsCell(h, 8, 5, 8)));
        assertTrue(geometry.collisionHulls().stream().anyMatch(h -> MoldingModelBaker.convexHullIntersectsCell(h, 8, 1, 8)));
    }

    private static double topArea(ManufacturedMoldingGeometry geometry, double y) {
        return geometry.surfaceMesh().stream().filter(q -> q.normal().y() == 1 && Math.abs(q.first().y() - y) < 1e-7)
            .mapToDouble(q -> q.third().subtract(q.first()).cross(q.fourth().subtract(q.second())).y() / 2).sum();
    }

    @Test
    void oversizedDraftKeepsItsSourceButCannotStart() {
        var box = MoldingElement.cube("大模型", MoldingVec3.ZERO, new MoldingVec3(512, 512, 512));
        var draft = EditableMoldingModel.empty().withElements(List.of(box)).withRequestedType(MoldingProductTypes.TANK_ID);
        assertFalse(MoldingModelBaker.fitsWorkspaceBudget(draft));
        assertThrows(IllegalArgumentException.class, () -> MoldingModelBaker.validateWorkspaceBudget(draft));
        var baked = MoldingModelBaker.bake(draft);
        assertTrue(baked.analysis().empty());
        assertFalse(MoldingProductTypes.validate(draft.requestedType(), draft, baked).valid());
        assertEquals(0, MoldingPrintingPlan.create(draft, baked).size());
        assertEquals(List.of(box), draft.elements());
        var longModel = draft.withElements(List.of(
            MoldingElement.cube("长条", MoldingVec3.ZERO, new MoldingVec3(512, 2, 2))
        ));
        assertFalse(MoldingModelBaker.bake(longModel).analysis().empty());
        var bar = longModel.elements().getFirst();
        var outside = new MoldingElement(bar.id(), bar.name(), bar.groupId(), bar.from(), new MoldingVec3(512.0000004, 2, 2),
            bar.transform(), true, false);
        var changed = longModel.withElements(List.of(outside));
        assertThrows(IllegalArgumentException.class, () -> MoldingModelBaker.validateWorkspaceBudget(changed));
        assertFalse(MoldingModelBaker.bake(longModel).analysis().empty());
    }

    @Test
    void scatteredNegativeElementsCannotBypassCavityBudget() {
        List<MoldingElement> elements = new ArrayList<>();
        for (int i = 0; i < 200; i++) {
            elements.add(MoldingElement.cube("反向", new MoldingVec3(i + 1, i, i), new MoldingVec3(i, i + 1, i + 1)));
        }
        var model = EditableMoldingModel.empty().withRequestedType(MoldingProductTypes.TANK_ID).withElements(elements);
        assertThrows(IllegalArgumentException.class, () -> MoldingModelBaker.validateWorkspaceBudget(model));
        assertTrue(MoldingModelBaker.bake(model).analysis().empty());
    }

    @Test
    void standardWorkspaceAlsoLimitsRepeatedCavityAnalysis() {
        List<MoldingElement> reversed = new ArrayList<>();
        for (int i = 0; i < 320; i++) {
            reversed.add(MoldingElement.cube("反向", new MoldingVec3(1, 0, 0), new MoldingVec3(0, 1, 1)));
        }
        var model = EditableMoldingModel.empty().withRequestedType(MoldingProductTypes.TANK_ID).withElements(reversed);
        assertFalse(MoldingModelBaker.fitsWorkspaceBudget(model));
        assertTrue(MoldingModelBaker.bake(model).budgetExceeded());
        assertThrows(IllegalArgumentException.class, () -> MoldingModelBaker.validateWorkspaceBudget(model));
    }

    @Test
    void cavityBudgetUsesTheSameSnappedVerticesAsSubtraction() {
        // Y、Z 两轴贴合整格后，有向体积才越过反向判定阈值，格心仍被覆盖。
        var from = new MoldingVec3(0.500000050000004, 8e-8, 8e-8);
        var to = new MoldingVec3(0.499999949999996, 0.99999992, 0.99999992);
        List<MoldingElement> elements = new ArrayList<>();
        for (int index = 0; index < 320; index++) {
            elements.add(new MoldingElement(
                UUID.randomUUID(), "薄层", Optional.empty(), from, to, MoldingTransform.IDENTITY, true, false
            ));
        }
        var tank = EditableMoldingModel.empty().withRequestedType(MoldingProductTypes.TANK_ID);
        var single = tank.withElements(List.of(elements.getFirst()));
        assertTrue(MoldingModelBaker.negativeVolumeMasks(single).findFirst().orElseThrow().get(0, 0, 0));
        var repeated = tank.withElements(elements);
        assertFalse(MoldingModelBaker.fitsWorkspaceBudget(repeated));
        assertTrue(MoldingModelBaker.bake(repeated).budgetExceeded());
    }

    @Test
    void collapsedAxisSkipsInverseSamplingAtEmptyIntegerBoundary() {
        var shrink = new MoldingTransform(MoldingVec3.ZERO, MoldingVec3.ZERO, new MoldingVec3(1e-6, 1, 1), new MoldingVec3(10, 0, 0));
        List<MoldingGroup> groups = new ArrayList<>();
        Optional<UUID> parent = Optional.empty();
        for (int index = 0; index < 52; index++) {
            var group = new MoldingGroup(UUID.randomUUID(), "缩放", parent, shrink, true, false);
            parent = Optional.of(group.id());
            groups.add(group);
        }
        var cube = MoldingElement.cube("窄片", new MoldingVec3(10, 0, 0), new MoldingVec3(11, 3, 3)).withGroup(parent);
        var model = EditableMoldingModel.empty().withGroups(groups).withElements(List.of(cube));
        var baked = MoldingModelBaker.bake(model);
        assertFalse(baked.budgetExceeded());
        assertTrue(baked.volumeMask().isEmpty());
    }

    @Test
    void rowFillingPreservesMirroredOverlapsAndFractionalBoundarySamples() {
        MoldingTransform mirror = new MoldingTransform(
            new MoldingVec3(14, 0, 0), MoldingVec3.ZERO, new MoldingVec3(-2, 1, 1), MoldingVec3.ZERO
        );
        MoldingGroup group = new MoldingGroup(UUID.randomUUID(), "镜像", Optional.empty(), mirror, true, false);
        MoldingElement mirrored = MoldingElement.cube("镜像", new MoldingVec3(1, 0, 1), new MoldingVec3(5, 3, 5))
            .withGroup(Optional.of(group.id()));
        MoldingElement overlap = MoldingElement.cube("重叠", new MoldingVec3(10, 0, 1), new MoldingVec3(14, 3, 5));
        MoldingElement partial = MoldingElement.cube("边界", new MoldingVec3(15.5, 0, 0), new MoldingVec3(16.49, 1, 1));
        MoldingElement single = MoldingElement.cube("单格", new MoldingVec3(2, 0, 0), new MoldingVec3(3, 1, 1));
        var model = EditableMoldingModel.empty().withGroups(List.of(group)).withElements(List.of(mirrored, overlap, partial, single));
        assertTrue(MoldingModelBaker.fitsWorkspaceBudget(model));
        BakedMoldingModel baked = MoldingModelBaker.bake(model);
        MoldingVolumeMask mask = baked.volumeMask();
        assertEquals(122, baked.analysis().volume());
        assertEquals(122, mask.volume());
        assertTrue(mask.get(4, 0, 1));
        assertTrue(mask.get(13, 2, 4));
        assertTrue(mask.get(15, 0, 0));
        assertFalse(mask.get(16, 0, 0));
        assertEquals(1, MoldingModelBaker.createPaidVolumeMask(baked, 1).volume());
    }

    @Test
    void groupIndexPreservesNestedRotationsAndInverseOrder() {
        MoldingTransform rotation = new MoldingTransform(
            new MoldingVec3(20, 0, 0), new MoldingVec3(0, 0, 90), MoldingVec3.ONE, MoldingVec3.ZERO
        );
        MoldingTransform translate = new MoldingTransform(
            new MoldingVec3(1, 2, 3), MoldingVec3.ZERO, MoldingVec3.ONE, MoldingVec3.ZERO
        );
        MoldingGroup parent = new MoldingGroup(UUID.randomUUID(), "旋转", Optional.empty(), rotation, true, false);
        MoldingGroup child = new MoldingGroup(UUID.randomUUID(), "平移", Optional.of(parent.id()), translate, true, false);
        MoldingElement element = MoldingElement.cube("元素", MoldingVec3.ZERO, new MoldingVec3(2, 3, 4))
            .withGroup(Optional.of(child.id()));
        var model = EditableMoldingModel.empty().withGroups(List.of(child, parent)).withElements(List.of(element));
        var groups = model.groupMap();
        MoldingVec3 point = MoldingModelBaker.transformedPoint(groups, element, element.to());
        assertEquals(point, MoldingModelBaker.transformedVertices(groups, element).getLast());
        assertEquals(15, point.x(), 1e-10);
        assertEquals(3, point.y(), 1e-10);
        assertEquals(7, point.z(), 1e-10);
        MoldingVec3 local = MoldingModelBaker.inverseTransformedPoint(groups, element, point);
        assertEquals(0, element.to().subtract(local).lengthSquared(), 1e-20);
        var mask = MoldingModelBaker.bake(model).volumeMask();
        assertEquals(24, mask.volume());
        assertTrue(mask.get(15, 1, 3));
        assertTrue(mask.get(17, 2, 6));
    }

    @Test
    void cellsSeparatedBySheetsRemainDistinct() {
        List<MoldingElement> sheets = new ArrayList<>();
        for (int i = 0; i <= 12; i++) {
            sheets.add(MoldingElement.cube("横", new MoldingVec3(i, 0, 0), new MoldingVec3(i, 12, 12)));
            sheets.add(MoldingElement.cube("竖", new MoldingVec3(0, i, 0), new MoldingVec3(12, i, 12)));
            sheets.add(MoldingElement.cube("纵", new MoldingVec3(0, 0, i), new MoldingVec3(12, 12, i)));
        }
        var baked = MoldingModelBaker.bake(EditableMoldingModel.empty().withElements(sheets));
        var cavities = baked.cavities();
        assertEquals(1728, cavities.size());
        assertEquals(1, cavities.getLast().volume());
        assertTrue(cavities.getLast().cells().get(MoldingVolumeMask.index(11, 11, 11)));
        assertTrue(MoldingProductTypes.validate(MoldingProductTypes.TANK_ID, baked.functionalAnalysis()).valid());
    }

    @Test
    void diagonalSheetOnlyVisitsCellsItCuts() {
        var center = new MoldingVec3(24, 12, 24);
        var tilted = new MoldingElement(
            UUID.randomUUID(), "斜面", Optional.empty(), new MoldingVec3(16, 12, 16), new MoldingVec3(32, 12, 32),
            new MoldingTransform(MoldingVec3.ZERO, new MoldingVec3(45, 0, 0), MoldingVec3.ONE, center), true, false
        );
        var model = EditableMoldingModel.empty().withElements(List.of(tilted));
        var plan = MoldingPrintingPlan.create(model, MoldingModelBaker.bake(model));
        assertEquals(16 * 12, plan.size());
        for (int index = 0; index < plan.size(); index++) {
            var voxel = plan.voxelAt(index);
            assertEquals(35, voxel.y() + voxel.z());
        }
    }
}
