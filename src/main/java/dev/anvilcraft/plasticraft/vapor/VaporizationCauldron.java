package dev.anvilcraft.plasticraft.vapor;

import dev.anvilcraft.plasticraft.fluid.FluidTransfer;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.fluids.FluidStack;

/** 气化运行时所需的大型炼药锅最小契约。 */
public interface VaporizationCauldron {
    BlockPos vaporizationPos();

    boolean isMainVaporizationPart();

    FluidStack getTopVaporizationFluid();

    /** 按报价精确抽取顶层流体；模拟与执行语义与 {@link FluidTransfer} 一致。 */
    FluidStack drainVaporizationFluid(FluidStack resource, FluidTransfer action);

    /** 扣料与液体副产物必须全部成功。仅支持抽取的容器拒绝联产配方。 */
    default boolean vaporize(VaporizationOffer offer, FluidTransfer action) {
        if (!offer.liquids().isEmpty()) {
            return false;
        }
        FluidStack input = offer.input();
        if (!FluidStack.matches(this.drainVaporizationFluid(input, FluidTransfer.SIMULATE), input)) {
            return false;
        }
        return action == FluidTransfer.SIMULATE || FluidStack.matches(this.drainVaporizationFluid(input, action), input);
    }
}
