package dev.anvilcraft.plasticraft.fluid;

import dev.anvilcraft.plasticraft.init.block.PlasticraftFluids;
import dev.anvilcraft.plasticraft.item.HighViscosityResinBucketItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.wrappers.FluidBucketWrapper;

/** 容器能接收桶内全部余量时才交还空桶，模拟抽取不修改物品。 */
public final class ResinBucketWrapper extends FluidBucketWrapper {
    public ResinBucketWrapper(ItemStack stack) {
        super(stack);
    }

    @Override
    public FluidStack getFluid() {
        int amount = HighViscosityResinBucketItem.amount(this.container);
        return amount == 0 ? FluidStack.EMPTY : new FluidStack(PlasticraftFluids.LIQUID_HIGH_VISCOSITY_RESIN.get(), amount);
    }

    @Override
    public int fill(FluidStack resource, FluidAction action) {
        return 0;
    }

    @Override
    public FluidStack drain(FluidStack resource, FluidAction action) {
        return FluidStack.isSameFluidSameComponents(resource, this.getFluid())
            ? this.drain(resource.getAmount(), action) : FluidStack.EMPTY;
    }

    @Override
    public FluidStack drain(int maxDrain, FluidAction action) {
        FluidStack fluid = this.getFluid();
        if (this.container.getCount() != 1 || fluid.isEmpty() || maxDrain < fluid.getAmount()) {
            return FluidStack.EMPTY;
        }
        if (action.execute()) {
            this.setFluid(FluidStack.EMPTY);
        }
        return fluid;
    }
}
