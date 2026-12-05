package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.anvilcraft.plasticraft.entity.collision.BondedPlasticRaycast;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 让射线命中粘合制品溢出轮廓。 */
@Mixin(BlockGetter.class)
interface BlockGetterMixin {
    @ModifyReturnValue(method = "clip", at = @At("RETURN"))
    private BlockHitResult plasticraft$clipVirtualShapes(
        BlockHitResult original,
        ClipContext context
    ) {
        return BondedPlasticRaycast.clip((BlockGetter) this, context, original);
    }
}
