package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.plasticraft.entity.PlasticSurfaceUse;
import net.minecraft.world.item.StandingAndWallBlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 壁挂变体自行校验碰撞，因此需要沿用与普通方块相同的表面接触容差。 */
@Mixin(StandingAndWallBlockItem.class)
abstract class WallItemContactMixin {
    @ModifyExpressionValue(method = "getPlacementState", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/LevelReader;"
        + "isUnobstructed(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;"
        + "Lnet/minecraft/world/phys/shapes/CollisionContext;)Z"))
    private boolean plasticraft$clearsSupport(boolean original, BlockPlaceContext context, @Local(ordinal = 1) BlockState state) {
        return original || PlasticSurfaceUse.clearsSupport(context, state);
    }
}
