package dev.anvilcraft.plasticraft.item;

import dev.anvilcraft.plasticraft.init.block.PlasticraftBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** 两种成型舱组件共用顶部安装交互和放置预览。 */
public class PlasticMoldingComponentItem extends BlockItem {
    public PlasticMoldingComponentItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        return super.useOn(placementContext(context));
    }

    /** 在控制器上安装部件时，预览与交互使用同一个顶部安装位置。 */
    public static UseOnContext placementContext(UseOnContext context) {
        BlockPos pos = context.getClickedPos();
        if (context.getLevel().getBlockState(pos).is(PlasticraftBlocks.PLASTIC_MOLDING_CHAMBER.get())) {
            // 只重定向安装位置，保留原版的占位检查、组件数据、音效与物品消耗。
            context = new UseOnContext(context.getLevel(), context.getPlayer(), context.getHand(), context.getItemInHand(),
                new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0.5, 0), Direction.UP, pos, false));
        }
        return context;
    }
}
