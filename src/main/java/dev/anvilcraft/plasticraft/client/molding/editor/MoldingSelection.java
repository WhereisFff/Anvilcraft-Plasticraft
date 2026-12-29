package dev.anvilcraft.plasticraft.client.molding.editor;

import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.MoldingElement;
import dev.anvilcraft.plasticraft.molding.model.MoldingGroup;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public record MoldingSelection(List<UUID> ids) {
    public static final MoldingSelection EMPTY = new MoldingSelection(List.of());

    public MoldingSelection {
        ids = List.copyOf(new LinkedHashSet<>(ids));
    }

    public boolean contains(UUID id) {
        return this.ids.contains(id);
    }

    public boolean isEmpty() {
        return this.ids.isEmpty();
    }

    public Optional<UUID> primary() {
        return this.ids.isEmpty() ? Optional.empty() : Optional.of(this.ids.getLast());
    }

    public MoldingSelection select(UUID id, boolean additive) {
        if (!additive) return new MoldingSelection(List.of(id));
        List<UUID> result = new ArrayList<>(this.ids);
        if (result.remove(id)) return new MoldingSelection(result);
        result.add(id);
        return new MoldingSelection(result);
    }

    public MoldingSelection selectRange(List<UUID> orderedIds, UUID anchor, UUID target, boolean additive) {
        int targetIndex = orderedIds.indexOf(target);
        if (targetIndex < 0) return this;
        Set<UUID> result = additive ? new LinkedHashSet<>(this.ids) : new LinkedHashSet<>();
        int anchorIndex = orderedIds.indexOf(anchor);
        if (anchorIndex < 0) {
            result.remove(target);
            result.add(target);
            return new MoldingSelection(List.copyOf(result));
        }
        int step = targetIndex >= anchorIndex ? 1 : -1;
        for (int index = anchorIndex; ; index += step) {
            UUID id = orderedIds.get(index);
            result.remove(id);
            result.add(id);
            if (index == targetIndex) {
                return new MoldingSelection(List.copyOf(result));
            }
        }
    }

    public MoldingSelection retain(Set<UUID> available) {
        return new MoldingSelection(this.ids.stream().filter(available::contains).toList());
    }

    /** 轮廓和编辑命令共用相同的组展开顺序，锁定元素仍保留选中轮廓。 */
    public List<MoldingElement> elements(EditableMoldingModel model) {
        return resolve(model).elements();
    }

    Resolved resolve(EditableMoldingModel model) {
        Map<UUID, MoldingGroup> groups = model.groupMap();
        if (isEmpty()) {
            return new Resolved(model, this, groups, Set.of(), List.of(), List.of());
        }
        Set<UUID> selected = Set.copyOf(this.ids);
        Set<UUID> selectedGroups = descendants(groups, selected);
        List<MoldingElement> elements = new ArrayList<>();
        List<MoldingElement> editable = new ArrayList<>();
        for (MoldingElement element : model.elements()) {
            if (!selected.contains(element.id()) && element.groupId().filter(selectedGroups::contains).isEmpty()) {
                continue;
            }
            elements.add(element);
            if (!element.locked() && !hasLockedAncestor(element.groupId(), groups)) {
                editable.add(element);
            }
        }
        return new Resolved(model, this, groups, selectedGroups, List.copyOf(elements), List.copyOf(editable));
    }

    private static Set<UUID> descendants(Map<UUID, MoldingGroup> groups, Set<UUID> selected) {
        Set<UUID> result = new HashSet<>(selected);
        result.retainAll(groups.keySet());
        if (result.isEmpty()) {
            return Set.of();
        }
        Map<UUID, List<UUID>> children = new HashMap<>();
        for (MoldingGroup group : groups.values()) {
            group.parentId().ifPresent(id -> children.computeIfAbsent(id, ignored -> new ArrayList<>()).add(group.id()));
        }
        ArrayDeque<UUID> pending = new ArrayDeque<>(result);
        while (!pending.isEmpty()) {
            for (UUID child : children.getOrDefault(pending.removeFirst(), List.of())) {
                if (result.add(child)) {
                    pending.addLast(child);
                }
            }
        }
        return Set.copyOf(result);
    }

    static boolean hasLockedAncestor(Optional<UUID> start, Map<UUID, MoldingGroup> groups) {
        MoldingGroup current = start.map(groups::get).orElse(null);
        while (current != null) {
            if (current.locked()) {
                return true;
            }
            current = current.parentId().map(groups::get).orElse(null);
        }
        return false;
    }

    record Resolved(
        EditableMoldingModel model,
        MoldingSelection selection,
        Map<UUID, MoldingGroup> groups,
        Set<UUID> selectedGroups,
        List<MoldingElement> elements,
        List<MoldingElement> editable
    ) {
    }
}
