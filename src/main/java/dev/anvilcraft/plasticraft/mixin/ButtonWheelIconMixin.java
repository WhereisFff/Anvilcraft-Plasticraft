package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.anvilcraft.plasticraft.client.event.ButtonWheels;
import dev.dubhe.anvilcraft.block.entity.BigRedButtonBlockEntity;
import dev.dubhe.anvilcraft.client.support.HammerWheelIconRenderer;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = HammerWheelIconRenderer.class, remap = false)
abstract class ButtonWheelIconMixin implements ButtonWheels.ButtonIcon {
    @Unique
    private @Nullable BigRedButtonBlockEntity plasticraft$button;

    @Override
    public void plasticraft$setButton(BigRedButtonBlockEntity button) {
        this.plasticraft$button = button;
    }

    @ModifyExpressionValue(
        method = "render(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/world/phys/Vec2;I)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;getBlockEntity(Lnet/minecraft/core/BlockPos;)"
            + "Lnet/minecraft/world/level/block/entity/BlockEntity;")
    )
    private @Nullable BlockEntity plasticraft$previewButton(@Nullable BlockEntity original) {
        return this.plasticraft$button == null ? original : this.plasticraft$button;
    }
}
