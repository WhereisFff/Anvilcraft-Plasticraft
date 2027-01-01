package dev.anvilcraft.plasticraft.vapor;

import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import java.util.ArrayList;
import java.util.List;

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

    /** 联产配方只在支持分层替换的锅中执行。 */
    default boolean transform(FluidStack input, List<FluidStack> outputs, IFluidHandler.FluidAction action) {
        return false;
    }

    /** 先在各类锅自己的副本上验证全部液层的扣除和填充。 */
    static boolean applyFluids(IFluidHandler planned, FluidStack input, List<FluidStack> outputs) {
        if (!input.isEmpty() && !FluidStack.matches(planned.drain(input, IFluidHandler.FluidAction.EXECUTE), input)) {
            return false;
        }
        for (FluidStack output : outputs) {
            if (planned.fill(output, IFluidHandler.FluidAction.EXECUTE) != output.getAmount()) {
                return false;
            }
        }
        return true;
    }

    /** 汽化时整层取出再把剩余原料放回顶层，下一刻才能继续加工。 */
    default boolean vaporize(VaporizationOffer offer, IFluidHandler.FluidAction action) {
        FluidStack input = offer.input();
        var outputs = offer.liquids();
        if (!outputs.isEmpty()) {
            var top = this.getTopVaporizationFluid();
            if (!FluidStack.isSameFluidSameComponents(top, input) || top.getAmount() < input.getAmount()) {
                return false;
            }
            if (top.getAmount() > input.getAmount()) {
                outputs = new ArrayList<>(outputs);
                outputs.add(top.copyWithAmount(top.getAmount() - input.getAmount()));
            }
            return this.transform(top, outputs, action);
        }
        if (!FluidStack.matches(this.drainVaporizationFluid(input, IFluidHandler.FluidAction.SIMULATE), input)) {
            return false;
        }
        return action.simulate() || FluidStack.matches(this.drainVaporizationFluid(input, action), input);
    }
}
