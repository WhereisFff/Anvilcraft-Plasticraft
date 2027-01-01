package dev.anvilcraft.plasticraft.entity.chute;

import dev.anvilcraft.plasticraft.molding.product.ChuteContents;
import dev.anvilcraft.plasticraft.molding.product.ChuteMode;
import dev.dubhe.anvilcraft.api.itemhandler.FilteredItemStackHandler;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** 实体、方块和随身界面共用本体溜槽的过滤与物品事务。 */
public final class ChuteInventory extends FilteredItemStackHandler {
    private final Consumer<ChuteContents> changed;
    private List<ChuteMode> modes;
    private boolean batching;
    private boolean dirty;

    public ChuteInventory(ChuteContents contents, Consumer<ChuteContents> changed) {
        super(ChuteContents.SLOTS);
        this.changed = changed;
        this.modes = contents.modes();
        this.restore(contents);
    }

    public void restore(ChuteContents contents) {
        this.setFilterEnabled(contents.filtering());
        contents.items().copyInto(this.getStacks());
        contents.filters().copyInto(this.getFilteredItems());
        for (int slot = 0; slot < this.size(); slot++) {
            this.getDisabled().set(slot, (contents.disabled() & (1 << slot)) != 0);
            this.setSlotLimit(slot, contents.limits().get(slot));
        }
        this.modes = contents.modes();
    }

    public ChuteContents snapshot() {
        int disabled = 0;
        for (int slot = 0; slot < this.size(); slot++) {
            if (this.getDisabled().get(slot)) {
                disabled |= 1 << slot;
            }
        }
        return new ChuteContents(ItemContainerContents.fromItems(this.getStacks()),
            ItemContainerContents.fromItems(this.getFilteredItems()),
            this.isFilterEnabled(), disabled, this.getSlotLimits(), this.modes);
    }

    public List<ChuteMode> modes() {
        return this.modes;
    }

    public void cyclePort(List<ChuteMode> current, int index) {
        var replacement = new ArrayList<>(current);
        replacement.set(index, current.get(index).next());
        this.setModes(replacement);
    }

    public void setModes(List<ChuteMode> replacement) {
        this.modes = List.copyOf(replacement);
        this.publish();
    }

    boolean full() {
        for (int slot = 0; slot < this.size(); slot++) {
            var resource = this.getResource(slot);
            if (!this.isSlotDisabled(slot) && (resource.isEmpty() || this.getAmountAsLong(slot) < this.getCapacityAsLong(slot, resource))) {
                return false;
            }
        }
        return true;
    }

    public int signal() {
        int strength = 0;
        for (int slot = 0; slot < this.size(); slot++) {
            if (!this.getResource(slot).isEmpty() || !this.isFilterEnabled() && this.isSlotDisabled(slot)) {
                strength++;
            }
        }
        return strength;
    }

    @Override
    protected void onContentsChanged(int index, ItemStack previousContents) {
        this.publish();
    }

    public void publish() {
        if (this.batching) {
            this.dirty = true;
        } else {
            this.changed.accept(this.snapshot());
        }
    }

    void batch(Runnable transfer) {
        this.batching = true;
        try {
            transfer.run();
        } finally {
            this.batching = false;
            if (this.dirty) {
                this.dirty = false;
                this.publish();
            }
        }
    }
}
