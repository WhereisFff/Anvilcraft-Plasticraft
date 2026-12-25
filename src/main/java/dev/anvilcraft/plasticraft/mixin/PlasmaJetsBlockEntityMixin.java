package dev.anvilcraft.plasticraft.mixin;

import com.mojang.datafixers.util.Pair;
import dev.anvilcraft.plasticraft.recipe.EnhancedPlasmaJetBehavior;
import dev.dubhe.anvilcraft.AnvilCraft;
import dev.dubhe.anvilcraft.block.entity.PlasmaJetsBlockEntity;
import dev.dubhe.anvilcraft.block.entity.PlasmaJetsBlockEntity.TubeWallLayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.util.TriState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Set;

/** 大锅会让喷流在穿过顶层管壁前停止上升，因此只在计算受热位置时补上这一层。 */
@Mixin(PlasmaJetsBlockEntity.class)
abstract class PlasmaJetsBlockEntityMixin {
    @Inject(
        method = "getHeatingPoses(Lnet/minecraft/world/level/Level;)Lcom/mojang/datafixers/util/Pair;",
        at = @At("RETURN")
    )
    private void plasticraft$heatTopWall(Level level, CallbackInfoReturnable<Pair<Set<BlockPos>, Set<BlockPos>>> callback) {
        PlasmaJetsBlockEntity jet = (PlasmaJetsBlockEntity) (Object) this;
        BlockPos pos = jet.getBlockPos();
        if (jet.getTubeWalls().size() >= AnvilCraft.CONFIG.machines.plasmaJets.maxTubeHeight
            || !EnhancedPlasmaJetBehavior.isLargeCauldronBottom(level.getBlockState(pos.above()))) {
            return;
        }
        TubeWallLayer top = TubeWallLayer.of(pos);
        if (top.isBroken(level)) {
            return;
        }
        Pair<Set<BlockPos>, Set<BlockPos>> targets = callback.getReturnValue();
        Set<BlockPos> walls = top.isMagnet(level) == TriState.DEFAULT ? targets.getFirst() : targets.getSecond();
        walls.addAll(top.getHeatablePoses(level));
    }
}
