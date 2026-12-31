package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.anvilcraft.plasticraft.client.button.ButtonOverhangPicking;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LocalPlayer.class)
abstract class ButtonPickingMixin {
    @ModifyReturnValue(method = "pick(Lnet/minecraft/world/entity/Entity;DDF)Lnet/minecraft/world/phys/HitResult;", at = @At("RETURN"))
    private static HitResult plasticraft$pickOverhangingButton(
        HitResult original, Entity camera, double blockRange, double entityRange, float partialTick
    ) {
        return ButtonOverhangPicking.pick(original, camera, blockRange, partialTick);
    }

}
