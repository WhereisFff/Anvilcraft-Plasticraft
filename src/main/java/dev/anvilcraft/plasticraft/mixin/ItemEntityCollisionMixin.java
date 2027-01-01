package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.anvilcraft.plasticraft.entity.collision.PlasticConvexCollisionResolver;
import dev.anvilcraft.plasticraft.entity.physics.ElasticPlasticPhysics;
import dev.anvilcraft.plasticraft.init.item.PlasticraftItems;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemEntity.class)
abstract class ItemEntityCollisionMixin {
    // 静止物品跳过部分移动刻，期间累积的重力不能当成又一次落地。
    @WrapOperation(
        method = "tick",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/item/ItemEntity;"
            + "move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V")
    )
    private void plasticraft$bounceGranule(ItemEntity item, MoverType type, Vec3 movement, Operation<Void> original) {
        boolean grounded = item.onGround();
        original.call(item, type, movement);
        if (!grounded && item.onGround() && item.verticalCollisionBelow
            && item.getItem().is(PlasticraftItems.ELASTIC_PLASTIC_GRANULE.get())) {
            ElasticPlasticPhysics.bounceGranule(item, -movement.y);
        }
    }

    // 脱困判定必须与移动使用同一凸体，否则斜面的空角会误开启 noPhysics。
    @WrapOperation(
        method = "tick",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;noCollision(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Z"
        )
    )
    private boolean plasticraft$useExactPlasticCollision(
        Level level, Entity entity, AABB bounds, Operation<Boolean> original
    ) {
        return PlasticConvexCollisionResolver.noCollisionWithExactPlastic(
            entity, bounds, level, () -> original.call(level, entity, bounds)
        );
    }
}
