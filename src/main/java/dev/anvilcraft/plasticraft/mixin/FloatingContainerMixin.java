package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.plasticraft.client.gui.floating.FloatingScreens;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Set;

@Mixin(AbstractContainerScreen.class)
abstract class FloatingContainerMixin {
    @Shadow
    protected boolean isQuickCrafting;
    @Shadow
    @Final
    protected Set<Slot> quickCraftSlots;

    // 原版即使没有命中控件或槽位也返回 true，嵌入时保留这片区域用于拖动。
    @Inject(
        method = "mouseClicked",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;hasClickedOutside(DDIII)Z"),
        cancellable = true
    )
    private void plasticraft$dragBackground(CallbackInfoReturnable<Boolean> callback, @Local @Nullable Slot slot) {
        if (slot == null && FloatingScreens.contains((AbstractContainerScreen<?>) (Object) this)) {
            callback.setReturnValue(false);
        }
    }

    // 指针从背包拖入浮窗后，释放事件不会进入背包的 mouseReleased。
    @Inject(method = "clearDraggingState", at = @At("TAIL"))
    private void plasticraft$cancelSplit(CallbackInfo callback) {
        if (FloatingScreens.isHost((AbstractContainerScreen<?>) (Object) this)) {
            this.isQuickCrafting = false;
            this.quickCraftSlots.clear();
        }
    }

    @Inject(method = "renderFloatingItem", at = @At("HEAD"), cancellable = true)
    private void plasticraft$drawHostCursorOnly(CallbackInfo callback) {
        if (FloatingScreens.contains((AbstractContainerScreen<?>) (Object) this)) {
            callback.cancel();
        }
    }

    @Inject(method = "onClose", at = @At("HEAD"), cancellable = true)
    private void plasticraft$keepHostMenu(CallbackInfo callback) {
        var screen = (AbstractContainerScreen<?>) (Object) this;
        if (FloatingScreens.contains(screen)) {
            FloatingScreens.close(screen);
            callback.cancel();
        }
    }
}
