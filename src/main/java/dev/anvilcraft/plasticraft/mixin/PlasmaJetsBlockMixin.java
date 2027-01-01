package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.anvilcraft.plasticraft.block.CondenserTowerBlock;
import dev.anvilcraft.plasticraft.block.entity.BondedEntityBlockEntity;
import dev.anvilcraft.plasticraft.entity.PlasticCauldrons;
import dev.dubhe.anvilcraft.block.special.PlasmaJetsBlock;
import dev.dubhe.anvilcraft.block.state.Cube3x3PartHalf;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 成型锅与其它制品共用展示方块，启动喷流时必须从粘合实体区分实际制品。 */
@Mixin(PlasmaJetsBlock.class)
abstract class PlasmaJetsBlockMixin {
    @ModifyExpressionValue(
        method = "trySpawn",
        at = @At(value = "INVOKE", target = "Ldev/dubhe/anvilcraft/api/plasma/PlasmaJetHooks;"
            + "isPassThrough(Lnet/minecraft/world/level/block/state/BlockState;)Z")
    )
    private static boolean plasticraft$allowBondedPot(boolean allowed, BlockPos pos, Level level, @Local(ordinal = 0) int height) {
        if (allowed) {
            return true;
        }
        BlockPos target = pos.above(height);
        if (level.getBlockEntity(target) instanceof BondedEntityBlockEntity bonded) {
            return bonded.isInitialized() && bonded.isPlastic() && PlasticCauldrons.isCauldron(bonded.getOrCreateRenderEntity());
        }
        // 单格锅上方的封顶方块仍在启动检查范围内，它封住的是冷凝塔的排气口。
        var below = level.getBlockState(target.below());
        return below.getBlock() instanceof CondenserTowerBlock
            && below.getValue(CondenserTowerBlock.HALF) == Cube3x3PartHalf.TOP_CENTER
            && level.getBlockState(target).isCollisionShapeFullBlock(level, target);
    }
}
