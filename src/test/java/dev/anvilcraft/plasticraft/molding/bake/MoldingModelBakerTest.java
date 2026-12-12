package dev.anvilcraft.plasticraft.molding.bake;

import dev.anvilcraft.plasticraft.molding.machine.MoldingPrintingPlan;
import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.MoldingElement;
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
    void oversizedDraftKeepsItsSourceButCannotStart() {
        var box = MoldingElement.cube("大模型", MoldingVec3.ZERO, new MoldingVec3(512, 512, 512));
        var draft = EditableMoldingModel.empty().withElements(List.of(box)).withRequestedType(MoldingProductTypes.TANK_ID);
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
