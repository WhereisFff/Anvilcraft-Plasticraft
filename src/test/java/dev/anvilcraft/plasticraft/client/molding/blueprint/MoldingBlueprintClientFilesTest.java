package dev.anvilcraft.plasticraft.client.molding.blueprint;

import dev.anvilcraft.plasticraft.molding.blueprint.MoldingBlueprint;
import dev.anvilcraft.plasticraft.molding.blueprint.MoldingBlueprintCodec;
import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.MoldingModelStreams;
import dev.anvilcraft.plasticraft.network.MoldingBlueprintUploadPacket;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MoldingBlueprintClientFilesTest {
    @Test
    void repeatedFolderRequestsKeepOneExportAndSeparateImports(@TempDir Path game) throws Exception {
        Path root = game.resolve("anvilcraftplasticraft/blueprints").resolve(UUID.randomUUID().toString());
        var blueprint = MoldingBlueprint.create("溜槽", EditableMoldingModel.empty(), UUID.randomUUID(), "Dev", 1);
        String text = MoldingBlueprintCodec.encode(blueprint);
        MoldingBlueprintClientFiles.prepareFolder(game, root, "溜槽.json", text);
        Path original = Files.writeString(root.resolve("imports/溜槽.json"), text);
        MoldingBlueprintClientFiles.prepareFolder(game, root, "溜槽.json", text);
        assertEquals(text, Files.readString(original));
        try (var exports = Files.list(root.resolve("exports"))) {
            var copies = exports.toList();
            assertEquals(1, copies.size());
            var copy = copies.getFirst();
            assertEquals(text, Files.readString(copy));
            assertTrue(copy.toFile().setWritable(true));
        }
    }

    @Test
    void invalidImportDirectoryBlocksExport(@TempDir Path game) throws IOException {
        Path root = Files.createDirectories(game.resolve("anvilcraftplasticraft/blueprints").resolve(UUID.randomUUID().toString()));
        Files.createFile(root.resolve("imports"));
        assertThrows(IOException.class, () -> MoldingBlueprintClientFiles.prepareFolder(game, root, "", ""));
        assertFalse(Files.exists(root.resolve("exports")));
    }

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
    void overBudgetFileDoesNotSuggestAnExtraBatch(@TempDir Path directory) throws IOException {
        for (int index = 0; index < MoldingBlueprintUploadPacket.BATCH_SIZE; index++) {
            Files.writeString(directory.resolve("example" + index + ".json"), """
                {"parent":"block/cube"}
                """);
        }
        Files.writeString(directory.resolve("zzz.json"), """
            {"elements":[{"from":[0,0,0],"to":[512,512,512]}]}
            """);
        var batch = MoldingBlueprintClientFiles.scan(directory, new HashSet<>(), 512);
        assertFalse(batch.more());
        assertTrue(batch.failure().contains("zzz.json"));
        assertEquals(MoldingBlueprintUploadPacket.BATCH_SIZE, batch.models().size());
    }

    @Test
    void unrecognizedTextureSourcesLeaveGeometryImportable(@TempDir Path directory) throws IOException {
        var source = directory.resolve("example.bbmodel");
        String text = """
            {"textures":[{"source":"%s"}],"animations":[{"name":"example"}],
             "elements":[{"type":"cube","from":[0,0,0],"to":[8,8,8],"faces":{"up":{"texture":0}}}]}
            """;
        Files.writeString(source, text.formatted("a".repeat(MoldingBlueprintCodec.MAX_TEXT_BYTES + 1)));
        var batch = MoldingBlueprintClientFiles.scan(directory, new HashSet<>(), 1);
        assertTrue(batch.failure().isEmpty(), batch.failure());
        assertEquals(1, batch.models().size());
        var known = new HashSet<String>();
        known.add(MoldingBlueprint.contentHash(batch.models().getFirst().model()));
        Files.writeString(source, text.formatted("b"));
        assertTrue(MoldingBlueprintClientFiles.scan(directory, known, 1).models().isEmpty());
    }

    @Test
    void uploadSplitsLargeModelsAndKeepsDeferredCandidates(@TempDir Path directory) throws IOException {
        var cube = """
            {"name":"%s","from":[0,0,0],"to":[1,1,1]}
            """.formatted("模型".repeat(32));
        var source = "{\"elements\":[" + (cube + ",").repeat(799) + cube + "]}";
        Files.writeString(directory.resolve("first.bbmodel"), source);
        Files.writeString(directory.resolve("second.bbmodel"), source);
        var known = new HashSet<String>();
        var first = MoldingBlueprintClientFiles.scan(directory, known, 2);
        assertTrue(first.failure().isEmpty(), first.failure());
        assertTrue(first.more());
        assertEquals(1, first.models().size());
        var next = MoldingBlueprintClientFiles.scan(directory, known, 1);
        assertFalse(next.more());
        assertEquals(1, next.models().size());
        assertEquals(2, known.size());

        var session = UUID.randomUUID();
        var model = first.models().getFirst().model();
        var other = next.models().getFirst().model();
        var packet = new MoldingBlueprintUploadPacket(BlockPos.ZERO, session, List.of(model));
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY, ConnectionType.NEOFORGE);
        try {
            MoldingBlueprintUploadPacket.STREAM_CODEC.encode(buffer, packet);
            assertEquals(packet, MoldingBlueprintUploadPacket.STREAM_CODEC.decode(buffer));
            buffer.clear();
            buffer.writeBlockPos(BlockPos.ZERO);
            buffer.writeUUID(session);
            buffer.writeVarInt(2);
            MoldingModelStreams.writeModel(buffer, model);
            MoldingModelStreams.writeModel(buffer, other);
            assertThrows(IllegalArgumentException.class, () -> MoldingBlueprintUploadPacket.STREAM_CODEC.decode(buffer));
        } finally {
            buffer.release();
        }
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
