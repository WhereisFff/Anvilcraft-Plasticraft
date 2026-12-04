package dev.anvilcraft.plasticraft.client.renderer;

import net.minecraft.client.renderer.FaceInfo;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;

import java.util.IdentityHashMap;
import java.util.Map;

/** 仅在模型六面均由完整的不透明四边形覆盖时裁掉贴纸背面。 */
final class ImprintOcclusion {
    private final Map<BlockState, Boolean> cubes = new IdentityHashMap<>();
    private final Map<TextureAtlasSprite, Boolean> sprites = new IdentityHashMap<>();
    private final RandomSource random = RandomSource.create();

    boolean opaque(BlockModelShaper models, BlockPos pos, BlockState state) {
        if (!(models.getBlockModel(state) instanceof SimpleBakedModel model) || model.getClass() != SimpleBakedModel.class) {
            return false;
        }
        return this.cubes.computeIfAbsent(state, ignored -> {
            this.random.setSeed(state.getSeed(pos));
            if (!model.getRenderTypes(state, this.random, ModelData.EMPTY).contains(RenderType.solid())) {
                return false;
            }
            int sides = 0;
            for (var quad : model.getQuads(state, null, this.random, ModelData.EMPTY, RenderType.solid())) {
                if (this.opaqueFace(quad)) {
                    sides |= 1 << quad.getDirection().ordinal();
                }
            }
            for (Direction side : Direction.values()) {
                if ((sides & (1 << side.ordinal())) == 0 && model.getQuads(state, side, this.random, ModelData.EMPTY, RenderType.solid())
                    .stream().noneMatch(quad -> quad.getDirection() == side && this.opaqueFace(quad))) {
                    return false;
                }
            }
            return true;
        });
    }

    private boolean opaqueFace(BakedQuad quad) {
        if (quad.isTinted() || !this.sprites.computeIfAbsent(quad.getSprite(), ImprintOcclusion::opaqueSprite)) {
            return false;
        }
        var vertices = quad.getVertices();
        var face = FaceInfo.fromFacing(quad.getDirection());
        for (int start = 0; start < 4; start++) {
            boolean match = true;
            for (int i = 0; i < 4; i++) {
                int offset = i * (vertices.length / 4);
                var corner = face.getVertexInfo((start + i) % 4);
                if ((vertices[offset + 3] >>> 24) != 255
                    || Float.intBitsToFloat(vertices[offset]) != (corner.xFace == Direction.EAST.get3DDataValue() ? 1 : 0)
                    || Float.intBitsToFloat(vertices[offset + 1]) != (corner.yFace == Direction.UP.get3DDataValue() ? 1 : 0)
                    || Float.intBitsToFloat(vertices[offset + 2]) != (corner.zFace == Direction.SOUTH.get3DDataValue() ? 1 : 0)) {
                    match = false;
                    break;
                }
            }
            if (match) {
                return true;
            }
        }
        return false;
    }

    private static boolean opaqueSprite(TextureAtlasSprite sprite) {
        var contents = sprite.contents();
        var frames = contents.getUniqueFrames().iterator();
        while (frames.hasNext()) {
            int frame = frames.nextInt();
            for (int y = 0; y < contents.height(); y++) {
                for (int x = 0; x < contents.width(); x++) {
                    if ((sprite.getPixelRGBA(frame, x, y) >>> 24) != 255) {
                        return false;
                    }
                }
            }
        }
        return true;
    }
}
