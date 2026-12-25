package dev.anvilcraft.plasticraft.recipe;

import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.init.PlasticraftRecipeTypes;
import dev.anvilcraft.plasticraft.vapor.LargeCauldronVaporHost;
import dev.anvilcraft.plasticraft.vapor.VaporAction;
import dev.anvilcraft.plasticraft.vapor.VaporStack;
import dev.anvilcraft.plasticraft.vapor.VaporizationContext;
import dev.anvilcraft.plasticraft.vapor.VaporizationManager;
import dev.anvilcraft.plasticraft.vapor.VaporizationOffer;
import dev.anvilcraft.plasticraft.vapor.VaporizationSource;
import dev.dubhe.anvilcraft.block.entity.LargeCauldronBlockEntity;
import dev.dubhe.anvilcraft.recipe.component.HasCauldronSimple;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** 把塑料工艺喷流配方接到气化源协议。 */
public final class PlasmaJetVaporizationSource implements VaporizationSource {
    public static final PlasmaJetVaporizationSource INSTANCE = new PlasmaJetVaporizationSource();
    public static final Identifier ID = AnvilcraftPlasticraft.of("plasma_jets");

    private PlasmaJetVaporizationSource() {
    }

    @Override
    public Identifier id() {
        return ID;
    }

    @Override
    public int priority() {
        return 100;
    }

    @Override
    public @Nullable VaporizationOffer createOffer(
        VaporizationContext context,
        FluidStack availableInput,
        int maxVapor
    ) {
        if (VaporizationManager.findConsumer(context) == null
            && CondenserTowerProcess.isPhysicalOutletBlocked(context)) {
            return null;
        }
        int inputRate = CondenserTowerProcess.getVaporizationRateBelow(
            context.level(),
            context.cauldronPos()
        );
        if (inputRate <= 0) return null;

        List<RecipeHolder<PlasmaJetBlastingRecipe>> recipes = new ArrayList<>(
            context.level().recipeAccess().recipeMap().byType(
                PlasticraftRecipeTypes.PLASMA_JET_BLASTING_TYPE.get()
            )
        );
        recipes.sort(Comparator.comparingInt(
            (RecipeHolder<PlasmaJetBlastingRecipe> holder) -> holder.value().priority()
        ).reversed());
        for (RecipeHolder<PlasmaJetBlastingRecipe> holder : recipes) {
            PlasmaJetBlastingRecipe recipe = holder.value();
            if (!CondenserTowerProcess.isDirectVaporizationRecipe(recipe)) continue;
            HasCauldronSimple definition = recipe.getHasCauldron();
            PlasmaJetBlastingRecipe.GasOutput gas = recipe.gasOutput().orElse(null);
            if (definition.consume() <= 0 || gas != null && gas.amount() <= 0) {
                continue;
            }
            if (!definition.hasFluid() || !definition.fluid().test(availableInput)) continue;
            int divisor = gas == null ? definition.consume() : greatestCommonDivisor(definition.consume(), gas.amount());
            List<FluidStack> liquids = definition.transforms().isEmpty() ? List.of()
                : definition.transforms().stream().map(template -> template.create()).toList();
            if (!liquids.isEmpty() && liquids.stream().anyMatch(FluidStack::isEmpty)) {
                continue;
            }
            // 气体和每种副产物必须同时是整数毫桶，避免小流量下逐刻舍入损失。
            for (var liquid : liquids) {
                divisor = greatestCommonDivisor(divisor, liquid.getAmount());
            }
            int inputUnit = definition.consume() / divisor;
            int outputUnit = gas == null ? 0 : gas.amount() / divisor;
            int units = Math.min(
                Math.min(availableInput.getAmount(), inputRate) / inputUnit,
                outputUnit == 0 ? Integer.MAX_VALUE : maxVapor / outputUnit
            );
            for (var liquid : liquids) {
                units = Math.min(units, Integer.MAX_VALUE / (liquid.getAmount() / divisor));
            }
            if (units <= 0) {
                continue;
            }
            var outputId = gas == null ? VaporStack.EMPTY.type() : CondenserGas.canonicalize(gas.id());
            if (outputId == null || gas != null && !CondenserGas.isGas(outputId)) {
                continue;
            }
            if (liquids.isEmpty()) {
                return new VaporizationOffer(
                    availableInput.copyWithAmount(units * inputUnit), new VaporStack(outputId, units * outputUnit)
                );
            }
            // 整层耗尽时可多腾出一个槽，先试最大值，再在保留原料的范围内二分查找可容纳的整批数。
            int low = 1;
            int high = units;
            @Nullable VaporizationOffer best = null;
            while (low <= high) {
                int batches = high == units ? units : low + (high - low) / 2;
                List<FluidStack> outputs = new ArrayList<>(liquids.size());
                for (var liquid : liquids) {
                    outputs.add(liquid.copyWithAmount(batches * (liquid.getAmount() / divisor)));
                }
                var offer = new VaporizationOffer(availableInput.copyWithAmount(batches * inputUnit),
                    new VaporStack(outputId, batches * outputUnit), outputs);
                if (context.cauldron().vaporize(offer, IFluidHandler.FluidAction.SIMULATE)) {
                    best = offer;
                    low = batches + 1;
                } else {
                    high = batches - 1;
                }
            }
            if (best != null) {
                return best;
            }
        }
        return null;
    }

    private static int greatestCommonDivisor(int first, int second) {
        while (second != 0) {
            int remainder = first % second;
            first = second;
            second = remainder;
        }
        return first;
    }

    @Override
    public void commit(VaporizationContext context, VaporizationOffer offer) {
        if (offer.output().isEmpty()) {
            return;
        }
        LargeCauldronBlockEntity cauldron = LargeCauldronVaporHost.unwrap(context.cauldron());
        if (cauldron == null) {
            return;
        }
        // 限流只让多余原料留在锅内，封顶且储存已满时才会熄灭喷流。
        var consumer = VaporizationManager.findConsumer(context);
        if (consumer != null && offer.output().amount() == consumer.intakeLimit(context)
            && FluidStack.isSameFluidSameComponents(context.topFluid(), offer.input())
            && CondenserTowerProcess.getVaporizationRateBelow(context.level(), context.cauldronPos()) > offer.input().getAmount()) {
            CondenserTowerProcess.emitPressurizedVaporParticles(context.level(), cauldron, offer.input());
        }
        Identifier vaporType = CondenserGas.canonicalize(offer.output().type());
        if (CondenserGas.GASEOUS_EXPERIENCE.equals(vaporType)) {
            CondenserTowerProcess.emitLargeCauldronExperienceVaporParticles(
                context.level(),
                CondenserTowerProcess.largeCauldronSurface(cauldron),
                offer.input().getAmount()
            );
        } else {
            CondenserTowerProcess.emitLargeCauldronVaporParticles(
                context.level(),
                CondenserTowerProcess.largeCauldronSurface(cauldron),
                offer.input().getAmount(),
                offer.input()
            );
        }
    }

    @Override
    public void release(VaporizationContext context, VaporizationOffer offer, VaporStack excess) {
        CondenserTowerProcess.releaseEscapingVapor(context, excess, offer.input());
    }
}
