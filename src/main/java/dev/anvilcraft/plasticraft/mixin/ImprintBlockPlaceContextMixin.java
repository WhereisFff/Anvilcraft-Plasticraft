package dev.anvilcraft.plasticraft.mixin;

import dev.anvilcraft.plasticraft.entity.PlasticSurfaceUse;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintedSurfaces;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 点击墙纸覆盖的可替换方块时，将手中方块放在命中面的外侧。 */
@Mixin(BlockPlaceContext.class)
abstract class ImprintBlockPlaceContextMixin {
    @Shadow
    protected boolean replaceClicked;

    @Inject(method = "<init>(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;"
        + "Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/phys/BlockHitResult;)V",
        at = @At("RETURN"))
    private void plasticraft$placeAgainstWallpaper(Level level, @Nullable Player player, InteractionHand hand, ItemStack stack,
                                                  BlockHitResult hit, CallbackInfo ci) {
        if (this.replaceClicked && (hit instanceof PlasticSurfaceUse.SurfaceHit
            || player != null && ImprintedSurfaces.hitWallpaper(level, hit))) {
            this.replaceClicked = false;
        }
    }
}
