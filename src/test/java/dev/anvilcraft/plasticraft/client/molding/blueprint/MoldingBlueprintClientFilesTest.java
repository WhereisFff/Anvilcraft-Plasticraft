package dev.anvilcraft.plasticraft.client.molding.blueprint;

import dev.anvilcraft.plasticraft.molding.blueprint.MoldingBlueprint;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MoldingBlueprintClientFilesTest {
    @Test
    void importsKeepSourceAndSkipKnownModels(@TempDir Path directory) throws IOException {
        var source = directory.resolve("example.bbmodel");
        String text = """
            {"elements":[{"type":"cube","from":[0,0,0],"to":[8,8,8]}],"textures":[{"name":"local"}]}
            """;
        Files.writeString(source, text);
        Files.writeString(directory.resolve("broken.json"), "{");
        var result = MoldingBlueprintClientFiles.scan(directory, new HashSet<>(), 512);
        assertFalse(result.failure().isEmpty());
        assertEquals(1, result.models().size());
        assertEquals(text, Files.readString(source));
        var known = new HashSet<String>();
        known.add(MoldingBlueprint.contentHash(result.models().getFirst().model()));
        assertTrue(MoldingBlueprintClientFiles.scan(directory, known, 512).models().isEmpty());
        assertEquals(text, Files.readString(source));
    }

    @Test
    void invalidGeometryDoesNotBlockOtherModelsOrExceedLibraryCapacity(@TempDir Path directory) throws IOException {
        Files.writeString(directory.resolve("oversize.json"), """
            {"elements":[{"from":[0,0,0],"to":[512,512,512]}]}
            """);
        Files.writeString(directory.resolve("first.json"), """
            {"parent":"minecraft:block/cube_all"}
            """);
        var result = MoldingBlueprintClientFiles.scan(directory, new HashSet<>(), 1);
        assertFalse(result.failure().isEmpty());
        assertEquals(List.of("first.json"), result.models().stream().map(MoldingBlueprintClientFiles.Candidate::filename).toList());
        Files.writeString(directory.resolve("second.json"), """
            {"parent":"minecraft:block/cube_all"}
            """);
        var limited = MoldingBlueprintClientFiles.scan(directory, new HashSet<>(), 1);
        assertEquals(1, limited.models().size());
        assertTrue(limited.more());
    }

    @Test
    void reportsUnlistedCandidatesAfterFilteringUnrelatedFiles(@TempDir Path directory) throws IOException {
        for (int index = 0; index < 12; index++) {
            Files.writeString(directory.resolve("example" + index + ".json"), """
                {"parent":"minecraft:block/cube_all"}
                """);
        }
        var known = new HashSet<String>();
        var result = MoldingBlueprintClientFiles.scan(directory, known, 512);
        assertTrue(result.more());
        known.clear();
        result.models().forEach(item -> known.add(MoldingBlueprint.contentHash(item.model())));
        var next = MoldingBlueprintClientFiles.scan(directory, known, 512);
        assertFalse(next.more());
        assertEquals(12, result.models().size() + next.models().size());
    }
}
