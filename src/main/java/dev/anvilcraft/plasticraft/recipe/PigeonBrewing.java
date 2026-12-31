package dev.anvilcraft.plasticraft.recipe;

import dev.anvilcraft.pigeonplus.block.BlenderBlock;
import dev.anvilcraft.pigeonplus.event.BrewingBlender;
import dev.anvilcraft.pigeonplus.fluid.PotionBrewingHelper;
import dev.anvilcraft.pigeonplus.util.HeaterCompat;
import dev.anvilcraft.plasticraft.entity.PlasticCauldronWorkBlockFinder;
import dev.anvilcraft.plasticraft.entity.UniversalPlasticEntity;
import dev.anvilcraft.plasticraft.molding.product.PlasticCauldronLayout;
import dev.dubhe.anvilcraft.api.recipe.CauldronProcessing;
import dev.dubhe.anvilcraft.block.entity.BurningHeaterBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;

/** 塑料锅按碰撞瞬间的底面查找设备，单次撞击只酿造一批。 */
final class PigeonBrewing {
    private static final int BULK_AMOUNT = 8000;
    private static final int FUEL_COST_TICKS = 240 * 20;

    private PigeonBrewing() {
    }

    static boolean isWorkingBlender(BlockState state) {
        return state.getBlock() instanceof BlenderBlock && state.getValue(BlenderBlock.WORKING);
    }

    static boolean tryBrew(ServerLevel level, UniversalPlasticEntity pot, Vec3 position) {
        var fluids = pot.getMoldedFluidHandler();
        var layers = fluids.copyFluids();
        if (layers.isEmpty()) {
            return false;
        }
        boolean bulk = pot.plasticraft$cauldronLayout() == PlasticCauldronLayout.LARGE;
        boolean stirring = false;
        boolean electricHeat = false;
        BurningHeaterBlockEntity burner = null;
        for (BlockPos pos : PlasticCauldronWorkBlockFinder.findWorkBlockPositions(pot, position)) {
            if (!level.hasChunkAt(pos)) {
                continue;
            }
            stirring |= BrewingBlender.hasBrewingBlenderBelow(level, pos.above());
            if (bulk && !electricHeat) {
                var state = level.getBlockState(pos);
                if (HeaterCompat.isHeatingElectricBlender(state)
                    || CauldronProcessing.matches(CauldronProcessing.SUPER_HEATING, state)) {
                    if (level.getBlockEntity(pos) instanceof BurningHeaterBlockEntity heater) {
                        burner = heater;
                    } else {
                        electricHeat = true;
                    }
                }
            }
            if (stirring && (!bulk || electricHeat)) {
                break;
            }
        }
        if (!stirring || (bulk && !electricHeat && burner == null)) {
            return false;
        }
        // 落砧流程会按槽限制加工预算，酿造要让鸽+ 从全部输入槽中选择优先级最高的材料。
        var input = pot.getMoldedItemHandler().inputView();
        for (FluidStack stored : layers) {
            var contents = PotionBrewingHelper.resolveContents(stored);
            if (contents == null) {
                continue;
            }
            var selection = PotionBrewingHelper.select(level, contents, input);
            int amount = bulk ? Math.min(stored.getAmount(), BULK_AMOUNT) : stored.getAmount();
            if (selection == null || !PotionBrewingHelper.brew(fluids, input, stored, selection, amount)) {
                continue;
            }
            if (!electricHeat && burner != null) {
                burner.consumeBurnTime(FUEL_COST_TICKS);
            }
            level.playSound(null, BlockPos.containing(position), SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 1, 1);
            return true;
        }
        return false;
    }
}
