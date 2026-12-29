package dev.anvilcraft.plasticraft.mixin;

import dev.anvilcraft.plasticraft.client.renderer.GasEnvironmentRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
abstract class GasBloomMixin {
    @Inject(method = "executeOit", at = @At("HEAD"))
    private void plasticraft$drawGasBeforeOit(CallbackInfo ci) {
        GasEnvironmentRenderer.drawBeforeOit();
    }
}
