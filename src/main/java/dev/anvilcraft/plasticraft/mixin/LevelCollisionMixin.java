package dev.anvilcraft.plasticraft.mixin;

import dev.anvilcraft.plasticraft.entity.AbstractPlasticEntity;
import dev.anvilcraft.plasticraft.entity.collision.BondedPlasticShapeIndex;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lithium 在 Level 上实现的快速查询需要保留塑料实体的碰撞形状和粘合方块的溢出轮廓。 */
@Mixin(Level.class)
abstract class LevelCollisionMixin implements LevelAccessor {
    @Inject(
        method = "noCollision(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Z",
        at = @At("HEAD"),
        cancellable = true,
        require = 0,
        expect = 0
    )
    private void plasticraft$checkPlasticCollisions(@Nullable Entity entity, AABB box, CallbackInfoReturnable<Boolean> cir) {
        Level level = (Level) (Object) this;
        if (!(entity instanceof AbstractPlasticEntity)
            && BondedPlasticShapeIndex.extendedCollisionEntries(level, box).isEmpty()
            && level.getEntitiesOfClass(AbstractPlasticEntity.class, box.inflate(1e-7)).isEmpty()) {
            return;
        }
        // 直接调用原版接口默认实现，保留方块、实体和世界边界的检测顺序。
        cir.setReturnValue(LevelAccessor.super.noCollision(entity, box));
    }
}
