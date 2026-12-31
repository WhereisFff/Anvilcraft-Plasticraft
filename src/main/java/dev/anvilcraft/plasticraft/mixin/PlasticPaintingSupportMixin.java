package dev.anvilcraft.plasticraft.mixin;

import dev.anvilcraft.plasticraft.entity.PlasticSurfaceUse;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.function.BiPredicate;

/** 挂画的每个背衬格都可由贴合该面的塑料实体支撑。 */
@Mixin(HangingEntity.class)
abstract class PlasticPaintingSupportMixin {
    @ModifyArg(method = "survives", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/blockscan/BlockMatcher;filterPosition("
            + "Ljava/util/function/BiPredicate;)Lnet/minecraft/world/level/blockscan/BlockMatcher;"), index = 0)
    private BiPredicate<BlockState, BlockPos> plasticraft$supportsPainting(BiPredicate<BlockState, BlockPos> supported) {
        HangingEntity hanging = (HangingEntity) (Object) this;
        Direction face = hanging.getDirection();
        Level level = hanging.level();
        return (state, pos) -> supported.test(state, pos) || PlasticSurfaceUse.supports(level, pos, face);
    }
}
