package dev.anvilcraft.plasticraft.molding.blueprint;

import com.google.common.base.Utf8;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** 规范蓝图 JSON 的稳定字段顺序与输入边界。 */
public final class MoldingBlueprintCodec {
    public static final int MAX_TEXT_BYTES = 1024 * 1024;
    public static final int MAX_JSON_DEPTH = 64;
    static final int MAX_JSON_ENTRIES = 256 * 1024;
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();

    private MoldingBlueprintCodec() {
    }

    public static EditableMoldingModel loadDemoModel(String fileName) {
        String path = "/data/anvilcraftplasticraft/molding/demo/" + fileName;
        try (var input = MoldingBlueprintCodec.class.getResourceAsStream(path)) {
            if (input == null) {
                throw new IllegalStateException("Missing molded plastic demonstration blueprint " + path);
            }
            return decode(new String(input.readAllBytes(), StandardCharsets.UTF_8)).model();
        } catch (IOException | BlueprintException exception) {
            throw new IllegalStateException("Unable to load molded plastic demonstration blueprint " + path, exception);
        }
    }

    public static String encode(MoldingBlueprint blueprint) {
        try {
            return format(encodeObject(blueprint));
        } catch (BlueprintException exception) {
            throw new IllegalArgumentException(exception.getMessage(), exception);
        }
    }

    static String format(JsonObject root) throws BlueprintException {
        String text = GSON.toJson(root) + "\n";
        if (Utf8.encodedLength(text) <= MAX_TEXT_BYTES) {
            return text;
        }
        // 缩进也占用共享文件和导出包的字节配额，超出时保留全部模型字段并去掉缩进。
        String compact = root + "\n";
        validateSize(Utf8.encodedLength(compact));
        return compact;
    }

    static JsonObject encodeObject(MoldingBlueprint blueprint) {
        JsonObject root = new JsonObject();
        root.addProperty("blueprint_format", blueprint.formatVersion());
        root.addProperty("file_revision", blueprint.fileRevision());
        root.addProperty("name", blueprint.name());

        JsonObject owner = new JsonObject();
        owner.addProperty("uuid", blueprint.ownerId().toString());
        owner.addProperty("name", blueprint.ownerName());
        root.add("owner", owner);

        JsonObject workspace = new JsonObject();
        workspace.addProperty("coordinate_system", blueprint.coordinateSystem());
        workspace.addProperty("units_per_block", 16);
        JsonArray size = new JsonArray();
        size.add(48);
        size.add(48);
        size.add(48);
        workspace.add("size", size);
        root.add("workspace", workspace);

        root.addProperty("type_suggestion", blueprint.model().requestedType().toString());
        root.addProperty("created_at", blueprint.createdAt());
        root.addProperty("updated_at", blueprint.updatedAt());
        root.addProperty("bake_version", blueprint.bakeVersion());
        root.addProperty("model_hash", blueprint.modelHash());
        root.add("model", encodeModel(blueprint.model()));
        return root;
    }

    static JsonElement encodeModel(EditableMoldingModel model) {
        return EditableMoldingModel.CODEC.encodeStart(JsonOps.INSTANCE, model)
            .getOrThrow(message -> new IllegalArgumentException("Unable to encode blueprint model: " + message));
    }

    public static MoldingBlueprint decode(String text) throws BlueprintException {
        return decode(parseObject(text));
    }

    static MoldingBlueprint decode(JsonObject root) throws BlueprintException {
        try {
            int format = number(root, "blueprint_format").getAsInt();
            long revision = number(root, "file_revision").getAsLong();
            String name = string(root, "name").getAsString();
            JsonObject owner = required(root, "owner").getAsJsonObject();
            UUID ownerId = UUID.fromString(string(owner, "uuid").getAsString());
            String ownerName = string(owner, "name").getAsString();
            JsonObject workspace = required(root, "workspace").getAsJsonObject();
            String coordinates = string(workspace, "coordinate_system").getAsString();
            if (number(workspace, "units_per_block").getAsInt() != 16) {
                throw new IllegalArgumentException("Unsupported blueprint unit scale");
            }
            validateWorkspaceSize(required(workspace, "size").getAsJsonArray());
            long created = number(root, "created_at").getAsLong();
            long updated = number(root, "updated_at").getAsLong();
            int bakeVersion = number(root, "bake_version").getAsInt();
            String hash = string(root, "model_hash").getAsString();
            EditableMoldingModel model = decodeModel(required(root, "model"));
            String typeSuggestion = string(root, "type_suggestion").getAsString();
            if (!model.requestedType().toString().equals(typeSuggestion)) {
                throw new IllegalArgumentException("Blueprint type suggestion does not match its model");
            }
            return new MoldingBlueprint(
                format,
                revision,
                name,
                ownerId,
                ownerName,
                coordinates,
                model,
                created,
                updated,
                bakeVersion,
                hash
            );
        } catch (RuntimeException exception) {
            throw new BlueprintException("invalid_blueprint", exception.getMessage(), exception);
        }
    }

    public static JsonObject parseObject(String text) throws BlueprintException {
        validateText(text);
        try {
            JsonElement parsed = JsonParser.parseString(text);
            if (!parsed.isJsonObject()) throw new JsonParseException("Blueprint root must be an object");
            return parsed.getAsJsonObject();
        } catch (JsonParseException exception) {
            throw new BlueprintException("invalid_json", exception.getMessage(), exception);
        }
    }

    public static EditableMoldingModel decodeModel(JsonElement element) throws BlueprintException {
        try {
            return EditableMoldingModel.CODEC.parse(JsonOps.INSTANCE, element)
                .getOrThrow(message -> new IllegalArgumentException("Unable to decode blueprint model: " + message));
        } catch (RuntimeException exception) {
            throw new BlueprintException("invalid_model", exception.getMessage(), exception);
        }
    }

    public static void validateText(String text) throws BlueprintException {
        validateSize(Utf8.encodedLength(text));
        var structure = new JsonStructure();
        for (int index = 0; index < text.length(); index++) {
            structure.accept(text.charAt(index));
        }
        structure.finish();
    }

    static void validateSize(long bytes) throws BlueprintException {
        if (bytes > MAX_TEXT_BYTES) {
            throw new BlueprintException("file_too_large", "Blueprint text exceeds 1 MiB");
        }
    }

    static final class JsonStructure {
        private int depth;
        private int entries;
        private boolean quoted;
        private boolean escaped;

        void accept(char character) throws BlueprintException {
            if (this.quoted) {
                if (this.escaped) {
                    this.escaped = false;
                } else if (character == '\\') {
                    this.escaped = true;
                } else if (character == '"') {
                    this.quoted = false;
                }
            } else if (character == '"') {
                this.quoted = true;
            } else if (character == ',') {
                this.countEntry();
            } else if (character == '{' || character == '[') {
                // 每个容器的起始符计入首项，后续条目由逗号计数，空容器也占一项。
                this.countEntry();
                if (++this.depth > MAX_JSON_DEPTH) {
                    throw new BlueprintException("json_too_deep", "Blueprint JSON exceeds depth 64");
                }
            } else if (character == '}' || character == ']') {
                if (--this.depth < 0) {
                    throw new BlueprintException("invalid_json", "Unbalanced JSON delimiters");
                }
            } else if (character == 0) {
                throw new BlueprintException("invalid_json", "Blueprint JSON contains a NUL character");
            }
        }

        private void countEntry() throws BlueprintException {
            if (++this.entries > MAX_JSON_ENTRIES) {
                throw new BlueprintException("json_too_large", "Model JSON exceeds the entry limit");
            }
        }

        void finish() throws BlueprintException {
            if (this.quoted || this.depth != 0) {
                throw new BlueprintException("invalid_json", "Incomplete JSON text");
            }
        }
    }

    private static JsonElement number(JsonObject object, String key) {
        var value = required(object, key);
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException("Expected a number for " + key);
        }
        return value;
    }

    static JsonElement string(JsonObject object, String key) {
        var value = required(object, key);
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("Expected a string for " + key);
        }
        return value;
    }

    private static JsonElement required(JsonObject object, String key) {
        JsonElement value = object.get(key);
        if (value == null || value.isJsonNull()) throw new IllegalArgumentException("Missing blueprint field " + key);
        return value;
    }

    private static void validateWorkspaceSize(JsonArray size) {
        if (size.size() != 3
            || !size.get(0).isJsonPrimitive() || !size.get(1).isJsonPrimitive() || !size.get(2).isJsonPrimitive()
            || size.get(0).getAsInt() != 48
            || size.get(1).getAsInt() != 48
            || size.get(2).getAsInt() != 48) {
            throw new IllegalArgumentException("Unsupported blueprint workspace size");
        }
    }
}
