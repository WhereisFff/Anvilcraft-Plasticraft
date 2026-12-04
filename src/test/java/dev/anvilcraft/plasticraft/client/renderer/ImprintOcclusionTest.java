package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.FaceInfo;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceMetadata;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.RenderTypeGroup;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ImprintOcclusionTest {
    enum Model {
        CUBE, UNCULLED, MISSING, HALF, REPEATED, CROSSED, REVERSED, CUTOUT, ALPHA
    }

    @Test
    void requiresOpaqueClosedGeometry() {
        for (Model model : Model.values()) {
            var image = new NativeImage(2, 2, true);
            image.fillRect(0, 0, 2, 2, -1);
            if (model == Model.ALPHA) {
                image.setPixelRGBA(1, 1, 0x80ffffff);
            }
            try (var contents = new SpriteContents(ResourceLocation.withDefaultNamespace("occlusion_test"),
                new FrameSize(2, 2), image, ResourceMetadata.EMPTY)) {
                var sprite = new TextureAtlasSprite(TextureAtlas.LOCATION_BLOCKS, contents, 2, 2, 0, 0) {};
                var part = cube(sprite, model);
                var models = new BlockModelShaper(null) {
                    @Override
                    public BakedModel getBlockModel(BlockState state) {
                        return part;
                    }
                };
                assertEquals(model == Model.CUBE || model == Model.UNCULLED,
                    new ImprintOcclusion().opaque(models, BlockPos.ZERO, Blocks.STONE.defaultBlockState()), model.name());
            }
        }
    }

    static BakedModel cube(TextureAtlasSprite sprite, Model model) {
        var builder = new SimpleBakedModel.Builder(true, true, true, ItemTransforms.NO_TRANSFORMS, ItemOverrides.EMPTY).particle(sprite);
        for (var side : Direction.values()) {
            if (side == Direction.UP && model == Model.MISSING) continue;
            var quad = face(side, sprite, model);
            if (model == Model.UNCULLED) builder.addUnculledFace(quad);
            else builder.addCulledFace(side, quad);
        }
        var entity = RenderType.entityCutout(TextureAtlas.LOCATION_BLOCKS);
        return builder.build(new RenderTypeGroup(model == Model.CUTOUT ? RenderType.cutout() : RenderType.solid(), entity));
    }

    static BakedQuad face(Direction side, TextureAtlasSprite sprite, Model model) {
        int[] order = {0, 1, 2, 3};
        if (side == Direction.UP) {
            order = switch (model) {
                case REPEATED -> new int[]{0, 1, 2, 2};
                case CROSSED -> new int[]{0, 2, 1, 3};
                case REVERSED -> new int[]{3, 2, 1, 0};
                default -> order;
            };
        }
        var vertices = new int[32];
        var info = FaceInfo.fromFacing(side);
        for (int i = 0; i < 4; i++) {
            var corner = info.getVertexInfo(order[i]);
            int at = 8 * i;
            vertices[at] = Float.floatToRawIntBits(corner.xFace == Direction.EAST.get3DDataValue()
                ? (model == Model.HALF && side == Direction.UP ? 0.5f : 1f) : 0f);
            vertices[at + 1] = Float.floatToRawIntBits(corner.yFace == Direction.UP.get3DDataValue() ? 1f : 0f);
            vertices[at + 2] = Float.floatToRawIntBits(corner.zFace == Direction.SOUTH.get3DDataValue() ? 1f : 0f);
            vertices[at + 3] = -1;
            vertices[at + 4] = Float.floatToRawIntBits(i < 2 ? sprite.getU0() : sprite.getU1());
            vertices[at + 5] = Float.floatToRawIntBits(i == 0 || i == 3 ? sprite.getV0() : sprite.getV1());
        }
        return new BakedQuad(vertices, -1, side, sprite, true);
    }
}
