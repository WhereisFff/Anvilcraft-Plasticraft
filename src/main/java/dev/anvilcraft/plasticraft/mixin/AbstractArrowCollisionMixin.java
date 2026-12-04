package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.anvilcraft.plasticraft.entity.collision.BondedPlasticShapeIndex;
import dev.anvilcraft.plasticraft.entity.collision.PlasticConvexCollisionResolver;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AbstractArrow.class)
abstract class AbstractArrowCollisionMixin {
    @WrapOperation(
        method = "tick",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/AABB;contains(Lnet/minecraft/world/phys/Vec3;)Z")
    )
    private boolean plasticraft$checkEmbeddedInRealShape(AABB bounds, Vec3 point, Operation<Boolean> original) {
        AbstractArrow self = (AbstractArrow) (Object) this;
        BondedPlasticShapeIndex.Entry entry = BondedPlasticShapeIndex.entryAt(self.level(), self.blockPosition());
        if (entry == null || entry.convexShapes().isEmpty()
            || !BondedPlasticShapeIndex.isCurrent(self.level(), entry.anchor())) {
            return original.call(bounds, point);
        }
        return entry.convexShapes().stream().anyMatch(shape -> shape.contains(point, 0.0D));
    }

    @WrapOperation(
        method = "shouldFall",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;noCollision(Lnet/minecraft/world/phys/AABB;)Z")
    )
    private boolean plasticraft$checkRealSurfaceSupport(Level level, AABB bounds, Operation<Boolean> original) {
        AbstractArrow self = (AbstractArrow) (Object) this;
        return PlasticConvexCollisionResolver.noCollisionWithExactPlastic(
            self, bounds, level, () -> original.call(level, bounds)
        );
    }
}
