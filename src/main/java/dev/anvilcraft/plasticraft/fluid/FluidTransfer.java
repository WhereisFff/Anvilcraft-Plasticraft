package dev.anvilcraft.plasticraft.fluid;

import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandlerUtil;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/** 用同一条资源事务路径试算或执行整栈流体操作，试算结束时自动撤销所有变动。 */
public enum FluidTransfer {
    SIMULATE,
    EXECUTE;

    public int fill(ResourceHandler<FluidResource> handler, FluidStack fluid) {
        if (fluid.isEmpty()) {
            return 0;
        }
        try (var tx = Transaction.openRoot()) {
            int inserted = handler.insert(FluidResource.of(fluid), fluid.getAmount(), tx);
            if (this == EXECUTE) {
                tx.commit();
            }
            return inserted;
        }
    }

    public FluidStack drain(ResourceHandler<FluidResource> handler, FluidStack requested) {
        if (requested.isEmpty()) {
            return FluidStack.EMPTY;
        }
        try (var tx = Transaction.openRoot()) {
            int extracted = handler.extract(FluidResource.of(requested), requested.getAmount(), tx);
            if (this == EXECUTE) {
                tx.commit();
            }
            return requested.copyWithAmount(extracted);
        }
    }

    public FluidStack drain(ResourceHandler<FluidResource> handler, int amount) {
        if (amount <= 0) {
            return FluidStack.EMPTY;
        }
        try (var tx = Transaction.openRoot()) {
            var result = ResourceHandlerUtil.extractFirst(handler, fluid -> true, amount, tx);
            if (result == null) {
                return FluidStack.EMPTY;
            }
            if (this == EXECUTE) {
                tx.commit();
            }
            return result.resource().toStack(result.amount());
        }
    }
}
