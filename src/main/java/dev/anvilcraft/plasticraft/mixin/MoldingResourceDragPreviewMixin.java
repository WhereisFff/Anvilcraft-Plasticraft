package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.plasticraft.inventory.PlasticMoldingChamberMenu.ResourceSlot;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AbstractContainerScreen.class)
abstract class MoldingResourceDragPreviewMixin {
    @ModifyExpressionValue(
        method = {"updateQuickCrafting", "recalculateQuickCraftRemaining"},
        at = @At(value = "INVOKE", target = "Ljava/lang/Math;min(II)I", ordinal = 0)
    )
    private int plasticraft$resourceDragPreview(int original, @Local Slot slot) {
        return slot instanceof ResourceSlot ? slot.getMaxStackSize() : original;
    }
}
