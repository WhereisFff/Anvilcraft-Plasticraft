package dev.anvilcraft.plasticraft.molding.blueprint;

import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.MoldingElement;
import dev.anvilcraft.plasticraft.molding.model.MoldingGroup;
import dev.anvilcraft.plasticraft.molding.model.MoldingModelBounds;
import dev.anvilcraft.plasticraft.molding.model.MoldingTransform;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MoldingBlueprintTest {
    @Test
    void malformedFieldReportsInvalidBlueprint() {
        var failure = assertThrows(BlueprintException.class, () -> MoldingBlueprintCodec.decode("""
            {"blueprint_format": {}}
            """));
        assertEquals("invalid_blueprint", failure.reason());
    }

    @Test
    void inflationExpandsBothSidesWithoutMovingThePivot() throws BlueprintException {
        var model = MoldingBlueprintImporter.inspect("example.bbmodel", """
            {"elements":[{"type":"cube","from":[0,0,0],"to":[8,8,8],"inflate":1}]}
            """).model();
        assertEquals(new MoldingVec3(10, 10, 10), MoldingModelBounds.all(model).orElseThrow().sizePixels());
        assertEquals(new MoldingVec3(20, 20, 20), model.elements().getFirst().transform().pivot());
    }

    @Test
    void emptyGroupAndHiddenCubesAreDrafts() {
        var model = EditableMoldingModel.empty();
        assertFalse(model.hasDraft());
        var group = new MoldingGroup(UUID.randomUUID(), "example", Optional.empty(), MoldingTransform.IDENTITY, false, true);
        assertTrue(model.withGroups(List.of(group)).hasDraft());
        var first = new MoldingElement(UUID.randomUUID(), "A", Optional.empty(), MoldingVec3.ZERO, MoldingVec3.ONE,
            MoldingTransform.IDENTITY, false, true);
        var second = MoldingElement.cube("B", MoldingVec3.ZERO, MoldingVec3.ONE);
        assertTrue(model.withElements(List.of(first)).hasDraft());
        assertNotEquals(MoldingBlueprint.contentHash(model.withElements(List.of(first, second))),
            MoldingBlueprint.contentHash(model.withElements(List.of(second, first))));
    }
}
