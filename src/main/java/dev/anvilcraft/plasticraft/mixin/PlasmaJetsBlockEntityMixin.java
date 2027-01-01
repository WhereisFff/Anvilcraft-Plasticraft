package dev.anvilcraft.plasticraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.datafixers.util.Pair;
import dev.anvilcraft.plasticraft.recipe.EnhancedPlasmaJetBehavior;
import dev.anvilcraft.plasticraft.recipe.GasEnvironment;
import dev.dubhe.anvilcraft.AnvilCraft;
import dev.dubhe.anvilcraft.block.entity.PlasmaJetsBlockEntity;
import dev.dubhe.anvilcraft.block.entity.PlasmaJetsBlockEntity.TubeWallLayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.util.TriState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Set;

/** 喷流上升、管壁完整性与锅底补热必须遵守同一高度限制。 */
@Mixin(PlasmaJetsBlockEntity.class)
abstract class PlasmaJetsBlockEntityMixin {
    @Unique
    private int plasticraft$height(int ordinary) {
        var jet = (PlasmaJetsBlockEntity) (Object) this;
        if (jet.getLevel() instanceof ServerLevel level) {
            BlockPos tip = jet.getBlockPos();
            for (int i = 0; i <= jet.getTubeWalls().size(); i++) {
                if (GasEnvironment.OIL.contains(level, tip.below(i))) {
                    return ordinary + Math.ceilDiv(ordinary, 2);
                }
            }
        }
        return ordinary;
    }

    @ModifyExpressionValue(
        method = "tryRaise",
        at = @At(value = "FIELD",
            target = "Ldev/dubhe/anvilcraft/config/AnvilCraftServerConfig$MachinesSettings$PlasmaJets;maxTubeHeight:I")
    )
    private int plasticraft$raiseLimit(int ordinary) {
        var jet = (PlasmaJetsBlockEntity) (Object) this;
        var level = jet.getLevel();
        if (jet.getTubeWalls().size() < ordinary || level == null || !level.isEmptyBlock(jet.getBlockPos().above())) {
            return ordinary;
        }
        return plasticraft$height(ordinary);
    }

    @ModifyExpressionValue(
        method = "checkTubeWallIntegrity",
        at = @At(value = "INVOKE", target = "Ldev/dubhe/anvilcraft/block/PlasmaJetsBlock;"
            + "isValidBaseCauldron(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Z")
    )
    private boolean plasticraft$checkHeight(boolean valid) {
        var jet = (PlasmaJetsBlockEntity) (Object) this;
        int ordinary = AnvilCraft.CONFIG.machines.plasmaJets.maxTubeHeight;
        return valid && (jet.getTubeWalls().size() <= ordinary || jet.getTubeWalls().size() <= plasticraft$height(ordinary));
    }

    @ModifyExpressionValue(
        method = "shouldKeepEmptyPassThroughJet",
        at = @At(value = "INVOKE", target = "Ldev/dubhe/anvilcraft/api/plasma/PlasmaJetHooks;"
            + "isPassThrough(Lnet/minecraft/world/level/block/state/BlockState;)Z")
    )
    private boolean plasticraft$keepJetUnderPot(boolean passThrough) {
        return passThrough || EnhancedPlasmaJetBehavior.INSTANCE.shouldStopRaising((PlasmaJetsBlockEntity) (Object) this);
    }

    @Inject(
        method = "getHeatingPoses(Lnet/minecraft/world/level/Level;)Lcom/mojang/datafixers/util/Pair;",
        at = @At("RETURN")
    )
    private void plasticraft$heatTopWall(Level level, CallbackInfoReturnable<Pair<Set<BlockPos>, Set<BlockPos>>> callback) {
        PlasmaJetsBlockEntity jet = (PlasmaJetsBlockEntity) (Object) this;
        BlockPos pos = jet.getBlockPos();
        if (!EnhancedPlasmaJetBehavior.isUnderContainer(level, pos)
            || jet.getTubeWalls().size() >= plasticraft$height(AnvilCraft.CONFIG.machines.plasmaJets.maxTubeHeight)) {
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
