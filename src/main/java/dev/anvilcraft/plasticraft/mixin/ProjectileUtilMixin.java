package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.plasticraft.api.entity.ShapedCollisionEntity;
import dev.anvilcraft.plasticraft.entity.collision.PlasticProjectileCollision;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Optional;
import java.util.function.Predicate;

@Mixin(ProjectileUtil.class)
abstract class ProjectileUtilMixin {
    @WrapOperation(
        method = {
            "getEntityHitResult(Lnet/minecraft/world/entity/Entity;"
                + "Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;"
                + "Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;D)"
                + "Lnet/minecraft/world/phys/EntityHitResult;",
            "getEntityHitResult(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;"
                + "Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;"
                + "Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;F)"
                + "Lnet/minecraft/world/phys/EntityHitResult;"
        },
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/phys/AABB;clip("
                + "Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)Ljava/util/Optional;"
        )
    )
    private static Optional<Vec3> plasticraft$clipRealSurface(
        AABB bounds, Vec3 start, Vec3 end, Operation<Optional<Vec3>> original,
        @Local(ordinal = 2) Entity target, @Local(argsOnly = true) Entity shooter
    ) {
        return shooter instanceof Projectile && target instanceof ShapedCollisionEntity shaped
            ? PlasticProjectileCollision.clip(shaped, start, end)
            : original.call(bounds, start, end);
    }

    @WrapOperation(
        method = "getEntityHitResult(Lnet/minecraft/world/entity/Entity;"
            + "Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;"
            + "Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;D)"
            + "Lnet/minecraft/world/phys/EntityHitResult;",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/phys/AABB;contains(Lnet/minecraft/world/phys/Vec3;)Z"
        )
    )
    private static boolean plasticraft$containsRealSurface(
        AABB bounds, Vec3 point, Operation<Boolean> original,
        @Local(ordinal = 2) Entity target, @Local(argsOnly = true) Entity shooter
    ) {
        return shooter instanceof Projectile && target instanceof ShapedCollisionEntity shaped
            ? PlasticProjectileCollision.contains(shaped, point)
            : original.call(bounds, point);
    }

    @WrapOperation(
        method = "getManyEntityHitResult(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;"
            + "Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;"
            + "Ljava/util/function/Predicate;FLnet/minecraft/world/level/ClipContext$Block;Z)Ljava/util/Collection;",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/AABB;clip(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)Ljava/util/Optional;")
    )
    private static Optional<Vec3> plasticraft$clipMultipleTargets(
        AABB bounds, Vec3 start, Vec3 end, Operation<Optional<Vec3>> original,
        @Local(ordinal = 1) Entity target, @Local(argsOnly = true) Entity shooter
    ) {
        return plasticraft$clipRealSurface(bounds, start, end, original, target, shooter);
    }

    @WrapOperation(
        method = "getManyEntityHitResult(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;"
            + "Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;"
            + "Ljava/util/function/Predicate;FLnet/minecraft/world/level/ClipContext$Block;Z)Ljava/util/Collection;",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/AABB;contains(Lnet/minecraft/world/phys/Vec3;)Z")
    )
    private static boolean plasticraft$containsMultipleTargets(
        AABB bounds, Vec3 point, Operation<Boolean> original,
        @Local(ordinal = 1) Entity target, @Local(argsOnly = true) Entity shooter
    ) {
        return plasticraft$containsRealSurface(bounds, point, original, target, shooter);
    }

    // 原版此重载只返回目标中心，塑料命中还需保留真实表面位置供后续命中处理使用。
    @ModifyReturnValue(
        method = "getEntityHitResult(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;"
            + "Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;"
            + "Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;F)"
            + "Lnet/minecraft/world/phys/EntityHitResult;",
        at = @At("RETURN")
    )
    @Nullable
    private static EntityHitResult plasticraft$preserveSurfaceHitPosition(
        @Nullable EntityHitResult original,
        Level level, Entity projectile, Vec3 start, Vec3 end,
        AABB bounds, Predicate<Entity> filter, float inflation
    ) {
        if (!(projectile instanceof Projectile)
            || original == null || !(original.getEntity() instanceof ShapedCollisionEntity shaped)) return original;
        return PlasticProjectileCollision.clip(shaped, start, end)
            .map(position -> new EntityHitResult(original.getEntity(), position))
            .orElse(original);
    }
}
