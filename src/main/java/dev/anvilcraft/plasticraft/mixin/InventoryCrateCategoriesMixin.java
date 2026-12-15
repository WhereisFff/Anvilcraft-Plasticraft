package dev.anvilcraft.plasticraft.mixin;

import dev.anvilcraft.plasticraft.client.gui.screen.InventoryCrateScreen;
import dev.dubhe.anvilcraft.client.gui.screen.CategorySettingsScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CategorySettingsScreen.class)
abstract class InventoryCrateCategoriesMixin {
    @Inject(method = "openStorageScreen", at = @At("HEAD"), cancellable = true)
    private void plasticraft$returnToCrate(CallbackInfo callback) {
        if ((Object) this instanceof InventoryCrateScreen.Categories categories) {
            categories.finish();
            callback.cancel();
        }
    }
}
