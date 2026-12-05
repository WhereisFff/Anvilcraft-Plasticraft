package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.anvilcraft.plasticraft.entity.collision.BondedPlasticRaycast;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Dynamic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 在 Sable 比较主世界和各子世界的命中距离前，分别补算局部射线。 */
@Mixin(BlockGetter.class)
interface SableBlockGetterMixin {
    @Dynamic("Sable 的 BlockGetterMixin 将原版射线遍历提取为静态方法")
    @ModifyReturnValue(
        method = "originalClip(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/world/level/ClipContext;)"
            + "Lnet/minecraft/world/phys/BlockHitResult;",
        at = @At("RETURN"),
        remap = false
    )
    private static BlockHitResult plasticraft$clipInSpace(
        BlockHitResult original, BlockGetter getter, ClipContext context
    ) {
        return BondedPlasticRaycast.clip(getter, context, original);
    }
}
