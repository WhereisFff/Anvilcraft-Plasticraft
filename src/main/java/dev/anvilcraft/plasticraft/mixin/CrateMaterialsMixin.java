package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.anvilcraft.plasticraft.molding.product.storage.CrateMaterials;
import dev.anvilcraft.plasticraft.molding.product.storage.MoldedPlasticCrateStorage;
import dev.dubhe.anvilcraft.saved.storage.BaseStorage;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;

@Mixin(targets = "dev.dubhe.anvilcraft.rpc.StorageServerStub$StorageView", remap = false)
abstract class CrateMaterialsMixin implements CrateMaterials {
    @Shadow
    @Final
    private List<BaseStorage<?>> storages;
    @Shadow
    private @Nullable List<?> entries;
    @Unique
    private @Nullable List<BaseStorage<?>> plasticraft$sources;

    @Override
    public @Nullable MoldedPlasticCrateStorage plasticraft$current() {
        return !this.storages.isEmpty() && this.storages.getLast() instanceof MoldedPlasticCrateStorage crate ? crate : null;
    }

    @Override
    public void plasticraft$materials(List<BaseStorage<?>> sources, boolean crafting) {
        if (sources.isEmpty() || sources.equals(this.storages)) {
            if (this.plasticraft$sources != null) {
                this.plasticraft$sources = null;
                this.entries = null;
            }
            return;
        }
        var merged = new LinkedHashMap<UUID, BaseStorage<?>>();
        var current = this.plasticraft$current();
        if (current != null) {
            merged.put(current.getId(), current);
        }
        for (var storage : sources) {
            merged.putIfAbsent(storage.getId(), storage);
        }
        for (var storage : this.storages) {
            merged.putIfAbsent(storage.getId(), storage);
        }
        var materials = List.copyOf(merged.values());
        if (crafting || !materials.equals(this.plasticraft$sources)) {
            this.plasticraft$sources = materials;
            this.entries = null;
        }
    }

    @ModifyExpressionValue(
        method = {"entries", "extractByResource"},
        at = @At(value = "FIELD", target = "Ldev/dubhe/anvilcraft/rpc/StorageServerStub$StorageView;storages:Ljava/util/List;")
    )
    private List<BaseStorage<?>> plasticraft$readMaterials(List<BaseStorage<?>> original) {
        return this.plasticraft$sources == null ? original : this.plasticraft$sources;
    }

    @Override
    public UUID plasticraft$primaryId() {
        return this.storages.getLast().getId();
    }
}
