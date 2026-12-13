package dev.anvilcraft.plasticraft.recipe;

import dev.anvilcraft.lib.v2.recipe.util.InWorldRecipeContext;
import dev.anvilcraft.lib.v2.recipe.util.InWorldRecipeData;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.block.UniversalPlasticMeltCauldronBlock;
import dev.anvilcraft.plasticraft.item.PlasticMeltColor;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.entity.PlasticCauldron;
import dev.dubhe.anvilcraft.api.fluid.LargeCauldronFluidHandler;
import dev.dubhe.anvilcraft.api.fluid.network.FluidContainerLookup;
import dev.dubhe.anvilcraft.block.entity.LargeCauldronBlockEntity;
import dev.dubhe.anvilcraft.recipe.anvil.predicate.block.HasCauldron;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 在一次世界内配方中传递熔体的源颜色和染料目标色。 */
public final class PlasticMeltRecipeColor {
    private static final InWorldRecipeData<Map<Long, State>> DATA = InWorldRecipeData.of(
        AnvilcraftPlasticraft.of("plastic_melt_recipe_color"),
        (context, key) -> new HashMap<>()
    );

    private PlasticMeltRecipeColor() {
    }

    public static void captureCauldron(InWorldRecipeContext context, HasCauldron predicate) {
        BlockPos pos = BlockPos.containing(context.getPos().add(predicate.offset()));
        var level = context.getLevel();
        var cauldron = targetAt(context, pos) == null ? LargeCauldronBlockEntity.getMain(level, pos, level.getBlockState(pos)) : null;
        int source = -1;
        FluidStack melt;
        if (cauldron != null) {
            List<FluidStack> layers = cauldron.getFluids().copyFluids();
            source = MoldedLargeCauldronFluidRecipes.sourceLayer(layers, predicate);
            if (source < 0) {
                return;
            }
            melt = layers.get(source);
        } else {
            var handler = fluidHandler(context, pos);
            if (handler == null) {
                return;
            }
            melt = findMelt(handler);
        }
        PlasticMaterial material = PlasticMaterial.fromMelt(melt).orElse(null);
        if (material == null) {
            return;
        }
        State state = state(context);
        state.cauldronPos = pos;
        state.sourceColor = colorAt(context, pos, melt);
        state.material = material;
        state.dyeLayer = predicate.consume() == 0 && predicate.transforms().isEmpty() ? source : -1;
        if (!state.scheduled) {
            state.scheduled = true;
            context.afterCommit(() -> apply(context, state));
        }
    }

    static void captureLayer(InWorldRecipeContext context, FluidStack melt) {
        state(context).sourceColor = PlasticMeltColor.get(melt);
    }

    static @Nullable DyeColor dye(InWorldRecipeContext context) {
        return state(context).dyeColor;
    }

    public static boolean canDyeLargeCauldron(InWorldRecipeContext context, DyeColor color) {
        var level = context.getLevel();
        for (var predicate : context.getStack()) {
            if (!(predicate instanceof HasCauldron check) || check.consume() != 0 || !check.transforms().isEmpty()) {
                continue;
            }
            BlockPos pos = BlockPos.containing(context.getPos().add(check.offset()));
            var cauldron = LargeCauldronBlockEntity.getMain(level, pos, level.getBlockState(pos));
            if (cauldron != null) {
                var layers = cauldron.getFluids().copyFluids();
                int index = MoldedLargeCauldronFluidRecipes.sourceLayer(layers, check);
                return index >= 0 && recolorLayer(layers, index, color);
            }
        }
        return true;
    }

    /** 只修改传入的模拟液层，供实体锅、本体锅和配方预览共用。 */
    public static boolean recolorLayer(List<FluidStack> fluids, int layer, DyeColor color) {
        FluidStack stored = fluids.get(layer);
        if (!PlasticMaterial.isMelt(stored)) {
            return false;
        }
        if (PlasticMeltColor.get(stored) == color) {
            // 同色层不能重复消耗染料，仍可合并另一层同材质的熔体。
            int other = 0;
            while (other < fluids.size()
                && (!fluids.get(other).is(stored.getFluid()) || PlasticMeltColor.get(fluids.get(other)) == color)) {
                other++;
            }
            if (other == fluids.size()) {
                return false;
            }
            layer = other;
            stored = fluids.get(layer);
        }
        FluidStack colored = stored.copy();
        PlasticMeltColor.set(colored, color);
        for (int index = 0; index < fluids.size(); index++) {
            if (index == layer || !FluidStack.isSameFluidSameComponents(fluids.get(index), colored)) {
                continue;
            }
            long total = (long) fluids.get(index).getAmount() + colored.getAmount();
            if (total > LargeCauldronFluidHandler.tankCapacity()) {
                return false;
            }
            colored.setAmount((int) total);
            fluids.set(index, FluidStack.EMPTY);
            break;
        }
        fluids.set(layer, colored);
        return true;
    }

    /** 对照提交前后的液层，取真正参与反应的那一份熔体的颜色。 */
    public static ItemStack mixedOutput(ItemStack result, List<FluidStack> before, List<FluidStack> after) {
        ItemStack output = result.copy();
        var material = PlasticMaterial.fromGranule(output).orElse(null);
        if (material == null || !material.supportsDyeing()) {
            return output;
        }
        for (FluidStack source : before) {
            if (!source.is(material.melt())) {
                continue;
            }
            int retained = 0;
            for (FluidStack remaining : after) {
                if (FluidStack.isSameFluidSameComponents(remaining, source)) {
                    retained = remaining.getAmount();
                    break;
                }
            }
            if (retained < source.getAmount()) {
                PlasticMeltColor.set(output, PlasticMeltColor.get(source));
                break;
            }
        }
        return output;
    }

    public static void captureDye(InWorldRecipeContext context, DyeColor color) {
        state(context).dyeColor = color;
    }

    public static DyeColor resultColor(InWorldRecipeContext context) {
        State state = state(context);
        return state.dyeColor == null ? state.sourceColor : state.dyeColor;
    }

    private static State state(InWorldRecipeContext context) {
        // 一次上下文可规划多批配方，染料颜色只属于本批，提交回调也必须持有本批状态。
        return context.computeIfAbsent(DATA).computeIfAbsent(context.getBatchId(), ignored -> new State());
    }

    private static void apply(InWorldRecipeContext context, State data) {
        if (data.dyeColor == null || data.cauldronPos == null || data.material == null) {
            return;
        }
        BlockPos pos = data.cauldronPos;
        PlasticCauldron target = targetAt(context, pos);
        if (target != null) {
            recolorFirstMelt(target.getFluidHandler(), data.material, data.dyeColor);
            return;
        }
        BlockState blockState = context.getLevel().getBlockState(pos);
        if (data.material.supportsDyeing()
            && PlasticMaterial.fromMeltCauldron(blockState).filter(data.material::equals).isPresent()
            && blockState.hasProperty(UniversalPlasticMeltCauldronBlock.COLOR)) {
            context.getLevel().setBlock(
                pos,
                blockState.setValue(UniversalPlasticMeltCauldronBlock.COLOR, data.dyeColor),
                Block.UPDATE_CLIENTS
            );
            return;
        }
        var cauldron = LargeCauldronBlockEntity.getMain(context.getLevel(), pos, blockState);
        if (cauldron != null) {
            List<FluidStack> fluids = new ArrayList<>(cauldron.getFluids().copyFluids());
            if (data.dyeLayer >= 0 && data.dyeLayer < fluids.size()
                && fluids.get(data.dyeLayer).is(data.material.melt())
                && recolorLayer(fluids, data.dyeLayer, data.dyeColor)) {
                cauldron.getFluids().setFluids(fluids);
            }
            return;
        }
        IFluidHandler handler = fluidHandler(context, pos);
        if (handler != null) recolorFirstMelt(handler, data.material, data.dyeColor);
    }

    private static @Nullable IFluidHandler fluidHandler(InWorldRecipeContext context, BlockPos pos) {
        PlasticCauldron target = targetAt(context, pos);
        if (target != null) {
            return target.getFluidHandler();
        }
        FluidContainerLookup.Result result = FluidContainerLookup.find(context.getLevel(), pos, null);
        return result == null ? null : result.handler();
    }

    private static @Nullable PlasticCauldron targetAt(InWorldRecipeContext context, BlockPos pos) {
        PlasticCauldron target = CauldronImpactRecipeProcessor.activeRecipeTarget();
        return target != null && target.level() == context.getLevel()
            && pos.equals(CauldronImpactRecipeProcessor.activeRecipeTargetCell()) ? target : null;
    }

    private static DyeColor colorAt(InWorldRecipeContext context, BlockPos pos, FluidStack melt) {
        if (targetAt(context, pos) != null) {
            return PlasticMeltColor.get(melt);
        }
        BlockState state = context.getLevel().getBlockState(pos);
        if (state.hasProperty(UniversalPlasticMeltCauldronBlock.COLOR)
            && PlasticMaterial.fromMeltCauldron(state).isPresent()) {
            return state.getValue(UniversalPlasticMeltCauldronBlock.COLOR);
        }
        return PlasticMeltColor.get(melt);
    }

    private static FluidStack findMelt(IFluidHandler handler) {
        for (int tank = 0; tank < handler.getTanks(); tank++) {
            FluidStack fluid = handler.getFluidInTank(tank);
            if (PlasticMaterial.isMelt(fluid)) return fluid.copy();
        }
        return FluidStack.EMPTY;
    }

    private static FluidStack findMelt(IFluidHandler handler, PlasticMaterial material) {
        for (int tank = 0; tank < handler.getTanks(); tank++) {
            FluidStack fluid = handler.getFluidInTank(tank);
            if (fluid.is(material.melt())) return fluid.copy();
        }
        return FluidStack.EMPTY;
    }

    private static void recolorFirstMelt(IFluidHandler handler, PlasticMaterial material, DyeColor color) {
        FluidStack melt = findMelt(handler, material);
        if (melt.isEmpty()) return;
        FluidStack replacement = melt.copy();
        if (material.supportsDyeing()) PlasticMeltColor.set(replacement, color);
        FluidStack drained = handler.drain(melt, IFluidHandler.FluidAction.EXECUTE);
        if (drained.getAmount() != melt.getAmount()) {
            if (!drained.isEmpty()) handler.fill(drained, IFluidHandler.FluidAction.EXECUTE);
            return;
        }
        int filled = handler.fill(replacement, IFluidHandler.FluidAction.EXECUTE);
        if (filled != replacement.getAmount()) {
            if (filled > 0) handler.drain(replacement.copyWithAmount(filled), IFluidHandler.FluidAction.EXECUTE);
            handler.fill(drained, IFluidHandler.FluidAction.EXECUTE);
        }
    }

    private static final class State {
        private @Nullable BlockPos cauldronPos;
        private DyeColor sourceColor = DyeColor.WHITE;
        private @Nullable DyeColor dyeColor;
        private @Nullable PlasticMaterial material;
        private int dyeLayer = -1;
        private boolean scheduled;
    }
}
