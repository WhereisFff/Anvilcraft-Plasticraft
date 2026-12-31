package dev.anvilcraft.plasticraft.block.entity;

import net.minecraft.world.level.storage.ValueInput;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler;

import java.util.List;

/** 冷凝液共享总容量，事务中的插入和抽取都按当前各槽的余量结算。 */
final class CondensateTank extends FluidStacksResourceHandler {
    private final Runnable changed;

    CondensateTank(Runnable changed) {
        super(8, CondenserTowerBlockEntity.CAPACITY);
        this.changed = changed;
    }

    int amount() {
        int total = 0;
        for (FluidStack stack : stacks) {
            total += stack.getAmount();
        }
        return total;
    }

    List<FluidStack> contents() {
        return stacks.stream().filter(stack -> !stack.isEmpty()).map(FluidStack::copy).toList();
    }

    @Override
    public void deserialize(ValueInput input) {
        restore(input.read(VALUE_IO_KEY, codec).map(List::copyOf).orElse(List.of()));
    }

    void restore(List<FluidStack> stored) {
        stacks.clear();
        int remaining = capacity;
        int index = 0;
        for (FluidStack stack : stored) {
            if (remaining == 0 || index == size()) {
                break;
            }
            if (!stack.isEmpty()) {
                int amount = Math.min(remaining, stack.getAmount());
                stacks.set(index++, stack.copyWithAmount(amount));
                remaining -= amount;
            }
        }
    }

    @Override
    protected int getCapacity(int index, FluidResource resource) {
        return capacity - amount() + stacks.get(index).getAmount();
    }

    @Override
    public boolean isValid(int index, FluidResource resource) {
        // 抽空前面的槽后，同一种流体仍应补到已有槽中。
        for (int i = 0; i < size(); i++) {
            if (i != index && !stacks.get(i).isEmpty() && matches(stacks.get(i), resource)) {
                return false;
            }
        }
        return true;
    }

    @Override
    protected void onContentsChanged(int index, FluidStack previous) {
        changed.run();
    }
}
