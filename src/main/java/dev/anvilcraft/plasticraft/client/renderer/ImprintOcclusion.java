package dev.anvilcraft.plasticraft.client.renderer;

import net.minecraft.client.renderer.FaceInfo;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.resources.model.SimpleModelWrapper;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** 使用与区段烘焙相同的模型变体，资源包可以把实心宿主替换成开孔模型。 */
final class ImprintOcclusion {
    private static final Direction[] DIRECTIONS = Direction.values();
    private static final Vector3fc[][] CORNERS = cubeCorners();
    private final Map<BlockStateModelPart, Boolean> cubes = new IdentityHashMap<>();
    private final List<BlockStateModelPart> parts = new ArrayList<>();
    private final RandomSource random = RandomSource.create();

    boolean opaque(BlockStateModelSet models, BlockAndTintGetter region, BlockPos pos, BlockState state) {
        this.parts.clear();
        this.random.setSeed(state.getSeed(pos));
        models.get(state).collectParts(region, pos, state, this.random, this.parts);
        for (var part : this.parts) {
            if (part instanceof SimpleModelWrapper && this.cubes.computeIfAbsent(part, ImprintOcclusion::fullCube)) {
                return true;
            }
        }
        return false;
    }

    static boolean fullCube(BlockStateModelPart part) {
        int sides = 0;
        for (var quad : part.getQuads(null)) {
            if (opaqueFace(quad)) {
                sides |= 1 << quad.direction().ordinal();
            }
        }
        for (Direction side : DIRECTIONS) {
            if ((sides & (1 << side.ordinal())) == 0
                && part.getQuads(side).stream().noneMatch(q -> q.direction() == side && opaqueFace(q))) {
                return false;
            }
        }
        return true;
    }

    private static boolean opaqueFace(BakedQuad quad) {
        var material = quad.materialInfo();
        if (material.layer() != ChunkSectionLayer.SOLID || material.isTinted() || !material.sprite().contents().transparency().isOpaque()) {
            return false;
        }
        for (int i = 0; i < 4; i++) {
            if (quad.bakedColors().color(i) >>> 24 != 255) {
                return false;
            }
        }
        var corners = CORNERS[quad.direction().ordinal()];
        for (int start = 0; start < 4; start++) {
            if (quad.position0().equals(corners[start], 0) && quad.position1().equals(corners[(start + 1) % 4], 0)
                && quad.position2().equals(corners[(start + 2) % 4], 0) && quad.position3().equals(corners[(start + 3) % 4], 0)) {
                return true;
            }
        }
        return false;
    }

    private static Vector3fc[][] cubeCorners() {
        var corners = new Vector3fc[DIRECTIONS.length][4];
        var min = new Vector3f();
        var max = new Vector3f(1);
        for (var side : DIRECTIONS) {
            var info = FaceInfo.fromFacing(side);
            for (int i = 0; i < 4; i++) {
                corners[side.ordinal()][i] = info.getVertexInfo(i).select(min, max);
            }
        }
        return corners;
    }
}
