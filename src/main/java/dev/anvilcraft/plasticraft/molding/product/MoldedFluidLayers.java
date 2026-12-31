package dev.anvilcraft.plasticraft.molding.product;

import dev.anvilcraft.plasticraft.fluid.FluidTransfer;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;

/** 同一组有序流体层供自动化、配方与按高度交互读取。 */
public interface MoldedFluidLayers extends ResourceHandler<FluidResource> {
    int getTanks();

    FluidStack getFluidInTank(int tank);

    int getTankCapacity(int tank);

    boolean isFluidValid(int tank, FluidStack fluid);

    @Override
    default int size() {
        return this.getTanks();
    }

    @Override
    default FluidResource getResource(int index) {
        return FluidResource.of(this.getFluidInTank(index));
    }

    @Override
    default long getAmountAsLong(int index) {
        return this.getFluidInTank(index).getAmount();
    }

    @Override
    default long getCapacityAsLong(int index, FluidResource resource) {
        return this.getTankCapacity(index);
    }

    @Override
    default boolean isValid(int index, FluidResource resource) {
        return this.isFluidValid(index, resource.toStack(1));
    }

    default int fill(FluidStack resource, FluidTransfer action) {
        return action.fill(this, resource);
    }

    default FluidStack drain(FluidStack resource, FluidTransfer action) {
        return action.drain(this, resource);
    }

    default FluidStack drain(int amount, FluidTransfer action) {
        return action.drain(this, amount);
    }
}
