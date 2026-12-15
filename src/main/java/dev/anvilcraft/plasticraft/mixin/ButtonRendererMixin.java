package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.anvilcraft.plasticraft.client.button.BigRedButtonBlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 本体已注册按钮模型提供器，资源重载时只替换它创建的渲染实例，保留其他方块的注册。 */
@Mixin(BlockEntityRenderers.class)
abstract class ButtonRendererMixin {
    @ModifyExpressionValue(
        method = "createEntityRenderers",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/blockentity/BlockEntityRendererProvider;create("
                + "Lnet/minecraft/client/renderer/blockentity/BlockEntityRendererProvider$Context;)"
                + "Lnet/minecraft/client/renderer/blockentity/BlockEntityRenderer;"
        )
    )
    private static BlockEntityRenderer<?, ?> plasticraft$buttonRenderer(BlockEntityRenderer<?, ?> renderer) {
        if (renderer instanceof dev.dubhe.anvilcraft.client.renderer.blockentity.BigRedButtonBlockEntityRenderer) {
            return new BigRedButtonBlockEntityRenderer();
        }
        return renderer;
    }
}
