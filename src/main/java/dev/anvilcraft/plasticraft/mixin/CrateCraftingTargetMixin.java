package dev.anvilcraft.plasticraft.mixin;

import dev.anvilcraft.plasticraft.molding.product.storage.CrateMaterials;
import dev.anvilcraft.plasticraft.molding.product.storage.MoldedPlasticCrateStorage;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "dev.dubhe.anvilcraft.rpc.StorageServerStub$CraftingTarget", remap = false)
abstract class CrateCraftingTargetMixin implements CrateMaterials.Target {
    @Unique
    private @Nullable MoldedPlasticCrateStorage plasticraft$crate;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void plasticraft$bind(@Coerce Object view, ServerPlayer player, @Nullable ItemStack terminal, CallbackInfo callback) {
        this.plasticraft$crate = ((CrateMaterials) view).plasticraft$current();
    }

    @Override
    public @Nullable MoldedPlasticCrateStorage plasticraft$current() {
        return this.plasticraft$crate;
    }
}
