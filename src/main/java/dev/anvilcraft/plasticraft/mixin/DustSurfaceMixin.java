package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.plasticraft.entity.physics.PlasticFaceSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RedStoneWireBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 在红石粉的连线形状和阶梯邻居更新中使用塑料表面。 */
@Mixin(RedStoneWireBlock.class)
abstract class DustSurfaceMixin {
    @ModifyExpressionValue(
        method = {
            "getMissingConnections",
            "getConnectingSide(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;"
                + "Lnet/minecraft/core/Direction;)Lnet/minecraft/world/level/block/state/properties/RedstoneSide;"
        },
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;"
            + "isRedstoneConductor(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Z")
    )
    private boolean plasticraft$blocksUpwardConnection(
        boolean original, @Local(argsOnly = true) BlockGetter level, @Local(argsOnly = true) BlockPos wirePos
    ) {
        // 原版读取上方状态，却把红石粉坐标传给方块的导体判定。
        return original || PlasticFaceSupport.hasAdjacent(level, wirePos, Direction.UP);
    }

    @ModifyExpressionValue(
        method = "getConnectingSide(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;"
            + "Lnet/minecraft/core/Direction;Z)Lnet/minecraft/world/level/block/state/properties/RedstoneSide;",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;"
            + "isRedstoneConductor(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Z")
    )
    private boolean plasticraft$hasStep(boolean original, @Local(argsOnly = true) BlockGetter level, @Local(ordinal = 1) BlockPos pos) {
        return original || PlasticFaceSupport.has(level, pos, Direction.UP);
    }

    @ModifyExpressionValue(
        method = {"updateNeighborsOfNeighboringWires", "updatesOnShapeChange"},
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;"
            + "isRedstoneConductor(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Z")
    )
    private boolean plasticraft$updatesStep(boolean original, @Local(argsOnly = true) Level level, @Local(ordinal = 1) BlockPos pos) {
        return original || PlasticFaceSupport.has(level, pos, Direction.UP);
    }
}
