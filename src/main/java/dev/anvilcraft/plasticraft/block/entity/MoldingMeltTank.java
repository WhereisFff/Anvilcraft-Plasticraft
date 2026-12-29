package dev.anvilcraft.plasticraft.block.entity;

import dev.anvilcraft.plasticraft.item.PlasticMeltColor;
import dev.anvilcraft.plasticraft.molding.machine.MeltLayers;
import net.minecraft.world.item.DyeColor;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import java.util.List;
import java.util.function.Predicate;

/** 同一材质的颜色层共用容量，按首次注入顺序排列。抽空后的限量独立于液层保存。 */
final class MoldingMeltTank extends SnapshotJournal<MeltLayers> implements ResourceHandler<FluidResource> {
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

    int fill(FluidStack fluid, FluidAction action) {
        try (var tx = Transaction.openRoot()) {
            int inserted = this.insert(FluidResource.of(fluid), fluid.getAmount(), tx);
            if (action.execute()) {
                tx.commit();
            }
            return inserted;
        }
    }

    FluidStack drain(int amount, FluidAction action) {
        FluidStack fluid = this.getFluid();
        try (var tx = Transaction.openRoot()) {
            int extracted = this.extract(0, FluidResource.of(fluid), amount, tx);
            if (action.execute()) {
                tx.commit();
            }
            return fluid.copyWithAmount(extracted);
        }
    }

    @Override
    public int size() {
        return MeltLayers.COLORS;
    }

    @Override
    public FluidResource getResource(int index) {
        return FluidResource.of(this.layers.get(index));
    }

    @Override
    public long getAmountAsLong(int index) {
        return this.layers.amountAt(index);
    }

    @Override
    public long getCapacityAsLong(int index, FluidResource resource) {
        if (index < 0 || index > this.layers.size()) {
            return 0;
        }
        if (resource.isEmpty()) {
            return index == this.layers.size() ? this.capacity - this.layers.amount() : this.layers.amountAt(index);
        }
        FluidStack fluid = resource.toStack(1);
        if (index < this.layers.size() && !this.getResource(index).equals(resource)) {
            return 0;
        }
        if (index == this.layers.size() && this.layers.indexOf(PlasticMeltColor.get(fluid)) >= 0) {
            return 0;
        }
        return this.layers.amountAt(index) + (this.accepts(fluid) ? this.room(this.layers, fluid) : 0);
    }

    @Override
    public boolean isValid(int index, FluidResource resource) {
        if (resource.isEmpty() || index < 0 || index >= MeltLayers.COLORS) {
            return false;
        }
        FluidStack fluid = resource.toStack(1);
        int existing = this.layers.indexOf(PlasticMeltColor.get(fluid));
        return index == (existing < 0 ? this.layers.size() : existing) && this.accepts(fluid);
    }

    @Override
    public int insert(FluidResource resource, int amount, TransactionContext tx) {
        if (resource.isEmpty() || amount <= 0) {
            return 0;
        }
        int existing = this.layers.indexOf(PlasticMeltColor.get(resource.toStack(1)));
        return this.insert(existing < 0 ? this.layers.size() : existing, resource, amount, tx);
    }

    @Override
    public int extract(FluidResource resource, int amount, TransactionContext tx) {
        if (resource.isEmpty() || amount <= 0) {
            return 0;
        }
        int index = this.layers.indexOf(PlasticMeltColor.get(resource.toStack(1)));
        return index < 0 ? 0 : this.extract(index, resource, amount, tx);
    }

    @Override
    public int insert(int index, FluidResource resource, int amount, TransactionContext tx) {
        if (amount <= 0 || !this.isValid(index, resource)) {
            return 0;
        }
        FluidStack fluid = resource.toStack(1);
        int accepted = Math.min(amount, this.room(this.layers, fluid));
        if (accepted > 0) {
            this.updateSnapshots(tx);
            this.layers = this.layers.add(fluid, accepted);
        }
        return accepted;
    }

    @Override
    public int extract(int index, FluidResource resource, int amount, TransactionContext tx) {
        int extracted = Math.min(amount, this.layers.amountAt(index));
        if (extracted <= 0 || !this.getResource(index).equals(resource)) {
            return 0;
        }
        this.updateSnapshots(tx);
        this.layers = this.layers.remove(index, extracted);
        return extracted;
    }

    @Override
    protected MeltLayers createSnapshot() {
        return this.layers;
    }

    @Override
    protected void revertToSnapshot(MeltLayers snapshot) {
        this.layers = snapshot;
    }

    @Override
    protected void onRootCommit(MeltLayers previous) {
        this.changed.run();
    }
}
