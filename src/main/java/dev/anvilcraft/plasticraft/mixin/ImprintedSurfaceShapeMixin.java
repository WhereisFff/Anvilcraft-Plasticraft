package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintedSurfaces;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 宿主状态可被多处方块共享，墙纸的实际形状只在带世界坐标的查询中合并。 */
@Mixin(BlockBehaviour.BlockStateBase.class)
abstract class ImprintedSurfaceShapeMixin {
    @ModifyReturnValue(method = {
        "getShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;"
            + "Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
        "getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)"
            + "Lnet/minecraft/world/phys/shapes/VoxelShape;",
        "getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;"
            + "Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
        "getBlockSupportShape"
    }, at = @At("RETURN"))
    private VoxelShape plasticraft$wallpaperShape(VoxelShape base, BlockGetter level, BlockPos pos) {
        return ImprintedSurfaces.withCollision(base, level, pos);
    }

    @ModifyReturnValue(
        method = "isFaceSturdy(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;"
            + "Lnet/minecraft/core/Direction;Lnet/minecraft/world/level/block/SupportType;)Z",
        at = @At("RETURN")
    )
    private boolean plasticraft$wallpaperSupport(boolean sturdy, BlockGetter level, BlockPos pos, Direction face, SupportType type) {
        return sturdy || ImprintedSurfaces.supports(level, pos, face);
    }
}
