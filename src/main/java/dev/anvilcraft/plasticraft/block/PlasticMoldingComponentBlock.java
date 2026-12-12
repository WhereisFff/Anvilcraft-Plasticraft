package dev.anvilcraft.plasticraft.block;

import dev.anvilcraft.plasticraft.block.entity.PlasticMoldingChamberBlockEntity;
import dev.anvilcraft.plasticraft.init.block.PlasticraftBlocks;
import dev.anvilcraft.plasticraft.molding.machine.MoldingFormingMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/** 顶装组件从同一个控制器取得安装方向、电源和操作菜单。 */
abstract class PlasticMoldingComponentBlock extends BaseEntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;

    PlasticMoldingComponentBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(POWERED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, POWERED);
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return level.getBlockState(pos.below()).is(PlasticraftBlocks.PLASTIC_MOLDING_CHAMBER.get());
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockPos controller = context.getClickedPos().below();
        MoldingFormingMode mode = this instanceof Plastic3DPrintingComponentBlock
            ? MoldingFormingMode.PRINTING : MoldingFormingMode.IMPRINTING;
        if (!(context.getLevel().getBlockEntity(controller) instanceof PlasticMoldingChamberBlockEntity chamber)
            || !chamber.canInstallComponent(mode)) {
            return null;
        }
        return align(this.defaultBlockState(), chamber.getBlockState());
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!level.isClientSide() && !oldState.is(this)) {
            BlockState below = level.getBlockState(pos.below());
            if (below.is(PlasticraftBlocks.PLASTIC_MOLDING_CHAMBER.get())) {
                BlockState aligned = align(state, below);
                if (aligned != state) {
                    level.setBlock(pos, aligned, Block.UPDATE_ALL);
                }
            }
        }
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState neighborState, LevelAccessor level,
                                     BlockPos pos, BlockPos neighbor) {
        if (side == Direction.DOWN) {
            return neighborState.is(PlasticraftBlocks.PLASTIC_MOLDING_CHAMBER.get())
                ? align(state, neighborState) : Blocks.AIR.defaultBlockState();
        }
        return super.updateShape(state, side, neighborState, level, pos, neighbor);
    }

    private static BlockState align(BlockState state, BlockState chamber) {
        return state.setValue(FACING, chamber.getValue(PlasticMoldingChamberBlock.FACING))
            .setValue(POWERED, chamber.getValue(PlasticMoldingChamberBlock.POWERED));
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer serverPlayer
            && level.getBlockEntity(pos.below()) instanceof PlasticMoldingChamberBlockEntity chamber) {
            chamber.openMenu(serverPlayer);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return 1;
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }

    static VoxelShape rotateHorizontal(VoxelShape shape, Direction facing) {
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
