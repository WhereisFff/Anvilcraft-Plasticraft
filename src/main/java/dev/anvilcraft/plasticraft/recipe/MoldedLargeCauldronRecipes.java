package dev.anvilcraft.plasticraft.recipe;

import dev.anvilcraft.lib.v2.recipe.InWorldRecipe;
import dev.anvilcraft.lib.v2.recipe.event.InWorldRecipeCommittedEvent;
import dev.anvilcraft.lib.v2.recipe.event.InWorldRecipeEvent;
import dev.anvilcraft.lib.v2.recipe.util.InWorldRecipeContext;
import dev.anvilcraft.plasticraft.entity.MoldedLargeCauldronInteraction;
import dev.anvilcraft.plasticraft.entity.PlasticCauldronWorkBlockFinder;
import dev.anvilcraft.plasticraft.entity.UniversalPlasticEntity;
import dev.dubhe.anvilcraft.AnvilCraft;
import dev.dubhe.anvilcraft.api.fluid.LargeCauldronFluidHandler;
import dev.dubhe.anvilcraft.api.recipe.CauldronProcessing;
import dev.dubhe.anvilcraft.block.GiantAnvilBlock;
import dev.dubhe.anvilcraft.block.entity.BurningHeaterBlockEntity;
import dev.dubhe.anvilcraft.init.recipe.ModRecipeTypes;
import dev.dubhe.anvilcraft.recipe.FluidMixingRecipe;
import dev.dubhe.anvilcraft.recipe.LiquidEnchantmentCauldronRecipe;
import dev.dubhe.anvilcraft.recipe.anvil.outcome.DamageAnvil;
import dev.dubhe.anvilcraft.recipe.anvil.wrap.ItemCompressRecipe;
import dev.dubhe.anvilcraft.recipe.anvil.wrap.SuperHeatingRecipe;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** 本体大锅的九组调度，工作方块位置由塑料锅的实际底面提供。 */
public final class MoldedLargeCauldronRecipes {
    private MoldedLargeCauldronRecipes() {
    }

    public static boolean process(ServerLevel level, FallingBlockEntity anvil, UniversalPlasticEntity pot, Vec3 position) {
        List<BlockPos> helpers = PlasticCauldronWorkBlockFinder.findWorkBlockPositions(pot, position).stream()
            .filter(level::hasChunkAt).filter(pos -> activeHelper(level.getBlockState(pos))).toList();
        List<Pass> passes = helpers.isEmpty() ? List.of(Pass.ALL) : List.of(Pass.NON_COMPRESSION, Pass.COMPRESSION);
        CauldronRecipeIndex recipes = CauldronRecipeIndex.get(level);
        var input = pot.getMoldedItemHandler().inputView();
        var output = pot.getMoldedItemHandler().outputView();
        List<FluidStack> initialFluids = pot.getMoldedFluidHandler().copyFluids();
        List<Integer> initialOutputs = occupied(output);
        Set<Integer> specialSlots = new HashSet<>();
        int limit = AnvilCraft.CONFIG.machines.largeCauldronMaxProcessEfficiency;
        int processed = 0;
        boolean damaged = false;
        if (!initialFluids.isEmpty()) {
            for (int slot = 0; slot < input.getSlots() && processed < limit; slot++) {
                if (enchant(level, pot, slot, helpers)) {
                    specialSlots.add(slot);
                    processed++;
                }
            }
        }
        for (Pass pass : passes) {
            while (processed < limit) {
                boolean progress = false;
                for (int slot : orderedSlots(input, recipes, pass, specialSlots)) {
                    Execution result = group(level, anvil, pot, position, helpers, recipes, slot, false, pass);
                    if (!result.executed()) {
                        continue;
                    }
                    damaged |= result.damaged();
                    processed++;
                    progress = true;
                    // 原料分布不能压过配方优先级，每成功一组都重新排序。
                    break;
                }
                if (!progress) {
                    break;
                }
            }
        }
        for (Pass pass : passes) {
            for (int slot : initialOutputs) {
                if (processed >= limit) {
                    break;
                }
                Execution result = group(level, anvil, pot, position, helpers, recipes, slot, true, pass);
                if (!result.executed()) {
                    continue;
                }
                damaged |= result.damaged();
                processed++;
            }
        }
        pot.selectLargeRecipeInput(-1, false);
        if (sameFluids(initialFluids, pot.getMoldedFluidHandler().copyFluids())) {
            while (processed < limit) {
                if (mix(level, pot)) {
                    processed++;
                    continue;
                }
                boolean progress = false;
                for (BlockPos cell : cells(pot, position, helpers, -1)) {
                    Execution result = one(level, anvil, pot, cell, recipes, ItemStack.EMPTY, Pass.NON_COMPRESSION);
                    if (!result.executed()) {
                        continue;
                    }
                    damaged |= result.damaged();
                    processed++;
                    progress = true;
                    break;
                }
                if (!progress) {
                    break;
                }
            }
        }
        return damaged;
    }

    private static Execution group(
        ServerLevel level, FallingBlockEntity anvil, UniversalPlasticEntity pot, Vec3 position,
        List<BlockPos> helpers, CauldronRecipeIndex recipes, int slot, boolean outputs, Pass pass
    ) {
        var source = outputs ? pot.getMoldedItemHandler().outputView() : pot.getMoldedItemHandler().inputView();
        if (source.getStackInSlot(slot).isEmpty()) {
            return Execution.EMPTY;
        }
        for (BlockPos cell : cells(pot, position, helpers, outputs ? -1 : slot)) {
            pot.selectLargeRecipeInput(slot, outputs);
            try {
                int budget = source.getStackInSlot(slot).getMaxStackSize();
                int consumed = 0;
                boolean executed = false;
                boolean damaged = false;
                while (consumed < budget) {
                    ItemStack stack = pot.getInput().getStackInSlot(0).copy();
                    if (stack.isEmpty()) {
                        break;
                    }
                    Execution result = one(level, anvil, pot, cell, recipes, stack, pass);
                    if (!result.executed()) {
                        break;
                    }
                    executed = true;
                    damaged |= result.damaged();
                    int used = stack.getCount() - pot.getInput().getStackInSlot(0).getCount();
                    if (used <= 0) {
                        break;
                    }
                    consumed += used;
                }
                if (executed) {
                    return new Execution(true, damaged);
                }
            } finally {
                pot.selectLargeRecipeInput(-1, false);
            }
        }
        return Execution.EMPTY;
    }

    private static Execution one(
        ServerLevel level, FallingBlockEntity anvil, UniversalPlasticEntity pot, BlockPos cell,
        CauldronRecipeIndex recipes, ItemStack stack, Pass pass
    ) {
        CauldronImpactRecipeProcessor.beginTargetedRecipe(pot, cell);
        try {
            InWorldRecipeContext context = null;
            for (var candidate : recipes.candidates(stack)) {
                var holder = candidate.holder();
                InWorldRecipe recipe = holder.value();
                if (pass.rejects(recipe) || !candidate.matches(stack)) {
                    continue;
                }
                if (context == null) {
                    context = new InWorldRecipeContext(level, cell.getCenter().add(0, 0.5, 0), anvil);
                }
                if (!recipe.matches(context, level)) {
                    continue;
                }
                recipe.assemble(context, level.registryAccess());
                if (!MoldedLargeCauldronFluidRecipes.prepare(context, pot)) {
                    context.invalidate();
                    context = null;
                    continue;
                }
                NeoForge.EVENT_BUS.post(new InWorldRecipeEvent(recipe.getType(), holder.id(), recipe, context));
                long batchId = context.getBatchId();
                InWorldRecipeContext committed = context;
                context.afterCommit(() -> NeoForge.EVENT_BUS.post(new InWorldRecipeCommittedEvent(
                    recipe.getType(), holder.id(), recipe, committed, batchId
                )));
                boolean damaged = context.get(DamageAnvil.DAMAGE_ANVIL);
                boolean suppress = GiantAnvilBlock.SUPPRESS_DROPS.get();
                GiantAnvilBlock.SUPPRESS_DROPS.set(true);
                try {
                    context.accept();
                } finally {
                    GiantAnvilBlock.SUPPRESS_DROPS.set(suppress);
                }
                return new Execution(true, damaged);
            }
            return Execution.EMPTY;
        } finally {
            CauldronImpactRecipeProcessor.finishTargetedRecipe();
        }
    }

    private static List<BlockPos> cells(UniversalPlasticEntity pot, Vec3 position, List<BlockPos> helpers, int slot) {
        if (helpers.isEmpty()) {
            return List.of(CauldronImpactRecipeProcessor.defaultRecipePotCell(pot, position));
        }
        Vec3 input = MoldedLargeCauldronInteraction.inputPosition(pot, slot).add(position.subtract(pot.position()));
        return helpers.stream().sorted(Comparator.comparingDouble(pos -> pos.getCenter().distanceToSqr(input)))
            .map(BlockPos::above).toList();
    }

    private static boolean activeHelper(BlockState state) {
        return CauldronProcessing.isActive(state)
            || ModList.get().isLoaded("anvilcraft_pigeon_plus") && PigeonBrewing.isWorkingBlender(state);
    }

    private static boolean heating(BlockState state) {
        return CauldronProcessing.matches(CauldronProcessing.SUPER_HEATING, state);
    }

    private static List<Integer> orderedSlots(
        IItemHandler input, CauldronRecipeIndex recipes, Pass pass, Set<Integer> specialSlots
    ) {
        List<Integer> slots = new ArrayList<>();
        int[] priorities = new int[input.getSlots()];
        for (int slot = 0; slot < input.getSlots(); slot++) {
            ItemStack stack = input.getStackInSlot(slot);
            if (stack.isEmpty() || specialSlots.contains(slot)) {
                continue;
            }
            // 候选沿用注册表优先级顺序，首个匹配原料的配方确定本槽的排序。
            for (var candidate : recipes.candidates(stack)) {
                var recipe = candidate.holder().value();
                if (!pass.rejects(recipe) && candidate.matches(stack)) {
                    priorities[slot] = recipe.priority();
                    slots.add(slot);
                    break;
                }
            }
        }
        slots.sort(Comparator.comparingInt((Integer slot) -> priorities[slot]).reversed());
        return slots;
    }

    private static List<Integer> occupied(IItemHandler handler) {
        List<Integer> result = new ArrayList<>();
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            if (!handler.getStackInSlot(slot).isEmpty()) {
                result.add(slot);
            }
        }
        return result;
    }

    private static boolean enchant(ServerLevel level, UniversalPlasticEntity pot, int slot, List<BlockPos> helpers) {
        var input = pot.getMoldedItemHandler().inputView();
        ItemStack starting = input.getStackInSlot(slot);
        if (starting.isEmpty()) {
            return false;
        }
        int consumed = 0;
        int budget = starting.getMaxStackSize();
        while (consumed < budget) {
            BlockPos heater = null;
            if (starting.is(Items.LAPIS_LAZULI) && !helpers.isEmpty()) {
                Vec3 center = MoldedLargeCauldronInteraction.inputPosition(pot, slot);
                heater = helpers.stream().filter(pos -> heating(level.getBlockState(pos)))
                    .min(Comparator.comparingDouble(pos -> pos.getCenter().distanceToSqr(center))).orElse(null);
            }
            ItemStack stack = input.getStackInSlot(slot);
            if (stack.isEmpty()) {
                break;
            }
            var matched = LiquidEnchantmentCauldronRecipe.match(pot.getMoldedFluidHandler().copyFluids(), stack, heater != null);
            if (matched.isEmpty()) {
                break;
            }
            LiquidEnchantmentCauldronRecipe.Result result = matched.orElseThrow();
            if (result.itemCost() <= 0 || result.itemCost() > budget - consumed) {
                break;
            }
            if (!ItemHandlerHelper.insertItem(pot.getMoldedItemHandler().outputView(), result.itemResult(), true).isEmpty()) {
                break;
            }
            pot.getMoldedFluidHandler().setFluids(result.fluids());
            input.extractItem(slot, result.itemCost(), false);
            ItemHandlerHelper.insertItem(pot.getMoldedItemHandler().outputView(), result.itemResult(), false);
            if (result.consumesHeat() && heater != null && level.getBlockEntity(heater) instanceof BurningHeaterBlockEntity burning) {
                burning.consumeBurnTime(SuperHeatingRecipe.ConsumeFuel.FUEL_COST_TICKS);
            }
            consumed += result.itemCost();
        }
        return consumed > 0;
    }

    private static boolean mix(ServerLevel level, UniversalPlasticEntity pot) {
        List<FluidStack> stored = pot.getMoldedFluidHandler().copyFluids();
        if (stored.isEmpty()) {
            return false;
        }
        for (RecipeHolder<FluidMixingRecipe> holder : level.getRecipeManager().getAllRecipesFor(ModRecipeTypes.FLUID_MIXING_TYPE.get())) {
            FluidMixingRecipe recipe = holder.value();
            int batches = recipe.getMaximumBatches(stored);
            if (batches <= 0) {
                continue;
            }
            List<FluidStack> mixed = null;
            if (recipe.consumesMaximum()) {
                int low = 1;
                int high = batches;
                while (low <= high) {
                    int mid = low + (high - low) / 2;
                    List<FluidStack> candidate = mixFluids(recipe, stored, mid);
                    if (candidate == null) {
                        high = mid - 1;
                    } else {
                        mixed = candidate;
                        low = mid + 1;
                    }
                }
            } else {
                mixed = mixFluids(recipe, stored, 1);
            }
            if (mixed == null) {
                continue;
            }
            IItemHandler output = pot.getMoldedItemHandler().outputView();
            ItemStackHandler simulated = new ItemStackHandler(output.getSlots()) {
                @Override
                public boolean isItemValid(int slot, ItemStack stack) {
                    return output.isItemValid(slot, stack);
                }
            };
            for (int slot = 0; slot < output.getSlots(); slot++) {
                simulated.setStackInSlot(slot, output.getStackInSlot(slot).copy());
            }
            List<ItemStack> results = new ArrayList<>();
            for (ItemStack stack : recipe.getItemResults()) {
                results.add(PlasticMeltRecipeColor.mixedOutput(stack, stored, mixed));
            }
            boolean fits = true;
            for (ItemStack result : results) {
                if (!ItemHandlerHelper.insertItem(simulated, result, false).isEmpty()) {
                    fits = false;
                    break;
                }
            }
            if (!fits) {
                continue;
            }
            pot.getMoldedFluidHandler().setFluids(mixed);
            for (ItemStack result : results) {
                ItemHandlerHelper.insertItem(output, result, false);
            }
            return true;
        }
        return false;
    }

    private static @Nullable List<FluidStack> mixFluids(FluidMixingRecipe recipe, List<FluidStack> stored, int batches) {
        var remaining = recipe.consume(stored, batches);
        var results = recipe.getFluidResults(batches);
        if (remaining.isEmpty() || results.isEmpty()) {
            return null;
        }
        LargeCauldronFluidHandler simulated = new LargeCauldronFluidHandler(() -> {});
        simulated.setFluids(remaining.orElseThrow());
        for (FluidStack result : results.orElseThrow()) {
            if (simulated.fill(result.copy(), IFluidHandler.FluidAction.EXECUTE) != result.getAmount()) {
                return null;
            }
        }
        return simulated.copyFluids();
    }

    private static boolean sameFluids(List<FluidStack> first, List<FluidStack> second) {
        if (first.size() != second.size()) {
            return false;
        }
        for (int index = 0; index < first.size(); index++) {
            if (!FluidStack.matches(first.get(index), second.get(index))) {
                return false;
            }
        }
        return true;
    }

    private enum Pass {
        ALL, NON_COMPRESSION, COMPRESSION;

        private boolean rejects(InWorldRecipe recipe) {
            return this == NON_COMPRESSION && recipe instanceof ItemCompressRecipe
                || this == COMPRESSION && !(recipe instanceof ItemCompressRecipe);
        }
    }

    private record Execution(boolean executed, boolean damaged) {
        private static final Execution EMPTY = new Execution(false, false);
    }
}
