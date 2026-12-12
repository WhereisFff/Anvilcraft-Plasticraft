package dev.anvilcraft.plasticraft.recipe;

import dev.anvilcraft.lib.v2.recipe.util.InWorldRecipeContext;
import dev.anvilcraft.lib.v2.recipe.util.InWorldRecipeData;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.block.UniversalPlasticMeltCauldronBlock;
import dev.anvilcraft.plasticraft.entity.PlasticCauldron;
import dev.anvilcraft.plasticraft.item.PlasticMeltColor;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.dubhe.anvilcraft.api.fluid.LargeCauldronFluidHandler;
import dev.dubhe.anvilcraft.api.fluid.network.FluidContainerLookup;
import dev.dubhe.anvilcraft.block.entity.LargeCauldronBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.fluid.FluidUtil;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.jspecify.annotations.Nullable;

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

    public static void captureCauldron(InWorldRecipeContext context, Vec3 offset) {
        BlockPos pos = BlockPos.containing(context.getPos().add(offset));
        ResourceHandler<FluidResource> handler = fluidHandler(context, pos);
        if (handler == null) return;
        FluidStack melt = findMelt(handler);
        if (melt.isEmpty()) return;
        PlasticMaterial material = PlasticMaterial.fromMelt(melt).orElse(null);
        if (material == null) return;
        State state = state(context);
        state.cauldronPos = pos;
        state.sourceColor = colorAt(context, pos, melt);
        state.material = material;
        state.hasMelt = true;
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

    static boolean recolorLayer(List<FluidStack> fluids, int layer, DyeColor color) {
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
        if (!data.hasMelt || data.dyeColor == null || data.cauldronPos == null || data.material == null) return;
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
        }
        if (context.getLevel().getBlockEntity(pos) instanceof LargeCauldronBlockEntity cauldron) {
            List<FluidStack> fluids = cauldron.getFluids().copyFluids();
            boolean changed = false;
            for (FluidStack fluid : fluids) {
                if (!fluid.is(data.material.melt())) continue;
                if (data.material.supportsDyeing()) PlasticMeltColor.set(fluid, data.dyeColor);
                changed = true;
            }
            if (changed) cauldron.getFluids().setFluids(fluids);
            return;
        }
        ResourceHandler<FluidResource> handler = fluidHandler(context, pos);
        if (handler != null) recolorFirstMelt(handler, data.material, data.dyeColor);
    }

    private static @Nullable ResourceHandler<FluidResource> fluidHandler(InWorldRecipeContext context, BlockPos pos) {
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

    private static FluidStack findMelt(ResourceHandler<FluidResource> handler) {
        for (int tank = 0; tank < handler.size(); tank++) {
            FluidStack fluid = FluidUtil.getStack(handler, tank);
            if (PlasticMaterial.isMelt(fluid)) return fluid.copy();
        }
        return FluidStack.EMPTY;
    }

    private static FluidStack findMelt(ResourceHandler<FluidResource> handler, PlasticMaterial material) {
        for (int tank = 0; tank < handler.size(); tank++) {
            FluidStack fluid = FluidUtil.getStack(handler, tank);
            if (fluid.is(material.melt())) return fluid.copy();
        }
        return FluidStack.EMPTY;
    }

    private static void recolorFirstMelt(ResourceHandler<FluidResource> handler, PlasticMaterial material, DyeColor color) {
        FluidStack melt = findMelt(handler, material);
        if (melt.isEmpty()) return;
        FluidStack replacement = melt.copy();
        if (material.supportsDyeing()) PlasticMeltColor.set(replacement, color);
        try (var tx = Transaction.openRoot()) {
            if (handler.extract(FluidResource.of(melt), melt.getAmount(), tx) == melt.getAmount()
                && handler.insert(FluidResource.of(replacement), replacement.getAmount(), tx) == replacement.getAmount()) {
                tx.commit();
            }
        }
    }

    private static final class State {
        private BlockPos cauldronPos;
        private DyeColor sourceColor = DyeColor.WHITE;
        private @Nullable DyeColor dyeColor;
        private PlasticMaterial material;
        private boolean hasMelt;
        private boolean scheduled;
    }
}
