package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.anvilcraft.plasticraft.entity.physics.PlasticFaceSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 将成型塑料的完整表面纳入方块支撑面查询。 */
@Mixin(BlockBehaviour.BlockStateBase.class)
abstract class BlockStateFaceSupportMixin {
    @ModifyReturnValue(
        method = "isFaceSturdy(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;"
            + "Lnet/minecraft/core/Direction;Lnet/minecraft/world/level/block/SupportType;)Z",
        at = @At("RETURN")
    )
    private boolean plasticraft$supportFace(boolean original, BlockGetter level, BlockPos pos, Direction direction) {
        return original || level instanceof Level && PlasticFaceSupport.has(level, pos, direction);
    }
}
