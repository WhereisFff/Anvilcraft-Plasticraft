package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.FaceInfo;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.client.resources.model.SimpleModelWrapper;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ImprintOcclusionTest {
    private enum Model {
        CUBE, UNCULLED, MISSING, HALF, REPEATED, CROSSED, REVERSED, CUTOUT, ALPHA
    }

    @Test
    void requiresOpaqueClosedGeometry() {
        for (Model model : Model.values()) {
            var image = new NativeImage(2, 2, true);
            image.fillRect(0, 0, 2, 2, -1);
            if (model == Model.ALPHA) {
                image.setPixel(1, 1, 0x80ffffff);
            }
            try (var contents = new SpriteContents(Identifier.withDefaultNamespace("occlusion_test"), new FrameSize(2, 2), image)) {
                var sprite = new TextureAtlasSprite(TextureAtlas.LOCATION_BLOCKS, contents, 2, 2, 0, 0, 0) {};
                var quads = new QuadCollection.Builder();
                for (Direction side : Direction.values()) {
                    if (model != Model.MISSING || side != Direction.UP) {
                        var face = face(side, sprite, model);
                        if (model == Model.UNCULLED) {
                            quads.addUnculledFace(face);
                        } else {
                            quads.addCulledFace(side, face);
                        }
                    }
                }
                var part = new SimpleModelWrapper(quads.build(), true, new Material.Baked(sprite, false));
                assertEquals(model == Model.CUBE || model == Model.UNCULLED, ImprintOcclusion.fullCube(part), model.name());
            }
        }
    }

    private static BakedQuad face(Direction side, TextureAtlasSprite sprite, Model model) {
        var layer = model == Model.CUTOUT && side == Direction.UP ? ChunkSectionLayer.CUTOUT : ChunkSectionLayer.SOLID;
        var material = new BakedQuad.MaterialInfo(sprite, layer,
            RenderTypes.itemCutout(TextureAtlas.LOCATION_BLOCKS), RenderTypes.itemCutoutGlint(TextureAtlas.LOCATION_BLOCKS),
            RenderTypes.itemCutoutGlintSpecial(TextureAtlas.LOCATION_BLOCKS), -1, null, 0, true);
        var sideInfo = FaceInfo.fromFacing(side);
        var min = new Vector3f();
        var max = new Vector3f(1);
        if (side == Direction.UP && model == Model.HALF) {
            max.x = 0.5f;
        }
        int[] order = {0, 1, 2, 3};
        if (side == Direction.UP) {
            order = switch (model) {
                case REPEATED -> new int[]{0, 1, 2, 2};
                case CROSSED -> new int[]{0, 2, 1, 3};
                case REVERSED -> new int[]{3, 2, 1, 0};
                default -> order;
            };
        }
        return new BakedQuad(sideInfo.getVertexInfo(order[0]).select(min, max), sideInfo.getVertexInfo(order[1]).select(min, max),
            sideInfo.getVertexInfo(order[2]).select(min, max), sideInfo.getVertexInfo(order[3]).select(min, max),
            UVPair.pack(0, 0), UVPair.pack(0, 1), UVPair.pack(1, 1), UVPair.pack(1, 0), side, material);
    }
}
