package dev.anvilcraft.plasticraft.vapor;

import dev.anvilcraft.plasticraft.fluid.FluidTransfer;
import dev.dubhe.anvilcraft.block.entity.LargeCauldronBlockEntity;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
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
    public FluidStack drainVaporizationFluid(FluidStack resource, FluidTransfer action) {
        try (var tx = Transaction.openRoot()) {
            int amount = this.cauldron.getFluids().extract(FluidResource.of(resource), resource.getAmount(), tx);
            if (action == FluidTransfer.EXECUTE) {
                tx.commit();
            }
            return resource.copyWithAmount(amount);
        }
    }

    @Override
    public boolean vaporize(VaporizationOffer offer, FluidTransfer action) {
        var outputs = offer.liquids();
        if (outputs.isEmpty()) {
            return VaporizationCauldron.super.vaporize(offer, action);
        }
        var fluids = this.cauldron.getFluids();
        return vaporizeLayer(fluids, fluids.getLayerCount() - 1, this.getTopVaporizationFluid(), offer, action);
    }

    /** 成型大锅的顶部视图从零开始编号，本体大锅则从底部开始编号。 */
    public static boolean vaporizeLayer(
        ResourceHandler<FluidResource> fluids, int top, FluidStack original, VaporizationOffer offer, FluidTransfer action
    ) {
        var input = offer.input();
        if (!FluidStack.isSameFluidSameComponents(original, input) || original.getAmount() < input.getAmount()) {
            return false;
        }
        // 先整层取出再放回余量，避免新液体覆盖顶层原料并阻塞下一刻的气化。
        int remaining = original.getAmount() - input.getAmount();
        try (var tx = Transaction.openRoot()) {
            var resource = FluidResource.of(original);
            if (top < 0 || fluids.extract(top, resource, original.getAmount(), tx) != original.getAmount()) {
                return false;
            }
            for (FluidStack output : offer.liquids()) {
                if (fluids.insert(FluidResource.of(output), output.getAmount(), tx) != output.getAmount()) {
                    return false;
                }
            }
            if (remaining > 0 && fluids.insert(resource, remaining, tx) != remaining) {
                return false;
            }
            if (action == FluidTransfer.EXECUTE) {
                tx.commit();
            }
            return true;
        }
    }

    public static @Nullable LargeCauldronBlockEntity unwrap(VaporizationCauldron cauldron) {
        return cauldron instanceof LargeCauldronVaporHost host ? host.cauldron() : null;
    }
}
