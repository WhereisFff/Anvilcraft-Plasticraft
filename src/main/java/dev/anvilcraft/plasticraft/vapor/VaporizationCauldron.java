package dev.anvilcraft.plasticraft.vapor;

import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** 喷流加热的容器提供表层流体和实际排气位置。 */
public interface VaporizationCauldron {
    BlockPos vaporizationPos();

    /** 标准大型炼药锅以中层中心为原点，其余容器按实际高度定位。 */
    default BlockPos outletPos() {
        return this.vaporizationPos().above(2);
    }

    /** 只有贴合排气口时，上方的设备才能收到气体。 */
    default boolean canConnectOutlet() {
        return true;
    }

    boolean isMainVaporizationPart();

    FluidStack getTopVaporizationFluid();

    /** 按报价精确抽取顶层流体；模拟与执行语义与 {@link IFluidHandler.FluidAction} 一致。 */
    FluidStack drainVaporizationFluid(FluidStack resource, IFluidHandler.FluidAction action);

    /** 扣料与液体副产物必须全部成功。仅支持抽取的容器拒绝联产配方。 */
    default boolean vaporize(VaporizationOffer offer, IFluidHandler.FluidAction action) {
        if (!offer.liquids().isEmpty()) {
            return false;
        }
        FluidStack input = offer.input();
        if (!FluidStack.matches(this.drainVaporizationFluid(input, IFluidHandler.FluidAction.SIMULATE), input)) {
            return false;
        }
        return action.simulate() || FluidStack.matches(this.drainVaporizationFluid(input, action), input);
    }
}
