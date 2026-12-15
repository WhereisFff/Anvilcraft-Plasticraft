package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.platform.Transparency;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import net.minecraft.client.resources.model.cuboid.ItemModelGenerator;
import net.minecraft.client.resources.model.sprite.Material;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** 生成的物品层只检查贴图像素，塑料粒的半透明来自染色值，烘焙时也要保留材质的混合标记。 */
@Mixin(ItemModelGenerator.ItemLayerKey.class)
abstract class PlasticGranuleLayerMixin {
    @Shadow
    public abstract Material.Baked material();

    @ModifyExpressionValue(
        method = "compute",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;"
            + "transparency()Lcom/mojang/blaze3d/platform/Transparency;")
    )
    private Transparency plasticraft$layerTransparency(Transparency pixels) {
        var layer = this.material();
        if (layer.forceTranslucent() && layer.sprite().contents().name().getNamespace().equals(AnvilcraftPlasticraft.MOD_ID)) {
            return pixels.or(Transparency.TRANSLUCENT);
        }
        return pixels;
    }
}
