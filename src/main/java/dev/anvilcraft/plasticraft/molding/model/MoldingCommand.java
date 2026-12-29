package dev.anvilcraft.plasticraft.molding.model;

import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** 客户端只能提交这些可验证的语义编辑，不能直接覆盖方块实体数据。 */
public sealed interface MoldingCommand permits MoldingCommand.AddElement,
    MoldingCommand.ReplaceElement,
    MoldingCommand.RemoveElements,
    MoldingCommand.AddGroup,
    MoldingCommand.ReplaceGroup,
    MoldingCommand.RemoveGroup,
    MoldingCommand.RenameModel,
    MoldingCommand.SetRequestedType,
    MoldingCommand.Batch,
    MoldingCommand.Undo,
    MoldingCommand.Redo {
    int SCHEMA_VERSION = 1;
    int MAX_BATCH_SIZE = EditableMoldingModel.MAX_ELEMENTS + EditableMoldingModel.MAX_GROUPS;

    default EditableMoldingModel apply(EditableMoldingModel model) {
        // 有序索引保留替换位置，批内每一步都按此前命令的结果校验，最后只构造一份模型。
        Map<UUID, MoldingElement> elements = LinkedHashMap.newLinkedHashMap(model.elements().size());
        for (MoldingElement element : model.elements()) {
            elements.put(element.id(), element);
        }
        Map<UUID, MoldingGroup> groups = LinkedHashMap.newLinkedHashMap(model.groups().size());
        for (MoldingGroup group : model.groups()) {
            groups.put(group.id(), group);
        }
        String name = model.name();
        var type = model.requestedType();
        List<MoldingCommand> commands = this instanceof Batch batch ? batch.commands() : List.of(this);
        for (MoldingCommand command : commands) {
            switch (command) {
                case AddElement add -> {
                    MoldingElement element = add.element();
                    checkParent(groups, element.groupId(), element.id(), "Element parent group is locked");
                    if (groups.containsKey(element.id()) || elements.putIfAbsent(element.id(), element) != null) {
                        throw new IllegalArgumentException("Duplicate molding object id");
                    }
                }
                case ReplaceElement replace -> replaceElement(elements, groups, replace.element());
                case RemoveElements remove -> removeElements(elements, groups, remove.ids());
                case AddGroup add -> {
                    MoldingGroup group = add.group();
                    checkParent(groups, group.parentId(), group.id(), "Parent group is locked");
                    if (elements.containsKey(group.id()) || groups.putIfAbsent(group.id(), group) != null) {
                        throw new IllegalArgumentException("Duplicate molding object id");
                    }
                }
                case ReplaceGroup replace -> replaceGroup(groups, replace.group());
                case RemoveGroup remove -> removeGroup(elements, groups, remove.id());
                case RenameModel rename -> {
                    name = rename.name();
                    EditableMoldingModel.validateName(name);
                }
                case SetRequestedType requested -> {
                    type = requested.type();
                    EditableMoldingModel.validateRequestedType(type);
                }
                case Undo undo -> throw new UnsupportedOperationException("Undo requires session history");
                case Redo redo -> throw new UnsupportedOperationException("Redo requires session history");
                case Batch nested -> throw new IllegalArgumentException("Nested commands are not allowed in a batch");
            }
            if (elements.size() > EditableMoldingModel.MAX_ELEMENTS || groups.size() > EditableMoldingModel.MAX_GROUPS) {
                throw new IllegalArgumentException("Molding model exceeds element or group limit");
            }
        }
        return new EditableMoldingModel(
            model.formatVersion(), name, type, List.copyOf(elements.values()), List.copyOf(groups.values()), model.textures()
        );
    }

    private static void replaceElement(
        Map<UUID, MoldingElement> elements,
        Map<UUID, MoldingGroup> groups,
        MoldingElement element
    ) {
        MoldingElement previous = elements.get(element.id());
        if (previous == null) {
            throw new IllegalArgumentException("Unknown molding element");
        }
        checkParent(groups, previous.groupId(), element.id(), "Element parent group is locked");
        if (!previous.groupId().equals(element.groupId())) {
            checkParent(groups, element.groupId(), element.id(), "Element parent group is locked");
        }
        if (previous.locked() && !isUnlockOnly(previous, element)) {
            throw new IllegalArgumentException("Element is locked");
        }
        elements.put(element.id(), element);
    }

    private static void removeElements(
        Map<UUID, MoldingElement> elements,
        Map<UUID, MoldingGroup> groups,
        List<UUID> ids
    ) {
        int before = elements.size();
        for (UUID id : ids) {
            MoldingElement removed = elements.remove(id);
            if (removed == null) {
                continue;
            }
            if (removed.locked()) {
                throw new IllegalArgumentException("Element is locked");
            }
            checkParent(groups, removed.groupId(), id, "Element is locked");
        }
        if (before == elements.size()) {
            throw new IllegalArgumentException("No molding elements were removed");
        }
    }

    private static void replaceGroup(Map<UUID, MoldingGroup> groups, MoldingGroup group) {
        MoldingGroup previous = groups.get(group.id());
        if (previous == null) {
            throw new IllegalArgumentException("Unknown molding group");
        }
        checkParent(groups, previous.parentId(), group.id(), "Parent group is locked");
        if (!previous.parentId().equals(group.parentId())) {
            checkParent(groups, group.parentId(), group.id(), "Parent group is locked");
        }
        if (previous.locked() && !isUnlockOnly(previous, group)) {
            throw new IllegalArgumentException("Group is locked");
        }
        groups.put(group.id(), group);
    }

    private static void removeGroup(
        Map<UUID, MoldingElement> elements,
        Map<UUID, MoldingGroup> groups,
        UUID id
    ) {
        MoldingGroup removed = groups.remove(id);
        if (removed == null) {
            throw new IllegalArgumentException("Unknown molding group");
        }
        if (removed.locked()) {
            throw new IllegalArgumentException("Group is locked");
        }
        checkParent(groups, removed.parentId(), id, "Group is locked");
        groups.replaceAll((key, group) -> id.equals(group.parentId().orElse(null))
            ? new MoldingGroup(key, group.name(), removed.parentId(), group.transform(), group.visible(), group.locked())
            : group);
        elements.replaceAll((key, element) -> id.equals(element.groupId().orElse(null))
            ? element.withGroup(removed.parentId())
            : element);
    }

    private static void checkParent(Map<UUID, MoldingGroup> groups, Optional<UUID> parent, UUID child, String lockedReason) {
        while (parent.isPresent()) {
            UUID id = parent.orElseThrow();
            if (id.equals(child)) {
                throw new IllegalArgumentException("Cyclic molding group hierarchy");
            }
            MoldingGroup group = groups.get(id);
            if (group == null) {
                throw new IllegalArgumentException("Missing parent group");
            }
            if (group.locked()) {
                throw new IllegalArgumentException(lockedReason);
            }
            parent = group.parentId();
        }
    }

    private static boolean isUnlockOnly(MoldingElement before, MoldingElement after) {
        return before.id().equals(after.id())
            && before.name().equals(after.name())
            && before.groupId().equals(after.groupId())
            && before.faces().equals(after.faces())
            && before.from().equals(after.from())
            && before.to().equals(after.to())
            && before.transform().equals(after.transform())
            && before.visible() == after.visible()
            && !after.locked();
    }

    private static boolean isUnlockOnly(MoldingGroup before, MoldingGroup after) {
        return before.id().equals(after.id())
            && before.name().equals(after.name())
            && before.parentId().equals(after.parentId())
            && before.transform().equals(after.transform())
            && before.visible() == after.visible()
            && !after.locked();
    }

    record AddElement(MoldingElement element) implements MoldingCommand {
    }

    record ReplaceElement(MoldingElement element) implements MoldingCommand {
    }

    record RemoveElements(List<UUID> ids) implements MoldingCommand {
        public RemoveElements {
            ids = List.copyOf(ids);
            if (ids.isEmpty() || ids.size() > EditableMoldingModel.MAX_ELEMENTS) {
                throw new IllegalArgumentException("Invalid molding element removal count");
            }
        }
    }

    record AddGroup(MoldingGroup group) implements MoldingCommand {
    }

    record ReplaceGroup(MoldingGroup group) implements MoldingCommand {
    }

    record RemoveGroup(UUID id) implements MoldingCommand {
    }

    record RenameModel(String name) implements MoldingCommand {
    }

    record SetRequestedType(ResourceLocation type) implements MoldingCommand {
    }

    record Batch(List<MoldingCommand> commands) implements MoldingCommand {
        public Batch {
            commands = List.copyOf(commands);
            if (commands.isEmpty() || commands.size() > MAX_BATCH_SIZE) {
                throw new IllegalArgumentException("Invalid molding command batch size");
            }
            if (commands.stream().anyMatch(command -> command instanceof Undo
                || command instanceof Redo
                || command instanceof Batch)) {
                throw new IllegalArgumentException("Nested or history commands are not allowed in a batch");
            }
        }
    }

    record Undo() implements MoldingCommand {
    }

    record Redo() implements MoldingCommand {
    }
}
