package dev.anvilcraft.plasticraft.mixin;

import dev.anvilcraft.plasticraft.client.renderer.GasEnvironmentRenderer;
import dev.dubhe.anvilcraft.api.rendering.CacheableBERenderingPipeline;
import dev.dubhe.anvilcraft.client.AnvilCraftClient;
import dev.dubhe.anvilcraft.client.init.ModRenderTargets;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = CacheableBERenderingPipeline.class, remap = false)
abstract class GasBloomMixin {
    // 关闭输电线时铁砧工艺会跳过清屏，上一帧的轮廓会残留在泛光纹理上。
    @Inject(method = "renderBloomed", at = @At("HEAD"))
    private void plasticraft$clearBloomWithoutLines(CallbackInfo ci) {
        var target = ModRenderTargets.getBloomTarget();
        if (!AnvilCraftClient.CONFIG.graphics.renderPowerTransmitterLines && target != null) {
            target.setClearColor(0, 0, 0, 0);
            target.clear(Minecraft.ON_OSX);
            target.copyDepthFrom(Minecraft.getInstance().getMainRenderTarget());
        }
    }

    @Inject(method = "renderBloomed", at = @At("TAIL"))
    private void plasticraft$drawGasBorder(CallbackInfo ci) {
        GasEnvironmentRenderer.drawBloom();
    }
}
