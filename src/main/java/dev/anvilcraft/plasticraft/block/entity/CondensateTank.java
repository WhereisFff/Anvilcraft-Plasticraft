package dev.anvilcraft.plasticraft.block.entity;

import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import java.util.ArrayList;
import java.util.List;

/** 各种冷凝液共用一份容量，按入塔顺序排出，也允许管道指定流体。 */
final class CondensateTank implements IFluidHandler {
    private final List<FluidStack> fluids = new ArrayList<>();
    private final Runnable changed;

    CondensateTank(Runnable changed) {
        this.changed = changed;
    }

    int amount() {
        return fluids.stream().mapToInt(FluidStack::getAmount).sum();
    }

    List<FluidStack> contents() {
        return fluids.stream().map(FluidStack::copy).toList();
    }

    void restore(List<FluidStack> stored) {
        fluids.clear();
        for (FluidStack stack : stored) {
            add(stack, true);
        }
    }

    @Override
    public int getTanks() {
        return Math.max(1, fluids.size());
    }

    @Override
    public FluidStack getFluidInTank(int index) {
        return index < fluids.size() ? fluids.get(index) : FluidStack.EMPTY;
    }

    @Override
    public int getTankCapacity(int index) {
        return CondenserTowerBlockEntity.CAPACITY - amount() + getFluidInTank(index).getAmount();
    }

    @Override
    public boolean isFluidValid(int index, FluidStack stack) {
        return getFluidInTank(index).isEmpty() || FluidStack.isSameFluidSameComponents(getFluidInTank(index), stack);
    }

    @Override
    public int fill(FluidStack resource, FluidAction action) {
        int accepted = add(resource, action.execute());
        if (action.execute() && accepted > 0) {
            changed.run();
        }
        return accepted;
    }

    private int add(FluidStack resource, boolean execute) {
        int accepted = Math.min(resource.getAmount(), CondenserTowerBlockEntity.CAPACITY - amount());
        if (resource.isEmpty() || accepted <= 0) {
            return 0;
        }
        if (!execute) {
            return accepted;
        }
        for (FluidStack stored : fluids) {
            if (FluidStack.isSameFluidSameComponents(stored, resource)) {
                stored.grow(accepted);
                return accepted;
            }
        }
        fluids.add(resource.copyWithAmount(accepted));
        return accepted;
    }

    @Override
    public FluidStack drain(FluidStack resource, FluidAction action) {
        for (int index = 0; index < fluids.size(); index++) {
            FluidStack stored = fluids.get(index);
            if (!FluidStack.isSameFluidSameComponents(stored, resource)) {
                continue;
            }
            FluidStack result = stored.copyWithAmount(Math.min(resource.getAmount(), stored.getAmount()));
            if (action.execute() && !result.isEmpty()) {
                stored.shrink(result.getAmount());
                if (stored.isEmpty()) {
                    fluids.remove(index);
                }
                changed.run();
            }
            return result;
        }
        return FluidStack.EMPTY;
    }

    @Override
    public FluidStack drain(int amount, FluidAction action) {
        return fluids.isEmpty() || amount <= 0 ? FluidStack.EMPTY : drain(fluids.getFirst().copyWithAmount(amount), action);
    }
}
