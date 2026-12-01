package dev.anvilcraft.plasticraft.block;

import com.mojang.serialization.MapCodec;
import dev.anvilcraft.plasticraft.init.block.PlasticraftBlockEntities;
import dev.dubhe.anvilcraft.item.utility.DiskItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Map;

/** 安装在塑料成型舱顶部并驱动高精度逐体素打印的组件。 */
public class Plastic3DPrintingComponentBlock extends PlasticMoldingComponentBlock {
    public static final MapCodec<Plastic3DPrintingComponentBlock> CODEC = simpleCodec(Plastic3DPrintingComponentBlock::new);
    private static final Map<Direction, VoxelShape> SHAPES = Shapes.rotateHorizontal(Shapes.or(
        box(0, 0, 3, 16, 3, 16),
        box(0, 3, 11, 16, 9, 16),
        box(3, 2, 1, 13, 10, 11),
        box(0, 9, 13, 16, 16, 16)
    ));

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
    protected InteractionResult useItemOn(
        ItemStack stack,
        BlockState state,
        Level level,
        BlockPos pos,
        Player player,
        InteractionHand hand,
        BlockHitResult hitResult
    ) {
        if (stack.getItem() instanceof DiskItem) {
            return this.useWithoutItem(state, level, pos, player, hitResult);
        }
        return InteractionResult.TRY_WITH_EMPTY_HAND;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(FACING));
    }
}
