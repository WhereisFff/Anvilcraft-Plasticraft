package dev.anvilcraft.plasticraft.molding.product.storage;

import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticContents;
import dev.dubhe.anvilcraft.api.itemhandler.unlimited.UnlimitedItemStacksResourceHandler;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.UUID;

/** 塑料储罐与炼药锅的权威内容，保留锅内配方所需的固定槽位。 */
public final class MoldedPlasticStorage {
    private final UUID id;
    private final TreeMap<Integer, MoldedPlasticContents.StoredItem> items = new TreeMap<>();
    private final List<FluidStack> fluids = new ArrayList<>();

    public MoldedPlasticStorage(UUID id) {
        this.id = id;
    }

    public UUID id() {
        return this.id;
    }

    public List<MoldedPlasticContents.StoredItem> items() {
        return List.copyOf(this.items.values());
    }

    public List<FluidStack> fluids() {
        return this.fluids.stream().map(FluidStack::copy).toList();
    }

    public ItemStack itemInSlot(int slot) {
        var entry = this.items.get(slot);
        return entry == null ? ItemStack.EMPTY : entry.stack();
    }

    public void setItems(List<MoldedPlasticContents.StoredItem> replacement) {
        this.items.clear();
        for (MoldedPlasticContents.StoredItem item : replacement) {
            this.items.put(item.slot(), item);
        }
    }

    public void setItem(int slot, ItemStack stack) {
        if (stack.isEmpty()) {
            this.items.remove(slot);
        } else {
            this.items.put(slot, new MoldedPlasticContents.StoredItem(slot, stack));
        }
    }

    public void setFluids(List<FluidStack> replacement) {
        this.fluids.clear();
        for (FluidStack fluid : replacement) {
            if (!fluid.isEmpty()) this.fluids.add(fluid.copy());
        }
    }

    public boolean isEmpty() {
        return this.items.isEmpty() && this.fluids.isEmpty();
    }

    public CompoundTag save(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        int size = this.items.isEmpty() ? 0 : this.items.lastKey() + 1;
        UnlimitedItemStacksResourceHandler handler = new UnlimitedItemStacksResourceHandler(size);
        for (var entry : this.items.values()) {
            handler.insertItem(entry.slot(), entry.stack(), false);
        }
        tag.put("items", handler.serializeNBT(registries));
        ListTag fluidTags = new ListTag();
        for (FluidStack fluid : this.fluids) {
            fluidTags.add(fluid.save(registries));
        }
        tag.put("fluids", fluidTags);
        return tag;
    }

    public void load(CompoundTag tag, HolderLookup.Provider registries) {
        this.items.clear();
        this.fluids.clear();
        if (tag.contains("items", Tag.TAG_COMPOUND)) {
            UnlimitedItemStacksResourceHandler handler = new UnlimitedItemStacksResourceHandler(0);
            handler.deserializeNBT(registries, tag.getCompound("items"));
            for (int slot = 0; slot < handler.size(); slot++) {
                ItemStack stack = handler.getStackInSlot(slot);
                this.setItem(slot, stack);
            }
        }
        if (tag.contains("fluids", Tag.TAG_LIST)) {
            ListTag fluidTags = tag.getList("fluids", Tag.TAG_COMPOUND);
            for (int index = 0; index < fluidTags.size(); index++) {
                FluidStack fluid = FluidStack.parse(registries, fluidTags.getCompound(index)).orElse(FluidStack.EMPTY);
                if (!fluid.isEmpty()) this.fluids.add(fluid);
            }
        }
    }
}
