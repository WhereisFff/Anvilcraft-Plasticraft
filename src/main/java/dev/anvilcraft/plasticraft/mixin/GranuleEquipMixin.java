package dev.anvilcraft.plasticraft.mixin;

import dev.anvilcraft.plasticraft.item.UniversalPlasticGranuleItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.world.InteractionHand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
abstract class GranuleEquipMixin {
    // 使用成功会把手臂高度清零。珠子仍留在掌心，只在真正换物时播放装备动画。
    @Inject(method = "itemUsed", at = @At("HEAD"), cancellable = true)
    private void plasticraft$keepPalmRaised(InteractionHand hand, CallbackInfo ci) {
        var player = Minecraft.getInstance().player;
        if (player != null && player.getUsedItemHand() == hand && player.getUseItem().getItem() instanceof UniversalPlasticGranuleItem) {
            ci.cancel();
        }
    }
}
