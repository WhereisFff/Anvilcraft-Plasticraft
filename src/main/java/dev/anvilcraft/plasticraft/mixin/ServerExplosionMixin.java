package dev.anvilcraft.plasticraft.mixin;

import dev.anvilcraft.plasticraft.recipe.GasEnvironment;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 本体的落砧爆炸会直接构造爆炸对象，构造时判定可同时覆盖该路径与常规世界爆炸。 */
@Mixin(Explosion.class)
abstract class ServerExplosionMixin {
    @Shadow
    @Final
    private Level level;
    @Shadow
    @Final
    @Mutable
    private float radius;

    @Inject(
        method = "<init>(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;"
            + "Lnet/minecraft/world/damagesource/DamageSource;Lnet/minecraft/world/level/ExplosionDamageCalculator;"
            + "DDDFZLnet/minecraft/world/level/Explosion$BlockInteraction;Lnet/minecraft/core/particles/ParticleOptions;"
            + "Lnet/minecraft/core/particles/ParticleOptions;Lnet/minecraft/core/Holder;)V",
        at = @At("RETURN")
    )
    private void plasticraft$amplifyExplosion(CallbackInfo callback) {
        var explosion = (Explosion) (Object) this;
        if (level instanceof ServerLevel server && GasEnvironment.OIL.contains(server, BlockPos.containing(explosion.center()))) {
            radius *= 2;
        }
    }
}
