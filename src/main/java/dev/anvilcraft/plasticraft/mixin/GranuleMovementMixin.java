package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.anvilcraft.plasticraft.item.UniversalPlasticGranuleItem;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 盘动塑料粒只占用手部，移动与疾跑仍按空手处理。 */
@Mixin(LocalPlayer.class)
abstract class GranuleMovementMixin {
    @ModifyExpressionValue(
        method = {"aiStep", "canStartSprinting"},
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isUsingItem()Z")
    )
    private boolean plasticraft$slowsMovement(boolean usingItem) {
        return usingItem && !(((LocalPlayer) (Object) this).getUseItem().getItem() instanceof UniversalPlasticGranuleItem);
    }
}
