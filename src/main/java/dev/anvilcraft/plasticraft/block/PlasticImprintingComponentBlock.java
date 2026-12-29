package dev.anvilcraft.plasticraft.block;

import com.mojang.serialization.MapCodec;
import dev.anvilcraft.plasticraft.block.entity.PlasticImprintingComponentBlockEntity;
import dev.anvilcraft.plasticraft.init.block.PlasticraftBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** 顶装压印台自身保存颜料，下方成型舱保存草图。 */
public class PlasticImprintingComponentBlock extends PlasticMoldingComponentBlock {
    private static final MapCodec<PlasticImprintingComponentBlock> CODEC = simpleCodec(PlasticImprintingComponentBlock::new);
    private static final VoxelShape BODY = bodyShape();
    private static final Map<Direction, VoxelShape> BODY_SHAPES = rotations(BODY);
    private static final Map<Direction, VoxelShape> POWERED_SHAPES = rotations(
        Shapes.or(BODY, box(0, 10, 13.9, 16, 18, 14))
    );

    public PlasticImprintingComponentBlock(Properties properties) {
        super(properties);
    }

    private static Map<Direction, VoxelShape> rotations(VoxelShape shape) {
        Map<Direction, VoxelShape> result = new EnumMap<>(Direction.class);
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            result.put(facing, rotateHorizontal(shape, facing));
        }
        return result;
    }

    private static VoxelShape bodyShape() {
        // 按高度切分 22.5° 侧臂，顶部斜端面用更薄的台阶贴合。
        VoxelShape leftBrace = Shapes.or(
            box(0.5, 3, 6.458, 2.5, 4, 10.121),
            box(0.5, 4, 6.873, 2.5, 5, 10.535),
            box(0.5, 5, 7.287, 2.5, 6, 10.949),
            box(0.5, 6, 7.701, 2.5, 7, 11.363),
            box(0.5, 7, 8.115, 2.5, 8, 11.778),
            box(0.5, 8, 8.529, 2.5, 9, 11.989),
            box(0.5, 9, 8.944, 2.5, 9.25, 10.807),
            box(0.5, 9.25, 9.047, 2.5, 9.5, 10.204),
            box(0.5, 9.5, 9.151, 2.5, 9.659, 9.6)
        );
        return Shapes.or(
            leftBrace,
            leftBrace.move(13d / 16, 0, 0),
            box(1, -1, 3, 15, 0, 15),
            box(0, 0, 3, 16, 3, 16),
            box(0, 3, 11, 16, 9, 16),
            box(3, 3, 2, 13, 6, 6),
            box(2, 3, 2, 3, 7, 6),
            box(13, 3, 2, 14, 7, 6),
            box(3, 4, 7, 5, 8, 9),
            box(6, 4, 7, 8, 8, 9),
            box(9, 4, 7, 11, 8, 9),
            box(12, 4, 7, 14, 8, 9),
            box(2, 3, 7, 14, 4, 9),
            box(2, 8, 7, 14, 10, 10)
        );
    }

    @Override
    protected MapCodec<PlasticImprintingComponentBlock> codec() {
        return CODEC;
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        List<ItemStack> drops = super.getDrops(state, params);
        if (params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof PlasticImprintingComponentBlockEntity component
            && component.pigmentMask() != 0) {
            for (ItemStack drop : drops) {
                if (drop.is(this.asItem())) {
                    component.saveToItem(drop, params.getLevel().registryAccess());
                }
            }
        }
        return drops;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return PlasticraftBlockEntities.PLASTIC_IMPRINTING_COMPONENT.create(pos, state);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return (state.getValue(POWERED) ? POWERED_SHAPES : BODY_SHAPES).get(state.getValue(FACING));
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return BODY_SHAPES.get(state.getValue(FACING));
    }
}
