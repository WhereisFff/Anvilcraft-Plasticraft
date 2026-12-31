package dev.anvilcraft.plasticraft.client.gui.screen;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class ImprintTextureFiles {
    private static final Gson GSON = new Gson();
    private static final TypeToken<List<String>> NAMES = new TypeToken<>() {};
    private final Path directory;
    private final Path preferences;
    private List<Path> entries = List.of();
    private List<String> pins = List.of();
    private @Nullable Path selected;

    ImprintTextureFiles(Path directory) {
        this.directory = directory.toAbsolutePath().normalize();
        preferences = this.directory.resolve(".pinned.json");
    }

    void refresh() throws IOException {
        Files.createDirectories(directory);
        pins = readPins();
        Map<String, Integer> order = new HashMap<>();
        for (int i = 0; i < pins.size(); i++) {
            order.putIfAbsent(pins.get(i), i);
        }
        try (var stream = Files.list(directory)) {
            entries = stream.filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
                .filter(ImprintTextureBrowser::imageFile)
                .sorted(Comparator.comparingInt((Path file) -> order.getOrDefault(file.getFileName().toString(), Integer.MAX_VALUE))
                    .thenComparing(Path::getFileName))
                .toList();
        }
        if (selected != null && !entries.contains(selected)) {
            selected = null;
        }
    }

    List<Path> filtered(String query) {
        String search = query.strip().toLowerCase(Locale.ROOT);
        return search.isEmpty() ? entries : entries.stream()
            .filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).contains(search)).toList();
    }

    void select(@Nullable Path path) {
        Path candidate = path == null ? null : path.toAbsolutePath().normalize();
        selected = candidate != null && entries.contains(candidate) ? candidate : null;
    }

    @Nullable Path selected() {
        return selected;
    }

    boolean pinned(Path file) {
        return pins.contains(file.getFileName().toString());
    }

    void togglePin(Path file) throws IOException {
        requireSelected(file);
        List<String> updated = new ArrayList<>(readPins());
        String name = file.getFileName().toString();
        if (!updated.remove(name)) {
            updated.add(name);
        }
        writePins(updated);
        refresh();
    }

    void copy(Path file) throws IOException {
        requireSelected(file);
        Path temporary = Files.createTempFile(directory, ".texture-copy-", ".tmp");
        try {
            Files.copy(file, temporary, StandardCopyOption.REPLACE_EXISTING);
            Path target = publish(temporary, file);
            refresh();
            select(target);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    static Path publish(Path temporary, Path preferred) throws IOException {
        String name = preferred.getFileName().toString();
        int dot = name.lastIndexOf('.');
        String stem = name.substring(0, dot);
        String extension = name.substring(dot);
        for (int index = 1; ; index++) {
            String suffix = index == 1 ? extension : "-" + index + extension;
            int length = Math.min(stem.length(), 255 - suffix.length());
            Path target = preferred.resolveSibling(stem.substring(0, length) + suffix);
            try {
                return Files.move(temporary, target);
            } catch (FileAlreadyExistsException taken) {
                continue;
            }
        }
    }

    void delete(Path file) throws IOException {
        requireSelected(file);
        Files.delete(file);
        selected = null;
        List<String> updated = new ArrayList<>(readPins());
        if (updated.remove(file.getFileName().toString())) {
            writePins(updated);
        }
        refresh();
    }

    private void requireSelected(Path file) throws IOException {
        if (!file.equals(selected) || !directory.equals(file.getParent()) || !entries.contains(file)
            || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("The selected texture file is no longer available");
        }
    }

    private List<String> readPins() throws IOException {
        if (!Files.exists(preferences)) {
            return List.of();
        }
        try (var reader = Files.newBufferedReader(preferences)) {
            List<String> names = GSON.fromJson(reader, NAMES);
            if (names == null || names.contains(null)) {
                throw new IOException("Invalid pinned texture list");
            }
            return names;
        } catch (JsonParseException exception) {
            throw new IOException("Invalid pinned texture list", exception);
        }
    }

    private void writePins(List<String> names) throws IOException {
        Path temporary = Files.createTempFile(directory, ".pinned-", ".tmp");
        try {
            Files.writeString(temporary, GSON.toJson(names));
            try {
                Files.move(temporary, preferences, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, preferences, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
