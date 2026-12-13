package dev.anvilcraft.plasticraft.vapor;

import dev.dubhe.anvilcraft.api.fluid.LargeCauldronFluidHandler;
import dev.dubhe.anvilcraft.block.entity.LargeCauldronBlockEntity;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jspecify.annotations.Nullable;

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
    public boolean vaporize(VaporizationOffer offer, IFluidHandler.FluidAction action) {
        var outputs = offer.liquids();
        if (outputs.isEmpty()) {
            return VaporizationCauldron.super.vaporize(offer, action);
        }
        var input = offer.input();
        var original = this.getTopVaporizationFluid();
        if (!FluidStack.isSameFluidSameComponents(original, input) || original.getAmount() < input.getAmount()) {
            return false;
        }
        // 先整层取出再放回余量，避免新液体覆盖顶层原料并阻塞下一刻的气化。
        int remaining = original.getAmount() - input.getAmount();
        var fluids = this.cauldron.getFluids();
        var planned = new LargeCauldronFluidHandler(() -> {
        });
        planned.setFluids(fluids.copyFluids());
        var drained = planned.drain(original.getAmount(), IFluidHandler.FluidAction.EXECUTE);
        if (!FluidStack.matches(drained, original)) {
            return false;
        }
        for (FluidStack output : outputs) {
            if (planned.fill(output, IFluidHandler.FluidAction.EXECUTE) != output.getAmount()) {
                return false;
            }
        }
        if (remaining > 0 && planned.fill(original.copyWithAmount(remaining), IFluidHandler.FluidAction.EXECUTE) != remaining) {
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
