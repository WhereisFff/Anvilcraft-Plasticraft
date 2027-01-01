package dev.anvilcraft.plasticraft.entity.chute;

import dev.anvilcraft.plasticraft.molding.product.ChuteContents;
import dev.anvilcraft.plasticraft.molding.product.ChuteMode;
import dev.dubhe.anvilcraft.api.itemhandler.FilteredItemStackHandler;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.ToIntFunction;

/** 实体、方块和随身界面共用本体溜槽的过滤和槽位限制。 */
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
        for (int slot = 0; slot < this.getSlots(); slot++) {
            this.getDisabled().set(slot, (contents.disabled() & (1 << slot)) != 0);
            this.setSlotLimit(slot, contents.limits().get(slot));
        }
        this.modes = contents.modes();
    }

    public ChuteContents snapshot() {
        int disabled = 0;
        for (int slot = 0; slot < this.getSlots(); slot++) {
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

    // IItemHandler 不支持事务，拒收的物品要从最后取出的槽开始归还，保留原槽位分布。
    int transfer(ItemStack resource, int amount, ToIntFunction<ItemStack> deliver) {
        int[] taken = new int[this.getSlots()];
        int removed = 0;
        for (int i = 0; i < taken.length && removed < amount; i++) {
            var stack = this.getStackInSlot(i);
            if (ItemStack.isSameItemSameComponents(resource, stack)) {
                taken[i] = Math.min(amount - removed, stack.getCount());
                this.stacks.set(i, stack.copyWithCount(stack.getCount() - taken[i]));
                removed += taken[i];
            }
        }
        if (removed == 0) {
            return 0;
        }
        int sent = 0;
        try {
            sent = deliver.applyAsInt(resource.copyWithCount(removed));
            return sent;
        } finally {
            int left = removed - sent;
            for (int i = taken.length - 1; i >= 0 && left > 0; i--) {
                int restore = Math.min(left, taken[i]);
                if (restore > 0) {
                    this.stacks.set(i, resource.copyWithCount(this.getStackInSlot(i).getCount() + restore));
                    left -= restore;
                }
            }
            if (sent > 0) {
                this.publish();
            }
        }
    }

    boolean full() {
        for (int slot = 0; slot < this.getSlots(); slot++) {
            var resource = this.getStackInSlot(slot);
            if (!this.isSlotDisabled(slot) && (resource.isEmpty() || resource.getCount() < this.getStackLimit(slot, resource))) {
                return false;
            }
        }
        return true;
    }

    public int signal() {
        int strength = 0;
        for (int slot = 0; slot < this.getSlots(); slot++) {
            if (!this.getStackInSlot(slot).isEmpty() || !this.isFilterEnabled() && this.isSlotDisabled(slot)) {
                strength++;
            }
        }
        return strength;
    }

    @Override
    protected void onContentsChanged(int index) {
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
