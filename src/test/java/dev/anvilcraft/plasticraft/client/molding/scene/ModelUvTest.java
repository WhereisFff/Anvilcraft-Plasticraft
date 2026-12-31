package dev.anvilcraft.plasticraft.client.molding.scene;

import dev.anvilcraft.plasticraft.molding.blueprint.MoldingBlueprintImporter;
import dev.anvilcraft.plasticraft.molding.model.MoldingTextures;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModelUvTest {
    @Test
    void previewAndOcclusionKeepUvOrientationAndHoverSharesVertices(@TempDir Path root) throws Exception {
        Path file = root.resolve("example.json");
        Files.writeString(file, """
            {"elements":[{"from":[0,0,0],"to":[8,8,8],"faces":{"south":{"texture":"block/example","uv":[0,0,16,16]}}}]}
            """);
        ImageIO.write(new BufferedImage(8, 8, BufferedImage.TYPE_INT_ARGB), "PNG", root.resolve("example.png").toFile());
        var model = MoldingBlueprintImporter.inspect(file).model();
        var layout = ModelAtlasLayout.of(model.textures());
        for (boolean shaded : List.of(false, true)) {
            var mesh = MoldingSceneBuilder.buildModel(1, model, shaded);
            var part = mesh.parts(EditorDrawPhase.MANUFACTURING_SURFACE).getFirst();
            var hovered = part.withHover(model.elements().getFirst().id());
            assertSame(part.geometry(), hovered.geometry());
            assertSame(model.textures(), hovered.textures());
            assertTrue(part.geometry().size() >= 4);
            for (EditorVertex vertex : part.geometry()) {
                assertEquals(24, vertex.z());
                assertEquals(layout.u(0, (vertex.x() - 16) / 8), vertex.u(), 1e-5);
                assertEquals(layout.v(0, (24 - vertex.y()) / 8), vertex.v(), 1e-5);
            }
        }
    }

    @Test
    void frameRegionsLeaveSpaceForTheWhitePixelAndDoNotOverlap() {
        var frame = List.of(new MoldingTextures.Frame(0, 1));
        var textures = MoldingTextures.create(
            List.of(new MoldingTextures.Image(32, 16, 1, false, frame), new MoldingTextures.Image(16, 16, 1, false, frame)),
            List.of(new int[512], new int[256])
        );
        var layout = ModelAtlasLayout.of(textures);
        assertTrue(layout.v(0, 0) > layout.v(-1, 0));
        assertTrue(layout.v(1, 0) > layout.v(0, 1) || layout.u(1, 0) > layout.u(0, 1));
    }
}
