package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.dubhe.anvilcraft.event.FallingBlockCollisionEventListener;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Explosion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** 世界爆炸和落砧爆炸都会单独发送粒子半径，需要与实际破坏范围一致。 */
@Mixin({ServerLevel.class, FallingBlockCollisionEventListener.class})
abstract class ExplosionPacketMixin {
    @ModifyArg(
        method = {"explode", "executeRecipe"},
        at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/game/ClientboundExplodePacket;"
            + "<init>(DDDFLjava/util/List;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/level/Explosion$BlockInteraction;"
            + "Lnet/minecraft/core/particles/ParticleOptions;Lnet/minecraft/core/particles/ParticleOptions;Lnet/minecraft/core/Holder;)V"),
        index = 3
    )
    private static float plasticraft$blastRadius(float original, @Local Explosion explosion) {
        return explosion.radius();
    }
}
