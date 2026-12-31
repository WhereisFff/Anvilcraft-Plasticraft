package dev.anvilcraft.plasticraft.molding.blueprint;

import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.FaceUv;
import dev.anvilcraft.plasticraft.molding.model.MoldingCommand;
import dev.anvilcraft.plasticraft.molding.model.MoldingModelPersistence;
import dev.anvilcraft.plasticraft.molding.model.MoldingModelStreams;
import dev.anvilcraft.plasticraft.molding.model.MoldingTextures;
import dev.anvilcraft.plasticraft.network.MoldingBlueprintUploadPacket;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModelTexturesTest {
    private static final int[] COLORS = {
        0xFFFF0000, 0xFF00FF00, 0xFF0000FF, 0x00000000,
        0x800000FF, 0xFFFFFF00, 0xFFFF00FF, 0xFF00FFFF
    };

    @Test
    void blockbenchPreservesFramesUvsAndAlphaThroughEditingAndStorage() throws Exception {
        String source = """
            {"resolution":{"width":2,"height":2},
             "textures":[{"source":"data:image/png;base64,%s","frame_time":4,"frame_order_type":"custom","frame_order":"1:2 0"}],
             "elements":[{"from":[0,0,0],"to":[2,2,2],"faces":{
                 "up":{"uv":[0,0,2,2],"rotation":90,"texture":0},
                 "east":{"uv":[2,0,1,2],"texture":0}}}]}
            """.formatted(Base64.getEncoder().encodeToString(image(COLORS)));
        var original = MoldingBlueprintImporter.inspect("example.bbmodel", source).model();
        var model = new MoldingCommand.RenameModel("example").apply(original);
        var faces = model.elements().getFirst().faces();
        assertEquals(1, model.textures().images().size());
        assertArrayEquals(COLORS, model.textures().pixels().getFirst());
        assertEquals(List.of(new MoldingTextures.Frame(1, 2), new MoldingTextures.Frame(0, 4)),
            model.textures().images().getFirst().sequence());
        assertEquals(0, faces.get(3).u(0));
        assertEquals(1, faces.get(3).v(0));
        assertEquals(0.5f, faces.get(1).u(0));
        assertEquals(model, MoldingModelPersistence.load(MoldingModelPersistence.save(model)));
        var blueprint = MoldingBlueprint.create(model, UUID.randomUUID(), "example", 1);
        assertEquals(model, MoldingBlueprintCodec.decode(MoldingBlueprintCodec.encode(blueprint)).model());
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY, ConnectionType.NEOFORGE);
        try {
            MoldingModelStreams.writeModel(buffer, model);
            assertEquals(model, MoldingModelStreams.readModel(buffer));
            assertFalse(buffer.isReadable());
        } finally {
            buffer.release();
        }
    }

    @Test
    void javaModelResolvesAliasesAndAnimationMetadata(@TempDir Path root) throws Exception {
        Path model = root.resolve("example.json");
        Files.writeString(model, """
            {"parent":"block/cube_all","textures":{"all":"#alias","alias":"example:block/wood"}}
            """);
        Path folder = Files.createDirectories(root.resolve("assets/example/textures/block"));
        Files.write(folder.resolve("wood.png"), image(COLORS));
        Files.writeString(folder.resolve("wood.png.mcmeta"), """
            {"animation":{"interpolate":true,"frametime":5,"frames":[1,{"index":0,"time":3}]}}
            """);
        var first = MoldingBlueprintImporter.inspect(model).model();
        var texture = first.textures().images().getFirst();
        assertEquals(2, texture.height());
        assertTrue(texture.interpolate());
        assertEquals(List.of(new MoldingTextures.Frame(1, 5), new MoldingTextures.Frame(0, 3)), texture.sequence());
        assertTrue(first.elements().getFirst().faces().faces().stream().allMatch(face -> face.texture() == 0));
        Files.write(folder.resolve("wood.png"), image(new int[COLORS.length]));
        var second = MoldingBlueprintImporter.inspect(model).model();
        assertNotEquals(MoldingBlueprint.contentHash(first), MoldingBlueprint.contentHash(second));
    }

    @Test
    void missingImagesLeaveTheDefaultPlasticAndBadFramesAreRejected(@TempDir Path root) throws Exception {
        Path model = root.resolve("example.json");
        Files.writeString(model, """
            {"textures":{"side":"block/example"},"elements":[{"from":[0,0,0],"to":[3,4,5],
             "faces":{"north":{"texture":"#side"}}}]}
            """);
        assertTrue(MoldingBlueprintImporter.inspect(model).model().textures().isEmpty());
        Files.write(root.resolve("example.png"), image(COLORS));
        Files.writeString(root.resolve("example.png.mcmeta"), """
            {"animation":{"frames":[2]}}
            """);
        assertThrows(BlueprintException.class, () -> MoldingBlueprintImporter.inspect(model));
    }

    @Test
    void boxUvHonorsProjectSettingsHiddenFacesAndTextureIdentity(@TempDir Path root) throws Exception {
        Files.write(root.resolve("example.png"), image(COLORS));
        Path model = root.resolve("example.bbmodel");
        for (String setting : List.of("\"meta\":{\"box_uv\":true}", "\"box_uv\":true")) {
            Files.writeString(model, """
                {%s,"resolution":{"width":8,"height":4},
                 "textures":[{"relative_path":"","name":"example.png","uuid":"panel","id":"panel-id"}],
                 "elements":[{"from":[0,0,0],"to":[2,2,2],"uv_offset":[0,0],
                    "faces":{"south":{"texture":"panel"},"east":{"texture":"panel-id"},"up":{"texture":null}}},
                   {"from":[2,0,0],"to":[4,2,2],"uv_offset":[0,0],"box_uv":false,
                    "faces":{"north":{"texture":"missing"}}}]}
                """.formatted(setting));
            var imported = MoldingBlueprintImporter.inspect(model).model();
            assertEquals(1, imported.textures().images().size());
            var faces = imported.elements().getFirst().faces();
            assertEquals(FaceUv.HIDDEN, faces.get(3));
            assertEquals(0, faces.get(1).texture());
            assertEquals(0.25f, faces.get(4).u0());
            assertEquals(0.75f, faces.get(5).u0());
            var missing = imported.elements().getLast().faces();
            assertEquals(FaceUv.PLAIN, missing.get(4));
            assertEquals(FaceUv.HIDDEN, missing.get(2));
        }
    }

    @Test
    void columnEndsOverrideAllAndTextureSettingsDoNotAnimateStaticPixels(@TempDir Path root) throws Exception {
        Files.write(root.resolve("side.png"), image(COLORS));
        Files.write(root.resolve("end.png"), image(new int[COLORS.length]));
        Files.writeString(root.resolve("side.png.mcmeta"), """
            {"texture":{"blur":true}}
            """);
        Path model = root.resolve("column.json");
        Files.writeString(model, """
            {"parent":"block/cube_column","textures":{"all":"block/side","side":"#all","end":"block/end"}}
            """);
        var imported = MoldingBlueprintImporter.inspect(model).model();
        var faces = imported.elements().getFirst().faces();
        assertEquals(2, imported.textures().images().size());
        assertNotEquals(faces.get(0).texture(), faces.get(3).texture());
        assertEquals(faces.get(2).texture(), faces.get(3).texture());
        assertEquals(4, imported.textures().images().get(faces.get(0).texture()).height());
    }

    @Test
    void fullSizeTexturedBlueprintFitsBothTheUploadAndSharedLibrary(@TempDir Path root) throws Exception {
        var cube = """
            {"from":[0,0,0],"to":[1,1,1],"faces":{
             "up":{"texture":"#all"},"down":{"texture":"#all"},"west":{"texture":"#all"},
             "east":{"texture":"#all"},"north":{"texture":"#all"},"south":{"texture":"#all"}}}
            """;
        var file = root.resolve("example.json");
        Files.writeString(file, "{\"textures\":{\"all\":\"block/example\"},\"elements\":["
            + (cube + ",").repeat(EditableMoldingModel.MAX_ELEMENTS - 1) + cube + "]}");
        var image = new BufferedImage(1024, 1024, BufferedImage.TYPE_INT_ARGB);
        int[] pixels = new Random(1).ints(60 * 1024).toArray();
        image.setRGB(0, 0, 1024, 60, pixels, 0, 1024);
        ImageIO.write(image, "PNG", root.resolve("example.png").toFile());
        var model = MoldingBlueprintImporter.inspect(file).model();
        var packet = new MoldingBlueprintUploadPacket(BlockPos.ZERO, UUID.randomUUID(), List.of(model));
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY, ConnectionType.NEOFORGE);
        try {
            MoldingBlueprintUploadPacket.STREAM_CODEC.encode(buffer, packet);
            assertEquals(packet, MoldingBlueprintUploadPacket.STREAM_CODEC.decode(buffer));
        } finally {
            buffer.release();
        }
        var blueprint = MoldingBlueprint.create(model, UUID.randomUUID(), "example", 1);
        assertEquals(model, MoldingBlueprintCodec.decode(MoldingBlueprintCodec.encode(blueprint)).model());
        assertEquals(model, MoldingModelPersistence.load(MoldingModelPersistence.save(model)));
    }

    private static byte[] image(int[] pixels) throws IOException {
        BufferedImage image = new BufferedImage(2, 4, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, 2, 4, pixels, 0, 2);
        var stream = new ByteArrayOutputStream();
        ImageIO.write(image, "PNG", stream);
        return stream.toByteArray();
    }
}
