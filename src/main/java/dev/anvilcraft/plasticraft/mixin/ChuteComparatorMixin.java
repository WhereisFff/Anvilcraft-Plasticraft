package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.anvilcraft.plasticraft.entity.chute.MoldedChute;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 活动溜槽没有方块状态，仅对读取其锚点的比较器补充缓存读数。 */
@Mixin(ComparatorBlock.class)
abstract class ChuteComparatorMixin {
    @ModifyReturnValue(method = "getInputSignal", at = @At("RETURN"))
    private int plasticraft$readChute(int original, Level level, BlockPos pos, BlockState state) {
        return MoldedChute.comparatorSignal(level, pos.relative(state.getValue(BlockStateProperties.HORIZONTAL_FACING)), original);
    }
}
