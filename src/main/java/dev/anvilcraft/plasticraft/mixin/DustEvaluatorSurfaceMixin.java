package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.plasticraft.entity.physics.PlasticFaceSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.redstone.RedstoneWireEvaluator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 计算上下坡红石粉信号时区分侧邻格的顶面和正上方的底面。 */
@Mixin(RedstoneWireEvaluator.class)
abstract class DustEvaluatorSurfaceMixin {
    @ModifyExpressionValue(
        method = "getIncomingWireSignal",
        at = {
            @At(value = "INVOKE", ordinal = 0, target = "Lnet/minecraft/world/level/block/state/BlockState;"
                + "isRedstoneConductor(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Z"),
            @At(value = "INVOKE", ordinal = 2, target = "Lnet/minecraft/world/level/block/state/BlockState;"
                + "isRedstoneConductor(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Z")
        }
    )
    private boolean plasticraft$hasStep(boolean original, Level level, BlockPos wirePos, @Local(ordinal = 1) BlockPos neighbor) {
        return original || PlasticFaceSupport.has(level, neighbor, Direction.UP);
    }

    @ModifyExpressionValue(
        method = "getIncomingWireSignal",
        at = @At(value = "INVOKE", ordinal = 1, target = "Lnet/minecraft/world/level/block/state/BlockState;"
            + "isRedstoneConductor(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Z")
    )
    private boolean plasticraft$hasCeiling(boolean original, Level level, BlockPos wirePos) {
        return original || PlasticFaceSupport.hasAdjacent(level, wirePos, Direction.UP);
    }
}
