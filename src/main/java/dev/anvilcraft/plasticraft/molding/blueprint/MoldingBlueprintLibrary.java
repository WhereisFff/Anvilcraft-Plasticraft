package dev.anvilcraft.plasticraft.molding.blueprint;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.molding.bake.MoldingModelBaker;
import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/** 世界级共享蓝图库及按玩家保存的置顶偏好。 */
public final class MoldingBlueprintLibrary {
    public static final int MAX_LIBRARY_FILES = 512;
    public static final int MAX_FILE_ID_LENGTH = 101;
    private static final int MAX_PREFERENCE_BYTES = 64 * 1024;
    private static final Pattern SAFE_FILE_ID = Pattern.compile(
        "[\\p{L}\\p{N}][\\p{L}\\p{N}\\p{M} ._-]{0,95}\\.json"
    );
    private static final String LIBRARY_DIRECTORY = "blueprints";
    private static final String PREFERENCE_DIRECTORY = "blueprint_pins";

    private MoldingBlueprintLibrary() {
    }

    public static List<MoldingBlueprintSummary> list(ServerPlayer player) throws BlueprintException {
        MinecraftServer server = requireServer(player);
        return summaries(entries(libraryRoot(server)), readPins(server, player.getUUID()));
    }

    private static List<MoldingBlueprintSummary> summaries(List<StoredBlueprint> entries, List<UUID> pins) {
        Map<UUID, Integer> order = new HashMap<>();
        for (int index = 0; index < pins.size(); index++) {
            order.put(pins.get(index), index);
        }
        entries.sort(Comparator
            .comparingInt((StoredBlueprint file) -> order.getOrDefault(file.documentId(), Integer.MAX_VALUE))
            .thenComparing(file -> displayName(file.fileId()).toLowerCase(Locale.ROOT))
            .thenComparing(StoredBlueprint::fileId));
        return entries.stream().map(file -> MoldingBlueprintSummary.of(file, order.containsKey(file.documentId()))).toList();
    }

    private static List<StoredBlueprint> entries(Path root) throws BlueprintException {
        List<StoredBlueprint> entries = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(root, "*.json")) {
            for (Path path : stream) {
                if (!isSafeFileId(path.getFileName().toString()) || !Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
                    continue;
                }
                try {
                    entries.add(readPath(path));
                    if (entries.size() >= MAX_LIBRARY_FILES) {
                        break;
                    }
                } catch (BlueprintException exception) {
                    AnvilcraftPlasticraft.LOGGER.warn("Skipping invalid shared blueprint {}: {}", path, exception.getMessage());
                }
            }
        } catch (IOException exception) {
            throw ioFailure("library_read_failed", root, exception);
        }
        return entries;
    }

    public static StoredBlueprint saveNew(MinecraftServer server, MoldingBlueprint blueprint) throws BlueprintException {
        Path root = libraryRoot(server);
        try {
            MoldingModelBaker.validateWorkspaceBudget(blueprint.model());
        } catch (IllegalArgumentException exception) {
            throw new BlueprintException("invalid_model", exception.getMessage(), exception);
        }
        return saveNew(root, blueprint, entries(root).size());
    }

    private static StoredBlueprint saveNew(Path root, MoldingBlueprint blueprint, int count) throws BlueprintException {
        if (count >= MAX_LIBRARY_FILES) {
            throw new BlueprintException("library_full", "Shared blueprint library contains 512 files");
        }
        String fileId = uniqueFileId(root, blueprint.name());
        StoredBlueprint file = new StoredBlueprint(fileId, UUID.randomUUID(), blueprint);
        writeAtomic(resolveFile(root, fileId), file.encode(), false);
        return file;
    }

    public static ImportedModels importModels(ServerPlayer player, List<EditableMoldingModel> models) throws BlueprintException {
        MinecraftServer server = requireServer(player);
        Path root = libraryRoot(server);
        List<UUID> pins = readPins(server, player.getUUID());
        List<StoredBlueprint> entries = entries(root);
        Map<EditableMoldingModel, String> owned = new HashMap<>();
        for (StoredBlueprint file : entries) {
            if (file.blueprint().ownerId().equals(player.getUUID())) {
                owned.put(file.blueprint().model(), file.fileId());
            }
        }
        int originalSize = entries.size();
        String selected = "";
        try {
            for (var model : models) {
                if (owned.containsKey(model)) {
                    selected = owned.get(model);
                    continue;
                }
                MoldingBlueprintImporter.validateImportedModel(model);
                var blueprint = MoldingBlueprint.create(
                    model, player.getUUID(), player.getGameProfile().name(), System.currentTimeMillis()
                );
                var file = saveNew(root, blueprint, entries.size());
                entries.add(file);
                selected = file.fileId();
                owned.put(model, selected);
            }
        } catch (BlueprintException | IllegalArgumentException exception) {
            for (var file : entries.subList(originalSize, entries.size())) {
                rollbackNew(server, file);
            }
            throw exception;
        }
        return new ImportedModels(selected, summaries(entries, pins));
    }

    public static MoldingBlueprint read(MinecraftServer server, String fileId, long expectedToken) throws BlueprintException {
        return readStored(server, fileId, expectedToken).blueprint();
    }

    private static StoredBlueprint readStored(MinecraftServer server, String fileId, long expectedToken) throws BlueprintException {
        Path path = resolveFile(libraryRoot(server), fileId);
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
            throw new BlueprintException("blueprint_missing", "Shared blueprint no longer exists");
        }
        StoredBlueprint file = readPath(path);
        if (expectedToken != file.fileToken()) {
            throw new BlueprintException("stale_file_revision", "Shared blueprint was changed by another player");
        }
        return file;
    }

    public static StoredBlueprint copy(
        ServerPlayer player,
        String fileId,
        long expectedToken
    ) throws BlueprintException {
        MinecraftServer server = requireServer(player);
        MoldingBlueprint source = read(server, fileId, expectedToken);
        String copyName = uniqueDisplayName(server, source.name() + " Copy");
        MoldingBlueprint copy = source.copyFor(
            copyName,
            player.getUUID(),
            player.getGameProfile().name(),
            System.currentTimeMillis()
        );
        return saveNew(server, copy);
    }

    public static MoldingBlueprint overwrite(
        ServerPlayer player,
        String fileId,
        long expectedToken,
        EditableBlueprint replacement
    ) throws BlueprintException {
        MinecraftServer server = requireServer(player);
        StoredBlueprint source = readStored(server, fileId, expectedToken);
        MoldingBlueprint current = source.blueprint();
        requireManagePermission(player, current);
        MoldingBlueprint revised = current.revise(
            replacement.name(),
            replacement.model(),
            System.currentTimeMillis()
        );
        writeAtomic(resolveFile(libraryRoot(server), fileId), new StoredBlueprint(fileId, source.documentId(), revised).encode(), true);
        return revised;
    }

    /**
     * 按显示名重命名共享文件,并让蓝图 JSON 的 name 与文件名去掉扩展名后保持一致。
     * 文件夹里直接改文件名只影响列表显示;这里会同时改磁盘文件名和 JSON。
     */
    public static StoredBlueprint rename(
        ServerPlayer player,
        String fileId,
        long expectedToken,
        String requestedName
    ) throws BlueprintException {
        MinecraftServer server = requireServer(player);
        StoredBlueprint source = readStored(server, fileId, expectedToken);
        MoldingBlueprint current = source.blueprint();
        requireManagePermission(player, current);
        String stem = stripJsonSuffix(requestedName == null ? "" : requestedName.strip());
        if (stem.isBlank()) {
            throw new BlueprintException("invalid_blueprint_name", "Blueprint name is blank");
        }
        String newFileId = fileIdFromDisplayName(stem);
        String newName = displayName(newFileId);
        if (newName.isBlank() || newName.length() > 64) {
            throw new BlueprintException("invalid_blueprint_name", "Blueprint name is invalid");
        }
        Path root = libraryRoot(server);
        Path oldPath = resolveFile(root, fileId);
        Path newPath = resolveFile(root, newFileId);
        if (!newFileId.equals(fileId) && Files.exists(newPath, LinkOption.NOFOLLOW_LINKS)) {
            throw new BlueprintException("blueprint_name_taken", "A shared model already uses that filename");
        }
        if (newFileId.equals(fileId) && current.name().equals(newName)) {
            return source;
        }
        MoldingBlueprint revised = current.revise(newName, current.model(), System.currentTimeMillis());
        StoredBlueprint renamed = new StoredBlueprint(newFileId, source.documentId(), revised);
        if (newFileId.equals(fileId)) {
            writeAtomic(newPath, renamed.encode(), true);
            return renamed;
        }
        writeAtomic(newPath, renamed.encode(), false);
        try {
            if (!Files.deleteIfExists(oldPath)) {
                Files.deleteIfExists(newPath);
                throw new BlueprintException("blueprint_missing", "Shared blueprint no longer exists");
            }
        } catch (BlueprintException exception) {
            throw exception;
        } catch (IOException exception) {
            try {
                Files.deleteIfExists(newPath);
            } catch (IOException rollback) {
                exception.addSuppressed(rollback);
            }
            throw ioFailure("delete_failed", oldPath, exception);
        }
        return renamed;
    }

    /** 列表和改名输入框显示的名称就是文件名去掉 {@code .json}。 */
    public static String displayName(String fileId) {
        if (fileId != null && fileId.endsWith(".json")) {
            return fileId.substring(0, fileId.length() - 5);
        }
        return fileId == null ? "" : fileId;
    }

    public static String fileIdFromDisplayName(String name) {
        String stem = stripJsonSuffix(name == null ? "" : name.strip());
        if (stem.length() > 64) {
            stem = truncateWithoutSplittingCodePoint(stem, 64);
        }
        String candidate = stem + ".json";
        if (isSafeFileId(candidate)) return candidate;
        return safeStem(stem) + ".json";
    }

    private static String stripJsonSuffix(String name) {
        if (name.toLowerCase(Locale.ROOT).endsWith(".json")) {
            return name.substring(0, name.length() - 5).strip();
        }
        return name;
    }

    private static void removePin(MinecraftServer server, UUID documentId) {
        try {
            Path root = ensureOwnedDirectory(server, PREFERENCE_DIRECTORY);
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(root, "*.json")) {
                for (Path path : stream) {
                    String filename = path.getFileName().toString();
                    if (filename.length() != 41) {
                        continue;
                    }
                    try {
                        UUID playerId = UUID.fromString(filename.substring(0, 36));
                        List<UUID> pins = new ArrayList<>(readPins(server, playerId));
                        if (pins.remove(documentId)) {
                            writePins(server, playerId, pins);
                        }
                    } catch (BlueprintException | IllegalArgumentException exception) {
                        AnvilcraftPlasticraft.LOGGER.warn("Unable to clear blueprint pin {} in {}", documentId, path, exception);
                    }
                }
            }
        } catch (IOException | BlueprintException exception) {
            AnvilcraftPlasticraft.LOGGER.warn("Unable to clear pins for deleted blueprint {}", documentId, exception);
        }
    }

    public static void delete(ServerPlayer player, String fileId, long expectedToken)
        throws BlueprintException {
        MinecraftServer server = requireServer(player);
        StoredBlueprint source = readStored(server, fileId, expectedToken);
        MoldingBlueprint current = source.blueprint();
        requireManagePermission(player, current);
        Path path = resolveFile(libraryRoot(server), fileId);
        try {
            if (!Files.deleteIfExists(path)) {
                throw new BlueprintException("blueprint_missing", "Shared blueprint no longer exists");
            }
        } catch (IOException exception) {
            throw ioFailure("delete_failed", path, exception);
        }
        removePin(server, source.documentId());
    }

    static void rollbackNew(MinecraftServer server, StoredBlueprint stored) {
        try {
            Path path = resolveFile(libraryRoot(server), stored.fileId());
            if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) return;
            if (readPath(path).fileToken() == stored.fileToken()) {
                Files.deleteIfExists(path);
            }
        } catch (BlueprintException | IOException exception) {
            AnvilcraftPlasticraft.LOGGER.error(
                "Unable to roll back shared blueprint {}",
                stored.fileId(),
                exception
            );
        }
    }

    public static boolean togglePin(
        ServerPlayer player,
        String fileId,
        long expectedToken
    ) throws BlueprintException {
        MinecraftServer server = requireServer(player);
        StoredBlueprint current = readStored(server, fileId, expectedToken);
        List<UUID> pins = new ArrayList<>(readPins(server, player.getUUID()));
        Set<UUID> active = new HashSet<>();
        for (var file : entries(libraryRoot(server))) {
            active.add(file.documentId());
        }
        pins.retainAll(active);
        boolean pinned = !pins.remove(current.documentId());
        if (pinned) {
            pins.add(current.documentId());
        }
        writePins(server, player.getUUID(), pins);
        return pinned;
    }

    public static UUID worldId(MinecraftServer server) throws BlueprintException {
        Path path = libraryRoot(server).resolve("world.id");
        try {
            if (Files.notExists(path, LinkOption.NOFOLLOW_LINKS)) {
                writeAtomic(path, UUID.randomUUID().toString(), false);
            }
            if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) || Files.size(path) != 36) {
                throw new BlueprintException("invalid_blueprint", "Invalid blueprint world identifier");
            }
            return UUID.fromString(Files.readString(path, StandardCharsets.UTF_8));
        } catch (IOException | IllegalArgumentException exception) {
            throw new BlueprintException("library_read_failed", path.getFileName().toString(), exception);
        }
    }

    public static Path libraryRoot(MinecraftServer server) throws BlueprintException {
        return ensureOwnedDirectory(server, LIBRARY_DIRECTORY);
    }

    public static boolean isSafeFileId(String fileId) {
        return fileId != null
            && fileId.length() <= MAX_FILE_ID_LENGTH
            && SAFE_FILE_ID.matcher(fileId).matches();
    }

    public static String safeStem(String name) {
        StringBuilder result = new StringBuilder();
        boolean separator = false;
        for (int index = 0; index < name.length();) {
            int sourceCodePoint = name.codePointAt(index);
            index += Character.charCount(sourceCodePoint);
            int codePoint = Character.toLowerCase(sourceCodePoint);
            int codePointLength = Character.charCount(codePoint);
            if (result.length() + codePointLength > 64) break;
            if (Character.isLetterOrDigit(codePoint)
                || isCombiningMark(codePoint) && !separator && !result.isEmpty()) {
                result.appendCodePoint(codePoint);
                separator = false;
            } else if (!separator && !result.isEmpty()) {
                result.append('-');
                separator = true;
            }
        }
        while (!result.isEmpty() && result.charAt(result.length() - 1) == '-') {
            result.deleteCharAt(result.length() - 1);
        }
        return result.isEmpty() ? "blueprint" : result.toString();
    }

    private static boolean isCombiningMark(int codePoint) {
        int type = Character.getType(codePoint);
        return type == Character.NON_SPACING_MARK
            || type == Character.COMBINING_SPACING_MARK
            || type == Character.ENCLOSING_MARK;
    }

    private static String truncateWithoutSplittingCodePoint(String value, int maxLength) {
        int end = maxLength;
        if (Character.isHighSurrogate(value.charAt(end - 1))) end--;
        return value.substring(0, end);
    }

    private static StoredBlueprint readPath(Path path) throws BlueprintException {
        try {
            var attributes = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            if (!attributes.isRegularFile() || attributes.size() < 1L || attributes.size() > MoldingBlueprintCodec.MAX_TEXT_BYTES) {
                throw new BlueprintException("file_too_large", "Shared blueprint has an invalid size");
            }
            JsonObject root = MoldingBlueprintCodec.parseObject(Files.readString(path, StandardCharsets.UTF_8));
            MoldingBlueprint blueprint = MoldingBlueprintCodec.decode(root);
            UUID id;
            if (root.has("document_id")) {
                id = UUID.fromString(MoldingBlueprintCodec.string(root, "document_id").getAsString());
            } else {
                // 标准导出文件没有库内编号。文件名可变，用文件属性与蓝图内容区分同名的新文件。
                String identity = attributes.fileKey() + ":" + attributes.creationTime() + ":" + blueprint.ownerId()
                    + ":" + blueprint.createdAt() + ":" + blueprint.contentHash();
                id = UUID.nameUUIDFromBytes(identity.getBytes(StandardCharsets.UTF_8));
            }
            return new StoredBlueprint(path.getFileName().toString(), id, blueprint);
        } catch (IllegalArgumentException exception) {
            throw new BlueprintException("invalid_blueprint", path.getFileName() + ": " + exception.getMessage(), exception);
        } catch (IOException exception) {
            throw ioFailure("blueprint_read_failed", path, exception);
        }
    }

    private static String uniqueFileId(Path root, String name) throws BlueprintException {
        String stem = safeStem(name);
        for (int suffix = 1; suffix <= MAX_LIBRARY_FILES + 1; suffix++) {
            String candidate = suffix == 1 ? stem + ".json" : stem + '-' + suffix + ".json";
            Path path = resolveFile(root, candidate);
            if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) return candidate;
        }
        throw new BlueprintException("library_full", "No non-conflicting blueprint filename is available");
    }

    private static String uniqueDisplayName(MinecraftServer server, String preferred) throws BlueprintException {
        Set<String> names = new HashSet<>();
        for (var file : entries(libraryRoot(server))) {
            names.add(file.blueprint().name().toLowerCase(Locale.ROOT));
        }
        String base = preferred.length() > 58 ? preferred.substring(0, 58) : preferred;
        for (int suffix = 1; suffix <= MAX_LIBRARY_FILES + 1; suffix++) {
            String candidate = suffix == 1 ? base : trimForSuffix(base, suffix);
            if (!names.contains(candidate.toLowerCase(Locale.ROOT))) return candidate;
        }
        throw new BlueprintException("library_full", "No non-conflicting blueprint name is available");
    }

    private static String trimForSuffix(String base, int suffix) {
        String tail = " " + suffix;
        return base.substring(0, Math.min(base.length(), 64 - tail.length())) + tail;
    }

    private static Path resolveFile(Path root, String fileId) throws BlueprintException {
        if (!isSafeFileId(fileId)) throw new BlueprintException("unsafe_filename", "Invalid blueprint filename");
        Path path = root.resolve(fileId).toAbsolutePath().normalize();
        if (!path.getParent().equals(root.toAbsolutePath().normalize())) {
            throw new BlueprintException("unsafe_path", "Blueprint path escapes its library");
        }
        if (Files.isSymbolicLink(path)) {
            throw new BlueprintException("unsafe_symlink", "Blueprint path is a symbolic link");
        }
        return path;
    }

    private static Path ensureOwnedDirectory(MinecraftServer server, String child) throws BlueprintException {
        Path world = server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
        Path base = world.resolve(AnvilcraftPlasticraft.MOD_ID);
        Path directory = base.resolve(child);
        try {
            createCheckedDirectory(base);
            createCheckedDirectory(directory);
            Path realWorld = world.toRealPath();
            Path realDirectory = directory.toRealPath();
            if (!realDirectory.startsWith(realWorld)) {
                throw new BlueprintException("unsafe_symlink", "Blueprint directory escapes the world directory");
            }
            return directory;
        } catch (IOException exception) {
            throw ioFailure("library_directory_failed", directory, exception);
        }
    }

    private static void createCheckedDirectory(Path directory) throws IOException, BlueprintException {
        if (Files.exists(directory, LinkOption.NOFOLLOW_LINKS)) {
            if (Files.isSymbolicLink(directory) || !Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) {
                throw new BlueprintException("unsafe_symlink", "Blueprint directory is not a real directory");
            }
            return;
        }
        Files.createDirectory(directory);
        if (Files.isSymbolicLink(directory)) {
            throw new BlueprintException("unsafe_symlink", "Blueprint directory is a symbolic link");
        }
    }

    private static void writeAtomic(Path target, String text, boolean replace) throws BlueprintException {
        Path root = target.getParent();
        Path temporary = null;
        try {
            temporary = Files.createTempFile(root, ".blueprint-", ".tmp");
            if (Files.isSymbolicLink(temporary)) {
                throw new BlueprintException("unsafe_symlink", "Temporary blueprint path is a symbolic link");
            }
            Files.writeString(
                temporary,
                text,
                StandardCharsets.UTF_8,
                StandardOpenOption.TRUNCATE_EXISTING,
                StandardOpenOption.WRITE
            );
            if (replace) {
                Files.move(
                    temporary,
                    target,
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING
                );
            } else {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE);
            }
            temporary = null;
        } catch (AtomicMoveNotSupportedException exception) {
            throw new BlueprintException("atomic_write_unsupported", "Filesystem does not support atomic blueprint writes", exception);
        } catch (IOException exception) {
            throw ioFailure("blueprint_write_failed", target, exception);
        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException exception) {
                    AnvilcraftPlasticraft.LOGGER.warn("Failed to delete temporary blueprint {}", temporary, exception);
                }
            }
        }
    }

    private static List<UUID> readPins(MinecraftServer server, UUID playerId) throws BlueprintException {
        Path path = preferencePath(server, playerId);
        if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) return List.of();
        if (Files.isSymbolicLink(path) || !Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
            throw new BlueprintException("unsafe_symlink", "Blueprint preference path is not a regular file");
        }
        try {
            if (Files.size(path) > MAX_PREFERENCE_BYTES) {
                throw new BlueprintException("preferences_too_large", "Blueprint preferences exceed 64 KiB");
            }
            JsonObject root = MoldingBlueprintCodec.parseObject(Files.readString(path, StandardCharsets.UTF_8));
            JsonArray values = root.getAsJsonArray("pins");
            if (values == null || values.size() > MAX_LIBRARY_FILES) {
                throw new BlueprintException("preferences_read_failed", "Invalid number of blueprint pins");
            }
            List<UUID> pins = new ArrayList<>();
            Set<UUID> seen = new HashSet<>();
            for (JsonElement value : values) {
                UUID id = UUID.fromString(value.getAsString());
                if (seen.add(id)) {
                    pins.add(id);
                }
            }
            return List.copyOf(pins);
        } catch (IOException | RuntimeException exception) {
            throw new BlueprintException("preferences_read_failed", path.getFileName() + ": " + exception.getMessage(), exception);
        }
    }

    private static void writePins(MinecraftServer server, UUID playerId, List<UUID> pins)
        throws BlueprintException {
        JsonObject root = new JsonObject();
        root.addProperty("version", 2);
        JsonArray values = new JsonArray();
        pins.forEach(id -> values.add(id.toString()));
        root.add("pins", values);
        String text = root + "\n";
        if (pins.size() > MAX_LIBRARY_FILES || text.getBytes(StandardCharsets.UTF_8).length > MAX_PREFERENCE_BYTES) {
            throw new BlueprintException("preferences_too_large", "Too many blueprint pins");
        }
        writeAtomic(preferencePath(server, playerId), text, true);
    }

    private static Path preferencePath(MinecraftServer server, UUID playerId) throws BlueprintException {
        Path root = ensureOwnedDirectory(server, PREFERENCE_DIRECTORY);
        Path path = root.resolve(playerId + ".json").toAbsolutePath().normalize();
        if (!path.getParent().equals(root.toAbsolutePath().normalize()) || Files.isSymbolicLink(path)) {
            throw new BlueprintException("unsafe_path", "Invalid blueprint preference path");
        }
        return path;
    }

    private static MinecraftServer requireServer(ServerPlayer player) throws BlueprintException {
        MinecraftServer server = player.level().getServer();
        if (server == null) throw new BlueprintException("server_unavailable", "Server is unavailable");
        return server;
    }

    private static void requireManagePermission(ServerPlayer player, MoldingBlueprint blueprint)
        throws BlueprintException {
        if (!blueprint.ownerId().equals(player.getUUID()) && !player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)) {
            throw new BlueprintException("permission_denied", "Only the blueprint owner or an administrator may change it");
        }
    }

    private static BlueprintException ioFailure(String reason, Path path, IOException exception) {
        return new BlueprintException(reason, path.getFileName() + ": " + exception.getMessage(), exception);
    }

    /** 文件名可重用，置顶按永久标识保存，操作令牌随版本变化。 */
    public record StoredBlueprint(String fileId, UUID documentId, MoldingBlueprint blueprint) {
        public long fileToken() {
            String version = this.documentId + ":" + this.blueprint.fileRevision();
            UUID token = UUID.nameUUIDFromBytes(version.getBytes(StandardCharsets.UTF_8));
            return token.getMostSignificantBits() & Long.MAX_VALUE;
        }

        private String encode() {
            JsonObject root = MoldingBlueprintCodec.encodeObject(this.blueprint);
            root.addProperty("document_id", this.documentId.toString());
            return MoldingBlueprintCodec.format(root);
        }
    }

    public record ImportedModels(String selectedFileId, List<MoldingBlueprintSummary> summaries) {
    }

    public record EditableBlueprint(String name, EditableMoldingModel model) {
    }
}
