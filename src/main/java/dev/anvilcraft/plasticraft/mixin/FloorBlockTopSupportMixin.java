package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.anvilcraft.plasticraft.entity.physics.PlasticFaceSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BannerBlock;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.CandleCakeBlock;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 这些落地方块直接检查下方方块是否实心或非空。 */
@Mixin({BannerBlock.class, CakeBlock.class, CandleCakeBlock.class, CarpetBlock.class, StandingSignBlock.class})
abstract class FloorBlockTopSupportMixin {
    @ModifyReturnValue(method = "canSurvive", at = @At("RETURN"))
    private boolean plasticraft$supportFloorBlock(boolean original, BlockState state, LevelReader level, BlockPos pos) {
        return original || PlasticFaceSupport.hasBelow(level, pos);
    }
}
