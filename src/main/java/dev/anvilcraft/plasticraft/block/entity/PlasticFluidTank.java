package dev.anvilcraft.plasticraft.block.entity;

import dev.anvilcraft.plasticraft.fluid.FluidTransfer;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidUtil;

/** 机器单槽储罐允许生产流程独立试算，也允许外部管道在同一事务中搬运。 */
class PlasticFluidTank extends FluidStacksResourceHandler {
    PlasticFluidTank(int capacity) {
        super(1, capacity);
    }

    void setCapacity(int capacity) {
        this.capacity = capacity;
    }

    FluidStack getFluid() {
        return FluidUtil.getStack(this, 0);
    }

    int getFluidAmount() {
        return this.getAmountAsInt(0);
    }

    void setFluid(FluidStack fluid) {
        this.set(0, FluidResource.of(fluid), fluid.getAmount());
    }

    int fill(FluidStack fluid, FluidTransfer action) {
        return action.fill(this, fluid);
    }

    FluidStack drain(FluidStack requested, FluidTransfer action) {
        return action.drain(this, requested);
    }

    FluidStack drain(int amount, FluidTransfer action) {
        return action.drain(this, amount);
    }
}
