package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.anvilcraft.plasticraft.entity.PlasticSurfaceUse;
import dev.dubhe.anvilcraft.block.item.PipeBlockItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 物品完成自身放置检查后，允许附件与支撑面在网格容差内接触。 */
@Mixin({BlockItem.class, PipeBlockItem.class})
abstract class AttachmentPlacementMixin {
    @ModifyExpressionValue(method = "canPlace", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;"
        + "isUnobstructed(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;"
        + "Lnet/minecraft/world/phys/shapes/CollisionContext;)Z"))
    private boolean plasticraft$clearsSupport(boolean original, BlockPlaceContext context, BlockState state) {
        return original || PlasticSurfaceUse.clearsSupport(context, state);
    }
}
