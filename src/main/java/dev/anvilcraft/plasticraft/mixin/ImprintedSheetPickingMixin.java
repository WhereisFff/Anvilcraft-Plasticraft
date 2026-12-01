package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintedSurfaces;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LocalPlayer.class)
abstract class ImprintedSheetPickingMixin {
    @ModifyReturnValue(method = "pick(Lnet/minecraft/world/entity/Entity;DDF)Lnet/minecraft/world/phys/HitResult;", at = @At("RETURN"))
    private static HitResult plasticraft$pickSheet(HitResult original, Entity camera, double blockReach, double entityReach,
                                                 float partialTick) {
        if (camera instanceof LocalPlayer player
            && (player.getMainHandItem().is(ItemTags.AXES) || player.getOffhandItem().is(ItemTags.AXES))) {
            return ImprintedSurfaces.pickForAxe(player.level(), player.getEyePosition(partialTick),
                player.getViewVector(partialTick), blockReach, original);
        }
        return original;
    }
}
