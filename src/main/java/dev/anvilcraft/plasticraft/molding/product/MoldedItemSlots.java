package dev.anvilcraft.plasticraft.molding.product;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.ItemUtil;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/** 成型槽位同时向自动化暴露资源事务，向交互与显示提供物品堆读取。 */
public interface MoldedItemSlots extends ResourceHandler<ItemResource> {
    int getSlots();

    ItemStack getStackInSlot(int slot);

    int getSlotLimit(int slot);

    boolean isItemValid(int slot, ItemStack stack);

    @Override
    default int size() {
        return this.getSlots();
    }

    @Override
    default ItemResource getResource(int slot) {
        return ItemResource.of(this.getStackInSlot(slot));
    }

    @Override
    default long getAmountAsLong(int slot) {
        return this.getStackInSlot(slot).getCount();
    }

    @Override
    default boolean isValid(int slot, ItemResource resource) {
        return this.isItemValid(slot, resource.toStack());
    }

    default ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        return ItemUtil.insertItemReturnRemaining(this, slot, stack, simulate, null);
    }

    default ItemStack extractItem(int slot, int amount, boolean simulate) {
        return extractStack(this, slot, amount, simulate);
    }

    /** 大型槽位可储存多组物品，单次取出的物品堆仍须遵守物品自身的堆叠上限。 */
    static ItemStack extractStack(ResourceHandler<ItemResource> handler, int slot, int amount, boolean simulate) {
        ItemResource resource = handler.getResource(slot);
        if (resource.isEmpty() || amount <= 0) {
            return ItemStack.EMPTY;
        }
        try (var tx = Transaction.openRoot()) {
            int extracted = handler.extract(slot, resource, Math.min(amount, resource.getMaxStackSize()), tx);
            if (!simulate) {
                tx.commit();
            }
            return resource.toStack(extracted);
        }
    }
}
