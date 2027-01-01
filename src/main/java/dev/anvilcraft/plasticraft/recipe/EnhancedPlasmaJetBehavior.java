package dev.anvilcraft.plasticraft.recipe;

import dev.anvilcraft.plasticraft.block.HighHeatFuelCauldronBlock;
import dev.dubhe.anvilcraft.api.heat.HeaterInfo;
import dev.dubhe.anvilcraft.api.plasma.PlasmaJetBehavior;
import dev.dubhe.anvilcraft.block.LargeCauldronBlock;
import dev.dubhe.anvilcraft.block.entity.PlasmaJetsBlockEntity;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;

/** 强化喷流的热源、伤害与时长。 */
public final class EnhancedPlasmaJetBehavior implements PlasmaJetBehavior {
    public static final EnhancedPlasmaJetBehavior INSTANCE = new EnhancedPlasmaJetBehavior();

    private EnhancedPlasmaJetBehavior() {
    }

    @Override
    public void onServerTickHead(PlasmaJetsBlockEntity jet, ServerLevel level) {
        if (EnhancedPlasmaJets.isEnhanced(jet)) return;
        EnhancedPlasmaJetFuel.FuelMode mode = EnhancedPlasmaJetFuel.activate(level, EnhancedPlasmaJets.basePos(jet));
        if (mode == EnhancedPlasmaJetFuel.FuelMode.NONE) return;
        EnhancedPlasmaJets.setEnhanced(jet, true);
        EnhancedPlasmaJets.setUsesLayeredFuel(jet, mode == EnhancedPlasmaJetFuel.FuelMode.LAYERED);
        if (mode == EnhancedPlasmaJetFuel.FuelMode.LAYERED) {
            jet.setDuration(EnhancedPlasmaJetFuel.LAYERED_DURATION);
        }
    }

    @Override
    public boolean shouldStopRaising(PlasmaJetsBlockEntity jet) {
        Level level = jet.getLevel();
        return level != null && HeatedContainer.hasPotAbove(level, jet.getBlockPos());
    }

    @Override
    public void onServerTickTail(PlasmaJetsBlockEntity jet, ServerLevel level) {
        if (!jet.isRemoved() && level.getBlockState(jet.getBlockPos()).is(ModBlocks.PLASMA_JETS.get())) {
            CondenserTowerProcess.tickSmallContainerAboveJet(level, jet.getBlockPos());
        }
    }

    @Override
    public void afterRaise(PlasmaJetsBlockEntity from, PlasmaJetsBlockEntity to) {
        if (EnhancedPlasmaJets.isEnhanced(to)) {
            EnhancedPlasmaJetHeat.promoteProducer(to.getLevel(), to.getBlockPos());
        }
    }

    @Override
    public HeaterInfo<?> heatInfo(PlasmaJetsBlockEntity jet, HeaterInfo<?> ordinary) {
        return EnhancedPlasmaJets.isEnhanced(jet)
            ? EnhancedPlasmaJetHeat.replaceOrdinary(ordinary)
            : ordinary;
    }

    @Override
    public float modifyDamage(PlasmaJetsBlockEntity jet, float ordinary) {
        return EnhancedPlasmaJets.isEnhanced(jet) ? ordinary * 2.0F : ordinary;
    }

    @Override
    public boolean refreshDuration(PlasmaJetsBlockEntity jet, Level level) {
        if (!EnhancedPlasmaJets.isEnhanced(jet)) return false;
        if (EnhancedPlasmaJets.usesLayeredFuel(jet)) {
            int duration = jet.getDuration() - 1;
            jet.setDuration(duration);
            if (duration < 0) {
                if (EnhancedPlasmaJetFuel.consumeLayeredFuel(level, EnhancedPlasmaJets.basePos(jet))) {
                    jet.setDuration(duration + EnhancedPlasmaJetFuel.LAYERED_DURATION);
                } else {
                    level.removeBlock(jet.getBlockPos(), false);
                }
            }
            return true;
        }
        if (!EnhancedPlasmaJetFuel.consumeContinuousFuel(level, EnhancedPlasmaJets.basePos(jet))) {
            level.removeBlock(jet.getBlockPos(), false);
        }
        return true;
    }

    /** 顶层粒子和管壁加热共用锅底判定。 */
    public static boolean isUnderContainer(Level level, BlockPos jetPos) {
        BlockState stateAbove = level.getBlockState(jetPos.above());
        if (stateAbove.getBlock() instanceof LargeCauldronBlock) {
            return stateAbove.getValue(LargeCauldronBlock.HALF).getOffsetY() == 0;
        }
        return stateAbove.getBlock() instanceof AbstractCauldronBlock || stateAbove.is(ModBlocks.FISH_TANK)
            || HeatedContainer.hasPotAbove(level, jetPos);
    }

    @Override
    public void onRemoved(PlasmaJetsBlockEntity jet) {
        Level level = jet.getLevel();
        if (level == null) return;
        EnhancedPlasmaJetHeat.removeProducer(level, jet.getBlockPos());
        if (!EnhancedPlasmaJets.isEnhanced(jet)
            || !EnhancedPlasmaJets.usesLayeredFuel(jet)
            || level.isClientSide()) {
            return;
        }
        boolean raising = jet.getTubeWalls().stream().anyMatch(
            layer -> layer.first().getFirst().south().equals(jet.getBlockPos())
        );
        if (!raising) {
            HighHeatFuelCauldronBlock.clearSpent(level, EnhancedPlasmaJets.basePos(jet));
        }
    }
}
