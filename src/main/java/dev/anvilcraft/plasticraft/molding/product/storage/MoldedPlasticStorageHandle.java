package dev.anvilcraft.plasticraft.molding.product.storage;

import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticContentSummary;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticContents;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import dev.anvilcraft.plasticraft.molding.type.MoldingProductTypes;
import dev.dubhe.anvilcraft.saved.storage.Storages;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** 板条箱、储罐、摘要和回收物品共用的仓储句柄。 */
public final class MoldedPlasticStorageHandle {
    private final Supplier<Optional<MoldedPlasticData>> data;
    private final Consumer<MoldedPlasticData> update;
    private final boolean itemCarrier;

    public MoldedPlasticStorageHandle(ItemStack stack) {
        this.data = () -> MoldedPlasticData.get(stack);
        this.update = data -> MoldedPlasticData.set(stack, data);
        this.itemCarrier = true;
    }

    public MoldedPlasticStorageHandle(
        Supplier<Optional<MoldedPlasticData>> data,
        Consumer<MoldedPlasticData> update
    ) {
        this.data = data;
        this.update = update;
        this.itemCarrier = false;
    }

    public Optional<MoldedPlasticData> data() {
        return this.data.get();
    }

    public List<MoldedPlasticContents.StoredItem> items() {
        if (this.isCrate()) {
            return this.crateStorage(false).map(MoldedPlasticCrateStorage::items).orElse(List.of());
        }
        return this.storage()
            .map(MoldedPlasticStorage::items)
            .orElseGet(() -> this.data.get().map(value -> value.contents().items()).orElse(List.of()));
    }

    public List<FluidStack> fluids() {
        MoldedPlasticData value = this.data.get().orElse(null);
        if (value == null) {
            return List.of();
        }
        List<FluidStack> snapshot = value.contents().fluids();
        if (!snapshot.isEmpty() || value.summary().totalFluid() == 0) {
            return snapshot;
        }
        return this.storage().map(MoldedPlasticStorage::fluids).orElse(List.of());
    }

    public ItemStack itemInSlot(int slot) {
        if (this.isCrate()) {
            return this.crateStorage(false).map(storage -> storage.getItems().getStackInSlot(slot)).orElse(ItemStack.EMPTY);
        }
        return this.storage()
            .map(storage -> storage.itemInSlot(slot))
            .orElseGet(() -> this.data.get()
                .flatMap(value -> value.contents().items().stream()
                    .filter(item -> item.slot() == slot)
                    .findFirst()
                    .map(MoldedPlasticContents.StoredItem::stack))
                .orElse(ItemStack.EMPTY));
    }

    public void setItem(int slot, ItemStack stack) {
        if (this.isCrate()) {
            throw new IllegalStateException("Crate contents must be changed through warehouse insertion and extraction");
        }
        Optional<MoldedPlasticData> current = this.data.get();
        if (current.isEmpty()) return;
        List<MoldedPlasticContents.StoredItem> items = new ArrayList<>(this.items());
        items.removeIf(item -> item.slot() == slot);
        if (!stack.isEmpty()) items.add(new MoldedPlasticContents.StoredItem(slot, stack));
        this.commit(current.orElseThrow(), items, this.fluids());
    }

    public void setFluids(List<FluidStack> fluids) {
        Optional<MoldedPlasticData> current = this.data.get();
        if (current.isEmpty()) return;
        if (this.itemCarrier) {
            // FluidUtil 在模拟时也会写入物品副本，只有副本自身可以接收这次流体变更。
            MoldedPlasticData data = current.orElseThrow();
            var items = this.items();
            this.update.accept(data.withStorageId(items.isEmpty() ? Optional.empty() : data.storageId())
                .withContents(new MoldedPlasticContents(List.of(), fluids, data.contents().trayComponents()))
                .withSummary(items.isEmpty() && fluids.isEmpty() ? MoldedPlasticContentSummary.EMPTY
                    : MoldedPlasticContentSummary.create(data.finalType(), data.capacity(), items, fluids)));
            return;
        }
        this.commit(current.orElseThrow(), this.items(), fluids);
    }

    /** 仅在实体真正交出储罐时移除仓储，查询掉落、创造拾取和物流预检都不改变原件。 */
    public static MoldedPlasticData detachTank(MoldedPlasticData tank) {
        if (tank.storageId().isEmpty() || !MoldingProductTypes.isTank(tank.finalType())) {
            return tank;
        }
        var store = PlasticraftStorages.tryGet().orElseThrow();
        UUID id = tank.storageId().orElseThrow();
        var fluids = store.get(id).map(MoldedPlasticStorage::fluids).orElseGet(() -> tank.contents().fluids());
        var detached = tank.withStorageId(Optional.empty()).withContents(new MoldedPlasticContents(List.of(), fluids));
        store.remove(id);
        return detached;
    }

    public MoldedPlasticContentSummary summary() {
        if (this.isCrate()) {
            return this.crateStorage(false).map(MoldedPlasticCrateStorage::summary)
                .orElseGet(() -> this.data.get().map(MoldedPlasticData::summary).orElse(MoldedPlasticContentSummary.EMPTY));
        }
        return this.data.get()
            .map(value -> MoldedPlasticContentSummary.create(
                value.finalType(),
                value.capacity(),
                this.items(),
                this.fluids()
            ))
            .orElse(MoldedPlasticContentSummary.EMPTY);
    }

    public boolean isCrate() {
        return this.data.get().filter(value -> MoldingProductTypes.isCrate(value.finalType())).isPresent();
    }

    public Optional<MoldedPlasticCrateStorage> crateStorage(boolean create) {
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server == null || !server.isSameThread()) {
            return Optional.empty();
        }
        Optional<MoldedPlasticData> current = this.data.get().filter(value -> MoldingProductTypes.isCrate(value.finalType()));
        if (current.isEmpty()) {
            return Optional.empty();
        }
        MoldedPlasticData value = current.orElseThrow();
        if (!create) {
            Optional<MoldedPlasticCrateStorage> existing = value.storageId()
                .flatMap(id -> Storages.get().get(id, MoldedPlasticCrateStorage.class));
            if (existing.isPresent()) {
                return existing;
            }
            MoldedPlasticCrateStorage preview = new MoldedPlasticCrateStorage(value.storageId().orElse(new UUID(0, 0)));
            preview.initializeCapacity(value.capacity());
            return Optional.of(preview);
        }
        UUID id = value.storageId().orElseGet(UUID::randomUUID);
        MoldedPlasticCrateStorage storage = Storages.get().getOrCreate(id, MoldedPlasticCrateStorage.class);
        storage.initializeCapacity(value.capacity());
        if (value.storageId().isEmpty()) {
            this.update.accept(value.withStorageId(Optional.of(id)).withSummary(storage.summary()));
        }
        return Optional.of(storage);
    }

    public void refreshCrate() {
        Optional<MoldedPlasticData> current = this.data.get();
        if (current.isEmpty() || current.orElseThrow().storageId().isEmpty() || !this.isCrate()) {
            return;
        }
        this.crateStorage(false).ifPresent(storage -> {
            MoldedPlasticData value = this.data.get().orElseThrow();
            MoldedPlasticData updated = value.withSummary(storage.summary());
            if (updated != value) {
                this.update.accept(updated);
            }
        });
    }

    private Optional<MoldedPlasticStorage> storage() {
        Optional<UUID> id = this.data.get().flatMap(MoldedPlasticData::storageId);
        if (id.isEmpty()) return Optional.empty();
        return PlasticraftStorages.tryGet().flatMap(store -> store.get(id.orElseThrow()));
    }

    private void commit(
        MoldedPlasticData current,
        List<MoldedPlasticContents.StoredItem> items,
        List<FluidStack> fluids
    ) {
        Optional<PlasticraftStorages> store = PlasticraftStorages.tryGet();
        if (store.isEmpty()) {
            this.update.accept(current.withContents(new MoldedPlasticContents(
                items,
                fluids,
                current.contents().trayComponents()
            )).withSummary(MoldedPlasticContentSummary.create(
                current.finalType(),
                current.capacity(),
                items,
                fluids
            )));
            return;
        }
        List<FluidStack> storedFluids = itemCarrier ? List.of() : fluids;
        boolean empty = items.isEmpty() && storedFluids.isEmpty();
        UUID id = current.storageId().orElseGet(UUID::randomUUID);
        boolean includeFluids = itemCarrier || !current.limitOverride();
        MoldedPlasticData updated = current
            .withStorageId(empty ? Optional.empty() : Optional.of(id))
            .withSummary(items.isEmpty() && fluids.isEmpty() ? MoldedPlasticContentSummary.EMPTY
                : MoldedPlasticContentSummary.create(current.finalType(), current.capacity(), items, fluids))
            .withContents(new MoldedPlasticContents(
                List.of(), includeFluids ? fluids : List.of(), current.contents().trayComponents()
            ));
        if (empty) {
            store.orElseThrow().remove(id);
        } else {
            MoldedPlasticStorage storage = store.orElseThrow().getOrCreate(id);
            storage.setItems(items);
            storage.setFluids(storedFluids);
            store.orElseThrow().markDirty();
        }
        this.update.accept(updated);
    }
}
