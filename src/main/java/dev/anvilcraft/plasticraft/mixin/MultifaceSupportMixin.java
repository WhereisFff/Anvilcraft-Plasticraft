package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.anvilcraft.plasticraft.entity.physics.PlasticFaceSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 多面附着方块直接读取支撑形状与碰撞形状。 */
@Mixin(MultifaceBlock.class)
abstract class MultifaceSupportMixin {
    @ModifyReturnValue(
        method = "canAttachTo(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/Direction;"
            + "Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z",
        at = @At("RETURN")
    )
    private static boolean plasticraft$hasFace(
        boolean original, BlockGetter level, Direction towardSupport, BlockPos supportPos, BlockState support
    ) {
        return original || PlasticFaceSupport.has(level, supportPos, towardSupport.getOpposite());
    }
}
