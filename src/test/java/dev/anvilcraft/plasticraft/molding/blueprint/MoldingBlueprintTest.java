package dev.anvilcraft.plasticraft.molding.blueprint;

import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.MoldingElement;
import dev.anvilcraft.plasticraft.molding.model.MoldingGroup;
import dev.anvilcraft.plasticraft.molding.model.MoldingModelBounds;
import dev.anvilcraft.plasticraft.molding.model.MoldingTransform;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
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
    void importKeepsSourceOrderAndGroupMembership() throws BlueprintException {
        var source = """
            {"elements":[{"uuid":"z","name":"first","from":[0,0,0],"to":[1,1,1]},
                         {"uuid":"a","name":"second","from":[1,0,0],"to":[2,1,1]}],
             "outliner":[{"name":"parent","children":[{"name":"child","children":["a"]},"z"]}]}
            """;
        var model = MoldingBlueprintImporter.inspect("example.bbmodel", source).model();
        assertEquals(List.of("first", "second"), model.elements().stream().map(MoldingElement::name).toList());
        assertEquals(model.groups().getFirst().id(), model.elements().getFirst().groupId().orElseThrow());
        assertEquals(model.groups().getLast().id(), model.elements().getLast().groupId().orElseThrow());
    }

    @Test
    void importedNameKeepsCompleteCodePointsDuringStorage() throws BlueprintException {
        String prefix = "x".repeat(MoldingElement.MAX_NAME_LENGTH - 1);
        var source = """
            {"name":"%s🧱","parent":"block/cube"}
            """.formatted(prefix);
        var model = MoldingBlueprintImporter.inspect("example.json", source).model();
        assertEquals(prefix, model.name());
        var blueprint = MoldingBlueprint.create(model, UUID.randomUUID(), "example", 1);
        assertEquals(blueprint, MoldingBlueprintCodec.decode(MoldingBlueprintCodec.encode(blueprint)));
    }

    @Test
    void sourceElementCountIsCheckedBeforeShapeConversion() {
        var source = "{\"elements\":[" + "{},".repeat(EditableMoldingModel.MAX_ELEMENTS) + "{}]}";
        for (String name : List.of("example.bbmodel", "example.json")) {
            var failure = assertThrows(BlueprintException.class, () -> MoldingBlueprintImporter.inspect(name, source));
            assertEquals("too_many_elements", failure.reason());
        }
    }

    @Test
    void ignoredAnimationDataStillObeysDepthAndSourceLimits() {
        var nested = "[".repeat(MoldingBlueprintCodec.MAX_JSON_DEPTH) + "0" + "]".repeat(MoldingBlueprintCodec.MAX_JSON_DEPTH);
        var depth = assertThrows(BlueprintException.class, () -> MoldingBlueprintImporter.inspect(
            "example.json", "{\"parent\":\"block/cube\",\"animations\":" + nested + "}"
        ));
        assertEquals("json_too_deep", depth.reason());
        var oversized = "{\"parent\":\"block/cube\",\"textures\":\"" + "图".repeat(MoldingBlueprintImporter.MAX_SOURCE_BYTES / 3) + "\"}";
        var size = assertThrows(BlueprintException.class, () -> MoldingBlueprintImporter.inspect("example.json", oversized));
        assertEquals("file_too_large", size.reason());
    }

    @Test
    void metadataIsIgnoredWithoutChangingElementIdentity() throws BlueprintException {
        var cube = """
            {"type":"cube","from":[1,2,3],"to":[4,5,6],"faces":{"up":{"texture":2}}}
            """;
        var source = """
            {"meta":%s,"history":%s,"elements":[%s]}
            """;
        var first = MoldingBlueprintImporter.inspect("example.json", source.formatted("{}", "[]", cube));
        var ignored = "[\"" + ",[{}]".repeat(60000) + "\"]";
        var second = MoldingBlueprintImporter.inspect("example.json", source.formatted(ignored, ignored, cube));
        assertEquals("blockbench", second.sourceFormat());
        assertEquals(first.model(), second.model());
        var changed = MoldingBlueprintImporter.inspect("example.json", source.formatted("{}", "[]", cube.replace("texture", "rotation")));
        assertNotEquals(first.model().elements().getFirst().id(), changed.model().elements().getFirst().id());
    }

    @Test
    void excessiveNestedArrayEntriesAreRejectedBeforeConversion() {
        var excessive = "[0" + ",0".repeat(MoldingBlueprintCodec.MAX_JSON_ENTRIES) + "]";
        var source = "{\"elements\":[{\"from\":[0,0,0],\"to\":[1,1,1],\"faces\":" + excessive + "}]}";
        var failure = assertThrows(BlueprintException.class, () -> MoldingBlueprintImporter.inspect("example.bbmodel", source));
        assertEquals("json_too_large", failure.reason());
    }

    @Test
    void complexBlueprintRoundTripsWithinLibraryLimit() throws BlueprintException {
        var cubes = new ArrayList<MoldingElement>();
        var groups = new ArrayList<MoldingGroup>();
        var pivot = new MoldingVec3(17.125, 17.125, 17.125);
        var transform = new MoldingTransform(MoldingVec3.ONE, new MoldingVec3(15, 45, 75), new MoldingVec3(1.2, 1.5, 1.7), pivot);
        String name = "模型".repeat(32);
        for (int index = 0; index < EditableMoldingModel.MAX_GROUPS; index++) {
            groups.add(new MoldingGroup(UUID.randomUUID(), name, Optional.empty(), transform, true, true));
        }
        for (int index = 0; index < EditableMoldingModel.MAX_ELEMENTS; index++) {
            var parent = groups.get(index % groups.size()).id();
            cubes.add(new MoldingElement(UUID.randomUUID(), name, Optional.of(parent), MoldingVec3.ZERO, pivot, transform, true, true));
        }
        var model = EditableMoldingModel.empty().withGroups(groups).withElements(cubes);
        var blueprint = MoldingBlueprint.create(model, UUID.randomUUID(), "example", 1);
        var text = MoldingBlueprintCodec.encode(blueprint);
        assertEquals(blueprint, MoldingBlueprintCodec.decode(text));
        var root = MoldingBlueprintCodec.encodeObject(blueprint);
        root.addProperty("document_id", UUID.randomUUID().toString());
        assertEquals(blueprint, MoldingBlueprintCodec.decode(MoldingBlueprintCodec.format(root)));
        assertEquals(model, MoldingBlueprintImporter.inspect("example.json", text).model());
        var padded = text + " ".repeat(MoldingBlueprintCodec.MAX_TEXT_BYTES);
        var size = assertThrows(BlueprintException.class, () -> MoldingBlueprintImporter.inspect("example.json", padded));
        assertEquals("file_too_large", size.reason());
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
