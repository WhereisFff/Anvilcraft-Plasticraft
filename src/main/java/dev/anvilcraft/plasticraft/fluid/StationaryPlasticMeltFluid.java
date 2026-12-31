package dev.anvilcraft.plasticraft.fluid;

import dev.anvilcraft.plasticraft.item.PlasticMeltColor;
import dev.dubhe.anvilcraft.fluid.WaterMovementFlowingFluid;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.function.Supplier;

/** 熔体在世界中保持单格静止，装桶时将颜色写回物品组件。 */
public final class StationaryPlasticMeltFluid extends WaterMovementFlowingFluid {
    public StationaryPlasticMeltFluid(Fluid.Properties properties, Supplier<? extends LiquidBlock> block) {
        super(properties, block, 40, 1, 8, 0.01);
    }

    @Override
    public void tick(ServerLevel level, BlockPos pos, BlockState block, FluidState state) {
        // 熔体冷却由方块处理，流体刻不能向相邻位置扩散。
    }

    @Override
    public Vec3 getFlow(BlockGetter level, BlockPos pos, FluidState state) {
        return Vec3.ZERO;
    }

    @Override
    public ItemStack getBucket(FluidStack stack) {
        ItemStack bucket = super.getBucket(stack);
        PlasticMeltColor.set(bucket, PlasticMeltColor.get(stack));
        return bucket;
    }
}
