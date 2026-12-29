package dev.anvilcraft.plasticraft.molding.model;

import dev.anvilcraft.plasticraft.molding.imprint.ImprintPattern;
import dev.anvilcraft.plasticraft.network.MoldingEditPacket;
import dev.anvilcraft.plasticraft.network.MoldingSessionSnapshotPacket;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MoldingCommandTest {
    @Test
    void fullBatchPreservesInsertionOrderAndRejectsTemporaryOverflow() {
        List<MoldingCommand> additions = new ArrayList<>();
        List<MoldingGroup> groups = new ArrayList<>();
        for (int index = 0; index < EditableMoldingModel.MAX_GROUPS; index++) {
            MoldingGroup group = group(UUID.randomUUID(), Optional.empty(), false);
            groups.add(group);
            additions.add(new MoldingCommand.AddGroup(group));
        }
        List<MoldingElement> elements = new ArrayList<>();
        for (int index = 0; index < EditableMoldingModel.MAX_ELEMENTS; index++) {
            MoldingElement element = cube().withGroup(Optional.of(groups.get(index % groups.size()).id()));
            elements.add(element);
            additions.add(new MoldingCommand.AddElement(element));
        }
        UUID session = UUID.randomUUID();
        MoldingEditPacket edit = new MoldingEditPacket(BlockPos.ZERO, session, 1, new MoldingCommand.Batch(additions));
        EditableMoldingModel model;
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY, ConnectionType.NEOFORGE);
        try {
            MoldingEditPacket.STREAM_CODEC.encode(buffer, edit);
            MoldingEditPacket decoded = MoldingEditPacket.STREAM_CODEC.decode(buffer);
            assertEquals(edit, decoded);
            assertFalse(buffer.isReadable());
            model = decoded.command().apply(EditableMoldingModel.empty());
            assertEquals(groups, model.groups());
            assertEquals(elements, model.elements());

            buffer.clear();
            MoldingSessionSnapshotPacket snapshot = new MoldingSessionSnapshotPacket(
                BlockPos.ZERO, session, true, "example", 2, model, ImprintPattern.EMPTY, false, ""
            );
            MoldingSessionSnapshotPacket.STREAM_CODEC.encode(buffer, snapshot);
            assertEquals(snapshot, MoldingSessionSnapshotPacket.STREAM_CODEC.decode(buffer));
            assertFalse(buffer.isReadable());
        } finally {
            buffer.release();
        }

        List<MoldingCommand> edits = new ArrayList<>();
        for (MoldingElement element : elements.reversed()) {
            edits.add(new MoldingCommand.ReplaceElement(element.withGroup(Optional.empty())));
        }
        EditableMoldingModel moved = new MoldingCommand.Batch(edits).apply(model);
        assertEquals(elements.stream().map(element -> element.withGroup(Optional.empty())).toList(), moved.elements());
        assertEquals(elements, model.elements());

        MoldingElement extra = cube();
        assertThrows(IllegalArgumentException.class, () -> new MoldingCommand.Batch(List.of(
            new MoldingCommand.AddElement(extra),
            new MoldingCommand.RemoveElements(List.of(extra.id()))
        )).apply(model));
    }

    @Test
    void intermediateParentAndIdentifierViolationsRejectTheEntireBatch() {
        MoldingGroup root = group(UUID.randomUUID(), Optional.empty(), false);
        MoldingGroup child = group(UUID.randomUUID(), Optional.of(root.id()), false);
        EditableMoldingModel initial = EditableMoldingModel.empty().withGroups(List.of(root, child));
        MoldingGroup cycle = group(root.id(), Optional.of(child.id()), false);
        assertThrows(IllegalArgumentException.class, () -> new MoldingCommand.Batch(List.of(
            new MoldingCommand.ReplaceGroup(cycle),
            new MoldingCommand.ReplaceGroup(root)
        )).apply(initial));
        MoldingElement element = cube();
        assertThrows(IllegalArgumentException.class, () -> new MoldingCommand.Batch(List.of(
            new MoldingCommand.AddElement(element.withGroup(Optional.of(root.id()))),
            new MoldingCommand.AddGroup(root)
        )).apply(EditableMoldingModel.empty()));
        assertThrows(IllegalArgumentException.class, () -> new MoldingCommand.Batch(List.of(
            new MoldingCommand.AddElement(element),
            new MoldingCommand.AddGroup(group(element.id(), Optional.empty(), false)),
            new MoldingCommand.RemoveGroup(element.id())
        )).apply(initial));
        assertThrows(IllegalArgumentException.class, () -> new MoldingCommand.Batch(List.of(
            new MoldingCommand.RenameModel(" "),
            new MoldingCommand.RenameModel("example")
        )).apply(initial));
    }

    @Test
    void editsRespectChangingParentAndElementLocks() {
        MoldingGroup root = group(UUID.randomUUID(), Optional.empty(), false);
        MoldingGroup child = group(UUID.randomUUID(), Optional.of(root.id()), false);
        MoldingGroup locked = group(root.id(), Optional.empty(), true);
        MoldingElement element = cube().withGroup(Optional.of(child.id()));
        EditableMoldingModel initial = EditableMoldingModel.empty().withGroups(List.of(root, child)).withElements(List.of(element));
        MoldingElement ungrouped = element.withGroup(Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> new MoldingCommand.Batch(List.of(
            new MoldingCommand.ReplaceGroup(locked),
            new MoldingCommand.ReplaceElement(ungrouped)
        )).apply(initial));
        MoldingElement fixed = new MoldingElement(
            element.id(), element.name(), element.groupId(), element.from(), element.to(), element.transform(), true, true
        );
        assertThrows(IllegalArgumentException.class, () -> new MoldingCommand.Batch(List.of(
            new MoldingCommand.ReplaceElement(fixed),
            new MoldingCommand.ReplaceElement(ungrouped)
        )).apply(initial));
        EditableMoldingModel result = new MoldingCommand.Batch(List.of(
            new MoldingCommand.ReplaceGroup(locked),
            new MoldingCommand.ReplaceGroup(root),
            new MoldingCommand.ReplaceElement(fixed),
            new MoldingCommand.ReplaceElement(element),
            new MoldingCommand.ReplaceElement(ungrouped)
        )).apply(initial);
        assertEquals(List.of(ungrouped), result.elements());
        assertEquals(List.of(element), initial.elements());
    }

    @Test
    void deletingGroupReparentsItsChildrenAndReaddingMovesElementToEnd() {
        MoldingGroup root = group(UUID.randomUUID(), Optional.empty(), false);
        MoldingGroup middle = group(UUID.randomUUID(), Optional.of(root.id()), false);
        MoldingGroup child = group(UUID.randomUUID(), Optional.of(middle.id()), false);
        MoldingElement first = cube();
        MoldingElement second = cube().withGroup(Optional.of(middle.id()));
        EditableMoldingModel initial = EditableMoldingModel.empty()
            .withGroups(List.of(root, middle, child)).withElements(List.of(first, second));
        EditableMoldingModel result = new MoldingCommand.Batch(List.of(
            new MoldingCommand.RemoveGroup(middle.id()),
            new MoldingCommand.RemoveElements(List.of(first.id(), first.id(), UUID.randomUUID())),
            new MoldingCommand.AddElement(first)
        )).apply(initial);
        assertEquals(List.of(root, group(child.id(), Optional.of(root.id()), false)), result.groups());
        assertEquals(List.of(second.withGroup(Optional.of(root.id())), first), result.elements());
    }

    private static MoldingGroup group(UUID id, Optional<UUID> parent, boolean locked) {
        return new MoldingGroup(id, "example", parent, MoldingTransform.IDENTITY, true, locked);
    }

    private static MoldingElement cube() {
        return MoldingElement.cube("example", MoldingVec3.ZERO, MoldingVec3.ONE);
    }
}
