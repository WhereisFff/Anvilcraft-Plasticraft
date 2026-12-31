package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.plasticraft.entity.physics.PlasticFaceSupport;
import dev.dubhe.anvilcraft.block.RedstoneWireBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 将塑料表面计入导线的爬升与转角空间检查。 */
@Mixin(RedstoneWireBlock.class)
abstract class AnvilWireSurfaceMixin {
    @ModifyReturnValue(method = "hasFullCollisionFace", at = @At("RETURN"))
    private static boolean plasticraft$hasClimbingFace(
        boolean original, BlockGetter level, BlockPos pos, BlockState state, Direction side
    ) {
        return original || PlasticFaceSupport.has(level, pos, side);
    }

    @ModifyExpressionValue(
        method = "canClimb",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;"
            + "isRedstoneConductor(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Z")
    )
    private static boolean plasticraft$blocksClimb(
        boolean original, BlockGetter level, BlockPos pos, Direction attachment, Direction tangent
    ) {
        return original || PlasticFaceSupport.hasAdjacent(level, pos, attachment.getOpposite());
    }

    @ModifyReturnValue(method = "isCornerBlocked", at = @At("RETURN"))
    private static boolean plasticraft$blocksCorner(
        boolean original, BlockGetter level, BlockPos pos, Direction tangent, @Local(ordinal = 1) BlockPos corner
    ) {
        return original || PlasticFaceSupport.hasAll(level, corner);
    }

    @ModifyExpressionValue(
        method = "getCornerSignal",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;"
            + "isRedstoneConductor(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Z")
    )
    private static boolean plasticraft$blocksCornerSignal(boolean original, BlockGetter level, BlockPos corner, Direction direction) {
        return original || PlasticFaceSupport.hasAll(level, corner);
    }
}
