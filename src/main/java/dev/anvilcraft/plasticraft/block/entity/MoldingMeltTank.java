package dev.anvilcraft.plasticraft.block.entity;

import dev.anvilcraft.plasticraft.item.PlasticMeltColor;
import dev.anvilcraft.plasticraft.molding.machine.MeltLayers;
import net.minecraft.world.item.DyeColor;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import java.util.List;
import java.util.function.Predicate;

/** 同一材质的颜色层共用容量，按首次注入顺序排列。抽空后的限量独立于液层保存。 */
final class MoldingMeltTank implements IFluidHandler {
    private final Runnable changed;
    private final Predicate<FluidStack> filter;
    private int capacity;
    private MeltLayers layers = MeltLayers.EMPTY;
    private MeltLayers limits = MeltLayers.EMPTY;

    MoldingMeltTank(int capacity, Runnable changed, Predicate<FluidStack> filter) {
        this.capacity = capacity;
        this.changed = changed;
        this.filter = filter;
    }

    void setCapacity(int capacity) {
        this.capacity = capacity;
    }

    MeltLayers layers() {
        return this.layers;
    }

    void setLayers(MeltLayers layers) {
        if (!this.layers.equals(layers)) {
            this.layers = layers;
            this.changed.run();
        }
    }

    void load(MeltLayers layers, MeltLayers limits) {
        this.layers = layers;
        this.limits = limits;
    }

    MeltLayers limits() {
        return this.limits;
    }

    boolean setLimit(DyeColor color, boolean lock) {
        int index = this.limits.indexOf(color);
        if (lock) {
            FluidStack layer = this.layers.get(this.layers.indexOf(color));
            if (index >= 0 || layer.isEmpty()) {
                return false;
            }
            this.limits = this.limits.add(layer, layer.getAmount());
        } else if (index >= 0) {
            this.limits = this.limits.remove(index, this.limits.amountAt(index));
        } else {
            return false;
        }
        this.changed.run();
        return true;
    }

    FluidStack getFluid() {
        return this.layers.get(0);
    }

    int getFluidAmount() {
        return this.layers.amount();
    }

    private boolean accepts(FluidStack fluid) {
        return this.layers.accepts(fluid) && this.limits.accepts(fluid) && this.filter.test(fluid);
    }

    private int room(MeltLayers stored, FluidStack fluid) {
        DyeColor color = PlasticMeltColor.get(fluid);
        int limit = this.limits.amount(color);
        int space = this.capacity - stored.amount();
        return Math.max(0, limit == 0 ? space : Math.min(space, limit - stored.amount(color)));
    }

    /** 先还原泵出的底层，再合并余料，避免解锁后改变下次浇注的层序。 */
    boolean returnTo(MoldingMeltTank staging) {
        MeltLayers restored = MeltLayers.EMPTY;
        for (MeltLayers part : List.of(this.layers, staging.layers)) {
            for (int i = 0; i < part.size(); i++) {
                FluidStack fluid = part.get(i);
                int amount = fluid.getAmount();
                if (!restored.accepts(fluid) || !staging.limits.accepts(fluid) || staging.room(restored, fluid) < amount) {
                    return false;
                }
                restored = restored.add(fluid, amount);
            }
        }
        this.layers = MeltLayers.EMPTY;
        staging.layers = restored;
        this.changed.run();
        staging.changed.run();
        return true;
    }

    /** 两端同时提交后再发出同步通知，避免观察到未完成的转移。 */
    boolean moveTo(MoldingMeltTank target, MeltLayers requested) {
        MeltLayers source = this.layers;
        MeltLayers destination = target.layers;
        for (int i = 0; i < requested.size(); i++) {
            FluidStack fluid = requested.get(i);
            int index = source.indexOf(requested.color(i));
            int amount = fluid.getAmount();
            if (source.amountAt(index) < amount || !source.accepts(fluid)
                || !destination.accepts(fluid) || !target.limits.accepts(fluid) || !target.filter.test(fluid)
                || target.room(destination, fluid) < amount) {
                return false;
            }
            source = source.remove(index, amount);
            destination = destination.append(fluid, amount);
        }
        this.layers = source;
        target.layers = destination;
        this.changed.run();
        target.changed.run();
        return true;
    }

    @Override
    public int getTanks() {
        return MeltLayers.COLORS;
    }

    @Override
    public FluidStack getFluidInTank(int tank) {
        return this.layers.get(tank);
    }

    @Override
    public int getTankCapacity(int tank) {
        if (tank > this.layers.size()) {
            return 0;
        }
        FluidStack fluid = this.layers.get(tank);
        return fluid.isEmpty() ? this.capacity - this.layers.amount() : fluid.getAmount() + this.room(this.layers, fluid);
    }

    @Override
    public boolean isFluidValid(int tank, FluidStack stack) {
        int existing = this.layers.indexOf(PlasticMeltColor.get(stack));
        return tank == (existing < 0 ? this.layers.size() : existing) && this.accepts(stack);
    }

    @Override
    public int fill(FluidStack fluid, FluidAction action) {
        if (!this.accepts(fluid)) {
            return 0;
        }
        int amount = Math.min(fluid.getAmount(), this.room(this.layers, fluid));
        if (amount > 0 && action.execute()) {
            this.setLayers(this.layers.add(fluid, amount));
        }
        return amount;
    }

    @Override
    public FluidStack drain(FluidStack requested, FluidAction action) {
        if (requested.isEmpty()) {
            return FluidStack.EMPTY;
        }
        int index = this.layers.indexOf(PlasticMeltColor.get(requested));
        FluidStack result = this.layers.get(index);
        if (result.isEmpty() || !FluidStack.isSameFluidSameComponents(result, requested)) {
            return FluidStack.EMPTY;
        }
        int amount = Math.min(result.getAmount(), requested.getAmount());
        if (action.execute()) {
            this.setLayers(this.layers.remove(index, amount));
        }
        return result.copyWithAmount(amount);
    }

    @Override
    public FluidStack drain(int amount, FluidAction action) {
        return this.drain(this.getFluid().copyWithAmount(amount), action);
    }
}
