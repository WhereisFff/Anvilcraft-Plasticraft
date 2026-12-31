package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.plasticraft.inventory.PlasticMoldingChamberMenu.ResourceSlot;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AbstractContainerMenu.class)
abstract class MoldingResourceDragMixin {
    @ModifyExpressionValue(
        method = "canItemQuickReplace",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;getMaxStackSize()I")
    )
    private static int plasticraft$resourceDragTarget(int original, @Local(argsOnly = true) @Nullable Slot slot) {
        return slot instanceof ResourceSlot ? slot.getMaxStackSize() : original;
    }

    @ModifyExpressionValue(
        method = "doClick",
        at = @At(value = "INVOKE", target = "Ljava/lang/Math;min(II)I", ordinal = 0)
    )
    private int plasticraft$resourceDragLimit(int original, @Local Slot slot) {
        return slot instanceof ResourceSlot ? slot.getMaxStackSize() : original;
    }
}
