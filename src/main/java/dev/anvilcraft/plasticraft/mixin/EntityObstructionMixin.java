package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.plasticraft.api.entity.ShapedCollisionEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.EntityGetter;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EntityGetter.class)
interface EntityObstructionMixin {
    @ModifyExpressionValue(
        method = "isUnobstructed",
        at = @At(
            value = "INVOKE",
            target = """
                Lnet/minecraft/world/phys/shapes/Shapes;create(Lnet/minecraft/world/phys/AABB;)\
                Lnet/minecraft/world/phys/shapes/VoxelShape;"""
        )
    )
    private VoxelShape plasticraft$useShapedCollisionInObstructionQuery(
        VoxelShape original,
        @Local(ordinal = 1) Entity entity
    ) {
        return entity instanceof ShapedCollisionEntity shaped
            ? shaped.plasticraft$getCollisionShape()
            : original;
    }
}
