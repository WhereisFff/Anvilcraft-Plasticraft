package dev.anvilcraft.plasticraft.molding.model;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 服务端保存的可编辑蓝图，不包含客户端选择和 GPU 状态。 */
public record EditableMoldingModel(
    int formatVersion,
    String name,
    ResourceLocation requestedType,
    List<MoldingElement> elements,
    List<MoldingGroup> groups,
    MoldingTextures textures
) {
    public static final int CURRENT_FORMAT_VERSION = 3;
    public static final int MAX_ELEMENTS = 1024;
    public static final int MAX_GROUPS = 256;
    public static final ResourceLocation NORMAL_TYPE = MoldingProductTypes.NORMAL_ID;
    private static final Codec<List<MoldingElement>> ELEMENTS_CODEC = MoldingElement.CODEC.listOf()
        .validate(elements -> elements.size() <= MAX_ELEMENTS
            ? DataResult.success(elements)
            : DataResult.error(() -> "Too many molding elements"));
    private static final Codec<List<MoldingGroup>> GROUPS_CODEC = MoldingGroup.CODEC.listOf()
        .validate(groups -> groups.size() <= MAX_GROUPS
            ? DataResult.success(groups)
            : DataResult.error(() -> "Too many molding groups"));
    public static final Codec<EditableMoldingModel> CODEC = RecordCodecBuilder
        .<EditableMoldingModel>create(instance -> instance.group(
        Codec.INT.fieldOf("format_version").forGetter(model -> model.formatVersion),
        Codec.STRING.optionalFieldOf("name", "Untitled").forGetter(model -> model.name),
        ResourceLocation.CODEC.optionalFieldOf("requested_type", NORMAL_TYPE)
            .forGetter(model -> model.requestedType),
        ELEMENTS_CODEC.optionalFieldOf("elements", List.of()).forGetter(model -> model.elements),
        GROUPS_CODEC.optionalFieldOf("groups", List.of()).forGetter(model -> model.groups),
        MoldingTextures.CODEC.optionalFieldOf("textures", MoldingTextures.EMPTY).forGetter(EditableMoldingModel::textures)
    ).apply(instance, EditableMoldingModel::new)).validate(EditableMoldingModel::validateCodec);

    public EditableMoldingModel(int formatVersion, String name, ResourceLocation requestedType,
                                List<MoldingElement> elements, List<MoldingGroup> groups) {
        this(formatVersion, name, requestedType, elements, groups, MoldingTextures.EMPTY);
    }

    public EditableMoldingModel {
        validateRequestedType(requestedType);
        elements = List.copyOf(elements);
        groups = List.copyOf(groups);
        validate(formatVersion, name, elements, groups);
        for (MoldingElement element : elements) {
            for (FaceUv face : element.faces().faces()) {
                if (face.texture() >= textures.images().size()) {
                    throw new IllegalArgumentException("Unknown molding face texture");
                }
            }
        }
    }

    public static EditableMoldingModel empty() {
        return new EditableMoldingModel(CURRENT_FORMAT_VERSION, "Untitled", NORMAL_TYPE, List.of(), List.of());
    }

    public EditableMoldingModel withElements(List<MoldingElement> replacements) {
        return new EditableMoldingModel(
            this.formatVersion,
            this.name,
            this.requestedType,
            replacements,
            this.groups,
            this.textures
        );
    }

    public EditableMoldingModel withGroups(List<MoldingGroup> replacements) {
        return new EditableMoldingModel(
            this.formatVersion,
            this.name,
            this.requestedType,
            this.elements,
            replacements,
            this.textures
        );
    }

    public EditableMoldingModel withName(String replacement) {
        return new EditableMoldingModel(
            this.formatVersion,
            replacement,
            this.requestedType,
            this.elements,
            this.groups,
            this.textures
        );
    }

    public EditableMoldingModel withRequestedType(ResourceLocation replacement) {
        return new EditableMoldingModel(
            this.formatVersion,
            this.name,
            replacement,
            this.elements,
            this.groups,
            this.textures
        );
    }

    public Map<UUID, MoldingGroup> groupMap() {
        if (this.groups.isEmpty()) {
            return Map.of();
        }
        Map<UUID, MoldingGroup> result = HashMap.newHashMap(this.groups.size());
        for (MoldingGroup group : this.groups) {
            result.put(group.id(), group);
        }
        return Map.copyOf(result);
    }

    public boolean hasDraft() {
        return !this.elements.isEmpty() || !this.groups.isEmpty();
    }

    public boolean isEmpty() {
        return this.elements.stream().noneMatch(MoldingElement::visible);
    }

    private static DataResult<EditableMoldingModel> validateCodec(EditableMoldingModel model) {
        try {
            validate(model.formatVersion, model.name, model.elements, model.groups);
            return DataResult.success(model);
        } catch (IllegalArgumentException exception) {
            return DataResult.error(exception::getMessage);
        }
    }

    static void validateRequestedType(ResourceLocation requestedType) {
        if (!MoldingProductTypes.isRegistered(requestedType) || MoldingProductTypes.RESIN_CRATE_ID.equals(requestedType)) {
            throw new IllegalArgumentException("Unknown molding product type " + requestedType);
        }
    }

    static void validateName(String name) {
        if (name.isBlank() || name.length() > MoldingElement.MAX_NAME_LENGTH) {
            throw new IllegalArgumentException("Invalid molding model name");
        }
    }

    private static void validate(
        int formatVersion,
        String name,
        List<MoldingElement> elements,
        List<MoldingGroup> groups
    ) {
        if (formatVersion != CURRENT_FORMAT_VERSION) {
            throw new IllegalArgumentException("Unsupported molding model format " + formatVersion);
        }
        validateName(name);
        if (elements.size() > MAX_ELEMENTS || groups.size() > MAX_GROUPS) {
            throw new IllegalArgumentException("Molding model exceeds element or group limit");
        }

        Map<UUID, MoldingGroup> groupMap = HashMap.newHashMap(groups.size());
        for (MoldingGroup group : groups) {
            if (groupMap.put(group.id(), group) != null) {
                throw new IllegalArgumentException("Duplicate molding object id");
            }
        }
        Set<UUID> ids = HashSet.newHashSet(elements.size());
        for (MoldingElement element : elements) {
            if (!ids.add(element.id()) || groupMap.containsKey(element.id())) {
                throw new IllegalArgumentException("Duplicate molding object id");
            }
            if (element.groupId().isPresent() && !groupMap.containsKey(element.groupId().orElseThrow())) {
                throw new IllegalArgumentException("Missing element group");
            }
        }
        if (!groups.isEmpty()) {
            validateHierarchy(groupMap);
        }
    }

    private static void validateHierarchy(Map<UUID, MoldingGroup> groups) {
        Set<UUID> checked = HashSet.newHashSet(groups.size());
        List<UUID> path = new ArrayList<>();
        for (MoldingGroup start : groups.values()) {
            MoldingGroup current = start;
            while (current.parentId().isPresent() && !checked.contains(current.id())) {
                if (path.size() >= groups.size()) {
                    throw new IllegalArgumentException("Cyclic molding group hierarchy");
                }
                path.add(current.id());
                current = groups.get(current.parentId().orElseThrow());
                if (current == null) {
                    throw new IllegalArgumentException("Missing parent group");
                }
            }
            checked.addAll(path);
            path.clear();
        }
    }
}
