package dev.anvilcraft.plasticraft.client.renderer;

import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.dubhe.anvilcraft.util.ModClientFluidTypeExtensionImpl;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.block.FluidRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.client.fluid.CustomFluidRenderer;
import net.neoforged.neoforge.client.fluid.FluidTintSource;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/** 使用单张 16x16 动画帧完整渲染流体的静止面与流动面。 */
public class HighViscosityResinFluidExtension extends ModClientFluidTypeExtensionImpl implements FluidTintSource, CustomFluidRenderer {
    private final Material texture;
    private final int tintColor;
    private static final float MAX_FLUID_HEIGHT = 8.0F / 9.0F;
    private static final float FACE_OFFSET = 0.001F;

    public HighViscosityResinFluidExtension() {
        this(
            AnvilcraftPlasticraft.of("fluid/liquid_high_viscosity_resin"),
            0x6B481D,
            1.5F,
            0xFFFFFFFF,
            false
        );
    }

    public HighViscosityResinFluidExtension(Identifier texture) {
        super();
        this.texture = new Material(texture);
        this.tintColor = -1;
    }

    public HighViscosityResinFluidExtension(
        Identifier texture,
        int fogColor,
        float fogDistance,
        int tintColor,
        boolean opaque
    ) {
        super(fogColor, fogDistance);
        this.texture = new Material(texture, !opaque);
        this.tintColor = tintColor;
    }

    public FluidModel.Unbaked model() {
        return new FluidModel.Unbaked(this.texture.withForceTranslucent(!this.isOpaque()),
            this.texture.withForceTranslucent(!this.isOpaque()), null, this, this);
    }

    public boolean isOpaque() {
        return !this.texture.forceTranslucent();
    }

    @Override
    public int color(FluidState state) {
        return this.tintColor;
    }

    @Override
    public boolean renderFluid(
        FluidRenderer renderer,
        FluidState fluidState,
        BlockAndTintGetter level,
        BlockPos pos,
        FluidRenderer.Output output,
        BlockState blockState
    ) {
        FluidModel model = Minecraft.getInstance().getModelManager().getFluidStateModelSet().get(fluidState);
        this.render(level, pos, output, model.layer(), blockState, fluidState, model.stillMaterial().sprite());
        return true;
    }

    private void render(
        BlockAndTintGetter level,
        BlockPos pos,
        FluidRenderer.Output output,
        ChunkSectionLayer layer,
        BlockState blockState,
        FluidState fluidState,
        TextureAtlasSprite sprite
    ) {
        BlockState belowState = level.getBlockState(pos.below());
        FluidState belowFluid = belowState.getFluidState();
        BlockState aboveState = level.getBlockState(pos.above());
        BlockState northState = level.getBlockState(pos.north());
        FluidState northFluid = northState.getFluidState();
        BlockState southState = level.getBlockState(pos.south());
        FluidState southFluid = southState.getFluidState();
        BlockState westState = level.getBlockState(pos.west());
        FluidState westFluid = westState.getFluidState();
        BlockState eastState = level.getBlockState(pos.east());
        FluidState eastFluid = eastState.getFluidState();

        boolean renderTop = !aboveState.shouldHideAdjacentFluidFace(Direction.DOWN, fluidState);
        boolean renderBottom = FluidRenderer.shouldRenderFace(
            fluidState,
            blockState,
            Direction.DOWN,
            belowState
        ) && !isFaceOccludedByNeighbor(level, pos, Direction.DOWN, MAX_FLUID_HEIGHT, belowState);
        boolean renderNorth = FluidRenderer.shouldRenderFace(
            fluidState,
            blockState,
            Direction.NORTH,
            northState
        );
        boolean renderSouth = FluidRenderer.shouldRenderFace(
            fluidState,
            blockState,
            Direction.SOUTH,
            southState
        );
        boolean renderWest = FluidRenderer.shouldRenderFace(
            fluidState,
            blockState,
            Direction.WEST,
            westState
        );
        boolean renderEast = FluidRenderer.shouldRenderFace(
            fluidState,
            blockState,
            Direction.EAST,
            eastState
        );
        if (!renderTop && !renderBottom && !renderNorth && !renderSouth && !renderWest && !renderEast) return;

        int tint = this.colorInWorld(fluidState, blockState, level, pos);
        float downShade = level.cardinalLighting().down();
        float upShade = level.cardinalLighting().up();
        float northShade = level.cardinalLighting().north();
        float westShade = level.cardinalLighting().west();
        Fluid fluid = fluidState.getType();
        float centerHeight = getHeight(level, fluid, pos, blockState, fluidState);
        float northEastHeight;
        float northWestHeight;
        float southEastHeight;
        float southWestHeight;
        if (centerHeight >= 1.0F) {
            northEastHeight = 1.0F;
            northWestHeight = 1.0F;
            southEastHeight = 1.0F;
            southWestHeight = 1.0F;
        } else {
            float northHeight = getHeight(level, fluid, pos.north(), northState, northFluid);
            float southHeight = getHeight(level, fluid, pos.south(), southState, southFluid);
            float eastHeight = getHeight(level, fluid, pos.east(), eastState, eastFluid);
            float westHeight = getHeight(level, fluid, pos.west(), westState, westFluid);
            northEastHeight = calculateAverageHeight(
                level,
                fluid,
                centerHeight,
                northHeight,
                eastHeight,
                pos.north().east()
            );
            northWestHeight = calculateAverageHeight(
                level,
                fluid,
                centerHeight,
                northHeight,
                westHeight,
                pos.north().west()
            );
            southEastHeight = calculateAverageHeight(
                level,
                fluid,
                centerHeight,
                southHeight,
                eastHeight,
                pos.south().east()
            );
            southWestHeight = calculateAverageHeight(
                level,
                fluid,
                centerHeight,
                southHeight,
                westHeight,
                pos.south().west()
            );
        }

        float x = (float) (pos.getX() & 15);
        float y = (float) (pos.getY() & 15);
        float z = (float) (pos.getZ() & 15);
        float bottomOffset = renderBottom ? FACE_OFFSET : 0.0F;

        if (renderTop && !isFaceOccludedByNeighbor(
            level,
            pos,
            Direction.UP,
            Math.min(Math.min(northWestHeight, southWestHeight), Math.min(southEastHeight, northEastHeight)),
            aboveState
        )) {
            northEastHeight -= FACE_OFFSET;
            northWestHeight -= FACE_OFFSET;
            southEastHeight -= FACE_OFFSET;
            southWestHeight -= FACE_OFFSET;
            float u0 = sprite.getU0();
            float u1 = sprite.getU1();
            float v0 = sprite.getV0();
            float v1 = sprite.getV1();
            int light = getLightColor(level, pos);
            emitFace(output, layer, x, y, z, Direction.UP, tint, upShade, light,
                new Vector3f(0, northWestHeight, 0), UVPair.pack(u0, v0),
                new Vector3f(0, southWestHeight, 1), UVPair.pack(u0, v1),
                new Vector3f(1, southEastHeight, 1), UVPair.pack(u1, v1),
                new Vector3f(1, northEastHeight, 0), UVPair.pack(u1, v0),
                fluidState.shouldRenderBackwardUpFace(level, pos.above()));
        }

        if (renderBottom) {
            float u0 = sprite.getU0();
            float u1 = sprite.getU1();
            float v0 = sprite.getV0();
            float v1 = sprite.getV1();
            int light = getLightColor(level, pos.below());
            emitFace(output, layer, x, y, z, Direction.DOWN, tint, downShade, light,
                new Vector3f(0, bottomOffset, 1), UVPair.pack(u0, v1),
                new Vector3f(0, bottomOffset, 0), UVPair.pack(u0, v0),
                new Vector3f(1, bottomOffset, 0), UVPair.pack(u1, v0),
                new Vector3f(1, bottomOffset, 1), UVPair.pack(u1, v1), false);
        }

        int light = getLightColor(level, pos);
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            float leftHeight;
            float rightHeight;
            float leftX;
            float rightX;
            float leftZ;
            float rightZ;
            boolean shouldRender;
            switch (direction) {
                case NORTH -> {
                    leftHeight = northWestHeight;
                    rightHeight = northEastHeight;
                    leftX = x;
                    rightX = x + 1.0F;
                    leftZ = z + FACE_OFFSET;
                    rightZ = z + FACE_OFFSET;
                    shouldRender = renderNorth;
                }
                case SOUTH -> {
                    leftHeight = southEastHeight;
                    rightHeight = southWestHeight;
                    leftX = x + 1.0F;
                    rightX = x;
                    leftZ = z + 1.0F - FACE_OFFSET;
                    rightZ = z + 1.0F - FACE_OFFSET;
                    shouldRender = renderSouth;
                }
                case WEST -> {
                    leftHeight = southWestHeight;
                    rightHeight = northWestHeight;
                    leftX = x + FACE_OFFSET;
                    rightX = x + FACE_OFFSET;
                    leftZ = z + 1.0F;
                    rightZ = z;
                    shouldRender = renderWest;
                }
                default -> {
                    leftHeight = northEastHeight;
                    rightHeight = southEastHeight;
                    leftX = x + 1.0F - FACE_OFFSET;
                    rightX = x + 1.0F - FACE_OFFSET;
                    leftZ = z;
                    rightZ = z + 1.0F;
                    shouldRender = renderEast;
                }
            }
            if (!shouldRender || isFaceOccludedByNeighbor(
                level,
                pos,
                direction,
                Math.max(leftHeight, rightHeight),
                level.getBlockState(pos.relative(direction))
            )) continue;

            float u0 = sprite.getU(0.0F);
            float u1 = sprite.getU(1.0F);
            float topV0 = sprite.getV(1.0F - leftHeight);
            float topV1 = sprite.getV(1.0F - rightHeight);
            float bottomV = sprite.getV(1.0F);
            float sideShade = direction.getAxis() == Direction.Axis.Z ? northShade : westShade;
            emitFace(output, layer, x, y, z, direction, tint, upShade * sideShade, light,
                new Vector3f(leftX - x, leftHeight, leftZ - z), UVPair.pack(u0, topV0),
                new Vector3f(rightX - x, rightHeight, rightZ - z), UVPair.pack(u1, topV1),
                new Vector3f(rightX - x, bottomOffset, rightZ - z), UVPair.pack(u1, bottomV),
                new Vector3f(leftX - x, bottomOffset, leftZ - z), UVPair.pack(u0, bottomV), true);
        }
    }

    private static boolean isFaceOccludedByNeighbor(
        BlockGetter level,
        BlockPos pos,
        Direction direction,
        float height,
        BlockState neighborState
    ) {
        if (!neighborState.canOcclude()) return false;
        VoxelShape fluidShape = Shapes.box(0.0D, 0.0D, 0.0D, 1.0D, height, 1.0D);
        VoxelShape neighborShape = neighborState.getOcclusionShape();
        return Shapes.blockOccludes(fluidShape, neighborShape, direction);
    }

    private static float calculateAverageHeight(
        BlockAndTintGetter level,
        Fluid fluid,
        float centerHeight,
        float firstHeight,
        float secondHeight,
        BlockPos diagonalPos
    ) {
        if (firstHeight >= 1.0F || secondHeight >= 1.0F) return 1.0F;
        float[] weightedHeight = new float[2];
        if (firstHeight > 0.0F || secondHeight > 0.0F) {
            float diagonalHeight = getHeight(level, fluid, diagonalPos);
            if (diagonalHeight >= 1.0F) return 1.0F;
            addWeightedHeight(weightedHeight, diagonalHeight);
        }
        addWeightedHeight(weightedHeight, centerHeight);
        addWeightedHeight(weightedHeight, firstHeight);
        addWeightedHeight(weightedHeight, secondHeight);
        return weightedHeight[0] / weightedHeight[1];
    }

    private static void addWeightedHeight(float[] output, float height) {
        if (height >= 0.8F) {
            output[0] += height * 10.0F;
            output[1] += 10.0F;
        } else if (height >= 0.0F) {
            output[0] += height;
            output[1]++;
        }
    }

    private static float getHeight(BlockAndTintGetter level, Fluid fluid, BlockPos pos) {
        BlockState blockState = level.getBlockState(pos);
        return getHeight(level, fluid, pos, blockState, blockState.getFluidState());
    }

    private static float getHeight(
        BlockAndTintGetter level,
        Fluid fluid,
        BlockPos pos,
        BlockState blockState,
        FluidState fluidState
    ) {
        if (fluidState.is(fluid)) {
            return level.getBlockState(pos.above()).getFluidState().is(fluid)
                ? 1.0F
                : fluidState.getOwnHeight();
        }
        return blockState.isSolid() ? -1.0F : 0.0F;
    }

    private static void emitFace(
        FluidRenderer.Output output, ChunkSectionLayer layer, float x, float y, float z,
        Direction face, int tint, float shade, int light,
        Vector3fc a, long uvA, Vector3fc b, long uvB, Vector3fc c, long uvC, Vector3fc d, long uvD,
        boolean doubleSided
    ) {
        int brightness = Math.round(shade * 255);
        BakedQuad quad = new BakedQuad(a, b, c, d, uvA, uvB, uvC, uvD, face, null);
        output.put(layer, x, y, z, quad, tint, brightness, light);
        if (doubleSided) {
            BakedQuad back = new BakedQuad(a, d, c, b, uvA, uvD, uvC, uvB, face.getOpposite(), null);
            output.put(layer, x, y, z, back, tint, brightness, light);
        }
    }

    private static int getLightColor(BlockAndTintGetter level, BlockPos pos) {
        int currentLight = LightCoordsUtil.getLightCoords(level, pos);
        int aboveLight = LightCoordsUtil.getLightCoords(level, pos.above());
        int blockLight = Math.max(currentLight & 0xFF, aboveLight & 0xFF);
        int skyLight = Math.max(currentLight >> 16 & 0xFF, aboveLight >> 16 & 0xFF);
        return blockLight | skyLight << 16;
    }
}
