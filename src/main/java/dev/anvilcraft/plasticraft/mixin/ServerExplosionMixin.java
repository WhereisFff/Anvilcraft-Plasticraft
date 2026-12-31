package dev.anvilcraft.plasticraft.mixin;

import dev.anvilcraft.plasticraft.recipe.GasEnvironment;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ServerExplosion;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 本体的落砧爆炸会直接构造爆炸对象，构造时判定可同时覆盖该路径与常规世界爆炸。 */
@Mixin(ServerExplosion.class)
abstract class ServerExplosionMixin {
    @Shadow
    @Final
    @Mutable
    private float radius;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void plasticraft$amplifyExplosion(CallbackInfo callback) {
        var explosion = (ServerExplosion) (Object) this;
        if (GasEnvironment.OIL.contains(explosion.level(), BlockPos.containing(explosion.center()))) {
            radius *= 2;
        }
    }
}
