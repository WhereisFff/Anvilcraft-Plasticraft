package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.anvilcraft.plasticraft.entity.AbstractPlasticEntity;
import dev.anvilcraft.plasticraft.entity.CauldronCover;
import dev.anvilcraft.plasticraft.entity.collision.PlasticConvexCollisionResolver;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** 玩家边缘防滑和姿态判定必须与实体移动使用同一套塑料凸体。 */
@Mixin(Player.class)
abstract class PlayerEdgeCollisionMixin {
    @ModifyArg(
        method = "updatePlayerPose",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;setPose(Lnet/minecraft/world/entity/Pose;)V",
            ordinal = 1)
    )
    private Pose plasticraft$fitUnderHeadLoad(Pose pose) {
        Player player = (Player) (Object) this;
        return AbstractPlasticEntity.liftForPose(player, CauldronCover.adjustPose(player, pose));
    }

    @ModifyReturnValue(method = "canBeSeenAsEnemy", at = @At("RETURN"))
    private boolean plasticraft$hideFromEnemies(boolean visible) {
        return visible && !CauldronCover.isHidden((Player) (Object) this);
    }

    @WrapOperation(
        method = "canFallAtLeast",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;noCollision(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Z"
        )
    )
    private boolean plasticraft$useExactPlasticSupport(
        Level level,
        Entity entity,
        AABB collisionBox,
        Operation<Boolean> original
    ) {
        return PlasticConvexCollisionResolver.noCollisionWithExactPlastic(
            entity, collisionBox, level, () -> original.call(level, entity, collisionBox)
        );
    }

    @WrapOperation(
        method = "canPlayerFitWithinBlocksAndEntitiesWhen",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;noCollision(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Z"
        )
    )
    private boolean plasticraft$useExactPlasticCollisionForPose(
        Level level,
        Entity entity,
        AABB collisionBox,
        Operation<Boolean> original
    ) {
        return PlasticConvexCollisionResolver.noCollisionWithExactPlastic(
            entity, collisionBox, level, () -> original.call(level, entity, collisionBox)
        );
    }
}
