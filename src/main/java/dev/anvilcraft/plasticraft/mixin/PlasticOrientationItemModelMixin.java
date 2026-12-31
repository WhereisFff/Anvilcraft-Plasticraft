package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.anvilcraft.plasticraft.client.renderer.PlasticOrientationIcon;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemModelResolver.class)
abstract class PlasticOrientationItemModelMixin {
    @WrapOperation(
        method = "updateForTopItem",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/item/ItemModelResolver;"
            + "appendItemLayers(Lnet/minecraft/client/renderer/item/ItemStackRenderState;Lnet/minecraft/world/item/ItemStack;"
            + "Lnet/minecraft/world/item/ItemDisplayContext;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/ItemOwner;I)V")
    )
    private void plasticraft$renderLockedOrientation(ItemModelResolver resolver, ItemStackRenderState state, ItemStack stack,
                                                     ItemDisplayContext context, @Nullable Level level, @Nullable ItemOwner owner,
                                                     int seed, Operation<Void> original) {
        if (context != ItemDisplayContext.GUI || !PlasticOrientationIcon.setupItemModel(state, stack)) {
            original.call(resolver, state, stack, context, level, owner, seed);
        }
    }
}
