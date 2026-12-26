package dev.anvilcraft.plasticraft.mixin;

import dev.anvilcraft.plasticraft.molding.product.storage.CrateMaterials;
import dev.anvilcraft.plasticraft.molding.product.storage.MoldedPlasticCrateStorage;
import dev.dubhe.anvilcraft.saved.storage.BaseStorage;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(targets = "dev.dubhe.anvilcraft.rpc.StorageServerStub$CraftingTarget", remap = false)
abstract class CrateCraftingTargetMixin implements CrateMaterials.Target {
    @Shadow
    @Final
    private @Nullable BaseStorage<?> storage;

    @Override
    public @Nullable MoldedPlasticCrateStorage plasticraft$current() {
        return this.storage instanceof MoldedPlasticCrateStorage crate ? crate : null;
    }
}
