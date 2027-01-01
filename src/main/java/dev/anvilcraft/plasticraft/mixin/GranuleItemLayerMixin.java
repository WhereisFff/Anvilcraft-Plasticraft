package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.anvilcraft.plasticraft.client.renderer.GranuleInHand;
import dev.anvilcraft.plasticraft.item.UniversalPlasticGranuleItem;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemInHandLayer.class)
abstract class GranuleItemLayerMixin {
    @WrapOperation(
        method = "renderArmWithItem",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;"
            + "renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;"
            + "Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lnet/minecraft/client/renderer/MultiBufferSource;I)V")
    )
    private void plasticraft$rollGranules(
        ItemInHandRenderer renderer, LivingEntity entity, ItemStack stack, ItemDisplayContext context,
        boolean left, PoseStack pose, MultiBufferSource buffers, int light, Operation<Void> original
    ) {
        if (stack.getItem() instanceof UniversalPlasticGranuleItem) {
            GranuleInHand.renderThirdPerson(entity, stack, left ? HumanoidArm.LEFT : HumanoidArm.RIGHT, pose, buffers, light);
        } else {
            original.call(renderer, entity, stack, context, left, pose, buffers, light);
        }
    }
}
