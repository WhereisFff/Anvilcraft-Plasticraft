package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.dubhe.anvilcraft.event.FallingBlockCollisionEventListener;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ServerExplosion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** 世界爆炸和落砧爆炸都会单独发送粒子半径，需要与实际破坏范围一致。 */
@Mixin({ServerLevel.class, FallingBlockCollisionEventListener.class})
abstract class ExplosionPacketMixin {
    @ModifyArg(
        method = {"explode", "executeRecipe"},
        at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/game/ClientboundExplodePacket;"
            + "<init>(Lnet/minecraft/world/phys/Vec3;FILjava/util/Optional;Lnet/minecraft/core/particles/ParticleOptions;"
            + "Lnet/minecraft/core/Holder;Lnet/minecraft/util/random/WeightedList;)V"),
        index = 1
    )
    private static float plasticraft$blastRadius(float original, @Local ServerExplosion explosion) {
        return explosion.radius();
    }
}
