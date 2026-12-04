package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.anvilcraft.plasticraft.block.BondedFallingBlockInfo;
import dev.anvilcraft.plasticraft.block.BondedFallingBlocks;
import dev.anvilcraft.plasticraft.entity.physics.PlasticFaceSupport;
import dev.anvilcraft.plasticraft.entity.physics.PlasticFallingBlockSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 让恢复为原方块状态的下落方块在支撑仍存在时跳过下落。 */
@Mixin(FallingBlock.class)
abstract class FallingBlockAdhesionMixin {
    private static final int SUPPORT_CHECK_INTERVAL = 2;

    @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/block/FallingBlock;isFree(Lnet/minecraft/world/level/block/state/BlockState;)Z"))
    private boolean plasticraft$keepBondedBlockFixed(
        boolean free,
        BlockState state,
        ServerLevel level,
        BlockPos pos
    ) {
        BondedFallingBlockInfo info = BondedFallingBlocks.get(level, pos);
        if (info != null && !state.equals(info.blockState())) {
            if (!state.is(info.blockState().getBlock())) {
                BondedFallingBlocks.remove(level, pos);
                info = null;
            } else {
                info = info.withBlockState(state);
                BondedFallingBlocks.put(level, pos, info);
            }
        }
        if (info != null && !info.hasSupport(level)) {
            BondedFallingBlocks.remove(level, pos);
        }
        boolean bonded = false;
        if (info != null || BondedFallingBlocks.getAdhesion(level, pos) != null) {
            BondedFallingBlocks.validate(level, pos);
            bonded = BondedFallingBlocks.isBonded(level, pos);
        }
        if (!bonded && PlasticFaceSupport.hasBelow(level, pos)) {
            return false;
        }
        if (bonded || PlasticFallingBlockSupport.hasScheduledSupport(level, pos)) {
            level.scheduleTick(pos, state.getBlock(), SUPPORT_CHECK_INTERVAL);
            return false;
        }
        return free;
    }
}
