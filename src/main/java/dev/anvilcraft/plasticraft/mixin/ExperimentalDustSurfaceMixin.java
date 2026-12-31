package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.plasticraft.entity.physics.PlasticFaceSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.redstone.ExperimentalRedstoneWireEvaluator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 实验性红石更新队列使用与输入信号计算相同的塑料阶梯和顶棚。 */
@Mixin(ExperimentalRedstoneWireEvaluator.class)
abstract class ExperimentalDustSurfaceMixin {
    @ModifyExpressionValue(
        method = "propagateChangeToNeighbors",
        at = @At(value = "INVOKE", ordinal = 0, target = "Lnet/minecraft/world/level/block/state/BlockState;"
            + "isRedstoneConductor(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Z")
    )
    private boolean plasticraft$hasCeiling(
        boolean original, @Local(argsOnly = true) Level level, @Local(ordinal = 1) BlockPos offset, @Local Direction vertical
    ) {
        return original || vertical == Direction.UP && PlasticFaceSupport.has(level, offset, Direction.DOWN);
    }

    @ModifyExpressionValue(
        method = "propagateChangeToNeighbors",
        at = @At(value = "INVOKE", ordinal = 1, target = "Lnet/minecraft/world/level/block/state/BlockState;"
            + "isRedstoneConductor(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Z")
    )
    private boolean plasticraft$hasStep(boolean original, @Local(argsOnly = true) Level level, @Local(ordinal = 2) BlockPos neighbor) {
        return original || PlasticFaceSupport.has(level, neighbor, Direction.UP);
    }
}
