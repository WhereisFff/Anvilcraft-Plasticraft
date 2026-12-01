package dev.anvilcraft.plasticraft.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** 为顶装压印台提供随方块状态点亮的全息屏。 */
public final class PlasticImprintingComponentBlockEntity extends BlockEntity {
    public PlasticImprintingComponentBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }
}
