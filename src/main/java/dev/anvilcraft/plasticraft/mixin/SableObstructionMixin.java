package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.plasticraft.api.entity.ShapedCollisionEntity;
import dev.anvilcraft.plasticraft.compat.sable.SablePlacement;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.EntityGetter;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Sable 以 1000 重写此方法。塑料用查询和实体的所属坐标系求交一次。 */
@Mixin(value = EntityGetter.class, priority = 1100)
interface SableObstructionMixin {
    @WrapOperation(method = "isUnobstructed", at = @At(value = "INVOKE", ordinal = 0,
        target = "Lnet/minecraft/world/phys/shapes/Shapes;joinIsNotEmpty(Lnet/minecraft/world/phys/shapes/VoxelShape;"
            + "Lnet/minecraft/world/phys/shapes/VoxelShape;Lnet/minecraft/world/phys/shapes/BooleanOp;)Z"))
    private boolean plasticraft$checkDirectObstruction(
        VoxelShape query, VoxelShape bounds, BooleanOp op, Operation<Boolean> original, @Local(ordinal = 1) Entity entity
    ) {
        return entity instanceof ShapedCollisionEntity shaped
            ? SablePlacement.intersects(query, entity, shaped)
            : original.call(query, bounds, op);
    }

    @WrapOperation(method = "isUnobstructed", at = @At(value = "INVOKE", ordinal = 1,
        target = "Lnet/minecraft/world/phys/shapes/Shapes;joinIsNotEmpty(Lnet/minecraft/world/phys/shapes/VoxelShape;"
            + "Lnet/minecraft/world/phys/shapes/VoxelShape;Lnet/minecraft/world/phys/shapes/BooleanOp;)Z"))
    private boolean plasticraft$checkStructureObstruction(
        VoxelShape query, VoxelShape bounds, BooleanOp op, Operation<Boolean> original,
        @Local(ordinal = 1) Entity entity
    ) {
        // 塑料已按实际查询空间处理，随后枚举的每艘邻船都不应再引入一个假想的塑料副本。
        return !(entity instanceof ShapedCollisionEntity) && original.call(query, bounds, op);
    }
}
