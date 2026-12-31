package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.anvilcraft.plasticraft.entity.physics.PlasticFaceSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 仅扩展雪层的完整顶面判断，保留支撑标签的优先级。 */
@Mixin(SnowLayerBlock.class)
abstract class SnowLayerTopSupportMixin {
    @ModifyExpressionValue(
        method = "canSurvive",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/Block;isFaceFull("
                + "Lnet/minecraft/world/phys/shapes/VoxelShape;Lnet/minecraft/core/Direction;)Z"
        )
    )
    private boolean plasticraft$supportSnow(boolean original, BlockState state, LevelReader level, BlockPos pos) {
        return original || PlasticFaceSupport.hasBelow(level, pos);
    }
}
