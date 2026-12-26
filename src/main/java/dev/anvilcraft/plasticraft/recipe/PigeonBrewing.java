package dev.anvilcraft.plasticraft.recipe;

import dev.anvilcraft.pigeonplus.block.BlenderBlock;
import dev.anvilcraft.pigeonplus.event.BrewingBlender;
import dev.anvilcraft.pigeonplus.fluid.PotionBrewingHelper;
import dev.anvilcraft.pigeonplus.fluid.PotionFluidUtil;
import dev.anvilcraft.pigeonplus.init.AddonFluids;
import dev.anvilcraft.pigeonplus.util.HeaterCompat;
import dev.anvilcraft.plasticraft.entity.PlasticCauldronWorkBlockFinder;
import dev.anvilcraft.plasticraft.entity.UniversalPlasticEntity;
import dev.anvilcraft.plasticraft.molding.product.PlasticCauldronLayout;
import dev.dubhe.anvilcraft.api.fluid.LargeCauldronFluidHandler;
import dev.dubhe.anvilcraft.api.recipe.CauldronProcessing;
import dev.dubhe.anvilcraft.block.entity.BurningHeaterBlockEntity;
import dev.dubhe.anvilcraft.recipe.anvil.wrap.SuperHeatingRecipe;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;

import java.util.List;

/** 塑料锅按碰撞瞬间的底面查找设备，单次撞击只酿造一批。 */
final class PigeonBrewing {
    private static final int BULK_AMOUNT = 8000;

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
            var selection = PotionBrewingHelper.select(level.potionBrewing(), contents, input);
            int amount = bulk ? Math.min(stored.getAmount(), BULK_AMOUNT) : stored.getAmount();
            if (selection == null || !brew(pot, input, stored, selection, amount)) {
                continue;
            }
            if (!electricHeat && burner != null) {
                burner.consumeBurnTime(SuperHeatingRecipe.ConsumeFuel.FUEL_COST_TICKS);
            }
            level.playSound(null, BlockPos.containing(position), SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 1, 1);
            return true;
        }
        return false;
    }

    private static boolean brew(
        UniversalPlasticEntity pot, IItemHandler input, FluidStack stored, PotionBrewingHelper.Selection selection, int amount
    ) {
        FluidStack product = PotionFluidUtil.withContents(new FluidStack(AddonFluids.POTION.get(), amount), selection.result());
        var fluids = pot.getMoldedFluidHandler();
        List<FluidStack> result = List.of(product);
        if (pot.plasticraft$cauldronLayout() == PlasticCauldronLayout.LARGE) {
            // 先在副本上验证分层容量，避免新药水装不下时改变原液层顺序。
            var simulated = new LargeCauldronFluidHandler(() -> {});
            simulated.setFluids(fluids.copyFluids());
            var drained = simulated.drainStoredFluid(stored.copyWithAmount(amount), IFluidHandler.FluidAction.EXECUTE);
            if (drained.getAmount() != amount || simulated.fill(product, IFluidHandler.FluidAction.EXECUTE) != amount) {
                return false;
            }
            result = simulated.copyFluids();
        }
        if (input.extractItem(selection.slot(), 1, false).isEmpty()) {
            return false;
        }
        fluids.setFluids(result);
        return true;
    }
}
