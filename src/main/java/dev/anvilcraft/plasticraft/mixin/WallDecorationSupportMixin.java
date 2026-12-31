package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.anvilcraft.plasticraft.entity.physics.PlasticFaceSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 墙上的告示牌和旗帜直接检查背后方块是否实心。 */
@Mixin({WallSignBlock.class, WallBannerBlock.class})
abstract class WallDecorationSupportMixin {
    @ModifyReturnValue(method = "canSurvive", at = @At("RETURN"))
    private boolean plasticraft$hasWall(boolean original, BlockState state, LevelReader level, BlockPos pos) {
        return original || PlasticFaceSupport.hasAdjacent(level, pos, state.getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite());
    }
}
