package dev.anvilcraft.plasticraft.block;

import com.mojang.serialization.MapCodec;
import dev.anvilcraft.plasticraft.block.entity.PlasticMoldingChamberBlockEntity;
import dev.anvilcraft.plasticraft.init.block.PlasticraftBlockEntities;
import dev.dubhe.anvilcraft.item.DiskItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.EnumMap;
import java.util.Map;

/** 安装在塑料成型舱顶部并驱动高精度逐体素打印的组件。 */
public class Plastic3DPrintingComponentBlock extends PlasticMoldingComponentBlock {
    public static final MapCodec<Plastic3DPrintingComponentBlock> CODEC = simpleCodec(
        Plastic3DPrintingComponentBlock::new
    );
    private static final VoxelShape NORTH_SHAPE = Shapes.or(
        box(0.0D, 0.0D, 3.0D, 16.0D, 3.0D, 16.0D),
        box(0.0D, 3.0D, 11.0D, 16.0D, 9.0D, 16.0D),
        box(3.0D, 2.0D, 1.0D, 13.0D, 10.0D, 11.0D),
        box(0.0D, 9.0D, 13.0D, 16.0D, 16.0D, 16.0D)
    );
    private static final Map<Direction, VoxelShape> SHAPES = new EnumMap<>(Direction.class);

    static {
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            SHAPES.put(facing, rotateHorizontal(NORTH_SHAPE, facing));
        }
    }

    public Plastic3DPrintingComponentBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends Plastic3DPrintingComponentBlock> codec() {
        return CODEC;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return PlasticraftBlockEntities.PLASTIC_3D_PRINTING_COMPONENT.create(pos, state);
    }

    @Override
    protected ItemInteractionResult useItemOn(
        ItemStack stack,
        BlockState state,
        Level level,
        BlockPos pos,
        Player player,
        InteractionHand hand,
        BlockHitResult hitResult
    ) {
        if (!(stack.getItem() instanceof DiskItem)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (player instanceof ServerPlayer serverPlayer
            && level.getBlockEntity(pos.below()) instanceof PlasticMoldingChamberBlockEntity chamber) {
            chamber.openMenu(serverPlayer);
        }
        return ItemInteractionResult.SUCCESS;
    }

    @Override
    protected VoxelShape getShape(
        BlockState state,
        BlockGetter level,
        BlockPos pos,
        CollisionContext context
    ) {
        return SHAPES.getOrDefault(state.getValue(FACING), NORTH_SHAPE);
    }

    private static VoxelShape rotateHorizontal(VoxelShape shape, Direction facing) {
        int times = (facing.get2DDataValue() - Direction.NORTH.get2DDataValue() + 4) % 4;
        VoxelShape result = shape;
        for (int step = 0; step < times; step++) {
            VoxelShape rotated = Shapes.empty();
            for (AABB box : result.toAabbs()) {
                rotated = Shapes.or(
                    rotated,
                    Shapes.box(1.0D - box.maxZ, box.minY, box.minX, 1.0D - box.minZ, box.maxY, box.maxX)
                );
            }
            result = rotated;
        }
        return result.optimize();
    }
}
