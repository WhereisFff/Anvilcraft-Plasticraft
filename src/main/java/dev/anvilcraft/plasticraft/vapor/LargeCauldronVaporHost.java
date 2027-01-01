package dev.anvilcraft.plasticraft.vapor;

import dev.dubhe.anvilcraft.api.fluid.LargeCauldronFluidHandler;
import dev.dubhe.anvilcraft.block.entity.LargeCauldronBlockEntity;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** 把铁砧工艺大型炼药锅适配到塑料工艺气化运行时。 */
public record LargeCauldronVaporHost(LargeCauldronBlockEntity cauldron) implements VaporizationCauldron {
    @Override
    public BlockPos vaporizationPos() {
        return this.cauldron.getBlockPos();
    }

    @Override
    public boolean isMainVaporizationPart() {
        return this.cauldron.isMainPart();
    }

    @Override
    public FluidStack getTopVaporizationFluid() {
        return this.cauldron.getTopFluid();
    }

    @Override
    public FluidStack drainVaporizationFluid(FluidStack resource, IFluidHandler.FluidAction action) {
        return this.cauldron.getFluids().topAccess().drain(resource, action);
    }

    @Override
    public boolean transform(FluidStack input, List<FluidStack> outputs, IFluidHandler.FluidAction action) {
        var fluids = this.cauldron.getFluids();
        var planned = new LargeCauldronFluidHandler(() -> {
        });
        planned.setFluids(fluids.copyFluids());
        if (!VaporizationCauldron.applyFluids(planned, input, outputs)) {
            return false;
        }
        if (action.execute()) {
            fluids.setFluids(planned.copyFluids());
        }
        return true;
    }

    public static @Nullable LargeCauldronBlockEntity unwrap(VaporizationCauldron cauldron) {
        return cauldron instanceof LargeCauldronVaporHost host ? host.cauldron() : null;
    }
}
