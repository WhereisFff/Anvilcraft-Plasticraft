package dev.anvilcraft.plasticraft.recipe;

import dev.anvilcraft.lib.v2.recipe.util.InWorldRecipeContext;
import dev.anvilcraft.lib.v2.recipe.util.InWorldRecipeData;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.entity.MoldedLargeCauldronInteraction;
import dev.anvilcraft.plasticraft.entity.UniversalPlasticEntity;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.dubhe.anvilcraft.api.fluid.LargeCauldronFluidHandler;
import dev.dubhe.anvilcraft.recipe.anvil.predicate.block.HasCauldron;
import net.minecraft.advancements.predicates.MinMaxBounds;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** 实体大锅的分层流体事务，保持与本体大锅相同的预检、快照、回滚和最终提交顺序。 */
public final class MoldedLargeCauldronFluidRecipes {
    private static final InWorldRecipeData<Map<UniversalPlasticEntity, State>> STATES = InWorldRecipeData.of(
        AnvilcraftPlasticraft.of("molded_large_cauldron_fluids"), (context, key) -> new IdentityHashMap<>()
    );
    private static final Identifier ACCEPTOR = AnvilcraftPlasticraft.of("molded_large_cauldron_fluids");

    private MoldedLargeCauldronFluidRecipes() {
    }

    public static @Nullable UniversalPlasticEntity target(InWorldRecipeContext context, HasCauldron predicate) {
        if (!(CauldronImpactRecipeProcessor.activeRecipeTarget() instanceof UniversalPlasticEntity pot)
            || !MoldedLargeCauldronInteraction.applies(pot) || pot.isRemoved() || pot.level() != context.getLevel()) return null;
        BlockPos position = BlockPos.containing(context.getPos().add(predicate.offset()));
        return position.equals(CauldronImpactRecipeProcessor.activeRecipeTargetCell()) ? pot : null;
    }

    public static boolean test(InWorldRecipeContext context, UniversalPlasticEntity pot, HasCauldron predicate) {
        if (predicate.consume() < 0 || predicate.consume() > LargeCauldronFluidHandler.tankCapacity()
            || predicate.chance() < 0 || predicate.chance() > 1
            || predicate.fluid().amount().flatMap(MinMaxBounds.Ints::max).map(max -> predicate.consume() > max).orElse(false)
            || predicate.ignited() && !pot.anvilcraft$isIgnited()) {
            return false;
        }
        return plan(state(context, pot).fluids, predicate) != null;
    }

    public static void snapshot(InWorldRecipeContext context, UniversalPlasticEntity pot, HasCauldron predicate) {
        State state = state(context, pot);
        Plan plan = plan(state.fluids, predicate);
        if (plan == null) {
            throw new IllegalStateException("Cauldron fluid reservation no longer matches " + pot.getUUID());
        }
        state.rollback.push(new Reservation(predicate, state.fluids, plan.source()));
        if (context.getLevel().getRandom().nextFloat() < predicate.chance()) {
            state.fluids = plan.fluids();
        }
    }

    public static void rollback(InWorldRecipeContext context, UniversalPlasticEntity pot) {
        State state = state(context, pot);
        state.fluids = state.rollback.pop().before();
    }

    public static void clear(InWorldRecipeContext context, UniversalPlasticEntity pot) {
        state(context, pot).rollback.clear();
    }

    public static void accept(InWorldRecipeContext context, UniversalPlasticEntity pot, HasCauldron predicate) {
        State state = state(context, pot);
        for (Reservation entry : state.rollback) {
            if (entry.predicate() == predicate && entry.source() >= 0) {
                FluidStack source = entry.before().get(entry.source());
                if (PlasticMaterial.isMelt(source)) {
                    PlasticMeltRecipeColor.captureLayer(context, source);
                    if (predicate.consume() == 0 && predicate.transforms().isEmpty()) {
                        state.dyeLayer = entry.source();
                    }
                }
                break;
            }
        }
        context.putAcceptor(ACCEPTOR, accepted -> {
            for (var entry : accepted.get(STATES).entrySet()) {
                State value = entry.getValue();
                if (!entry.getKey().isRemoved() && value.fluids != value.initial) {
                    entry.getKey().getMoldedFluidHandler().setFluids(value.fluids);
                }
            }
        });
    }

    // 染料的消耗收据要到全部谓词接受后才完整，此时仍可放弃整次提交。
    static boolean prepare(InWorldRecipeContext context, UniversalPlasticEntity pot) {
        State state = context.get(STATES).get(pot);
        if (state == null || state.dyeLayer < 0) {
            return true;
        }
        var color = PlasticMeltRecipeColor.dye(context);
        if (color == null) {
            return true;
        }
        List<FluidStack> updated = new ArrayList<>(state.fluids);
        if (!PlasticMeltRecipeColor.recolorLayer(updated, state.dyeLayer, color)) {
            return false;
        }
        state.fluids = updated;
        return true;
    }

    private static State state(InWorldRecipeContext context, UniversalPlasticEntity pot) {
        return context.computeIfAbsent(STATES).computeIfAbsent(pot, key -> new State(key.getMoldedFluidHandler().copyFluids()));
    }

    private static @Nullable Plan plan(List<FluidStack> fluids, HasCauldron predicate) {
        int source = -1;
        if (predicate.requiresEmptyCauldron()) {
            if (fluids.stream().anyMatch(fluid -> !fluid.isEmpty())) {
                return null;
            }
            source = 0;
        } else if (predicate.hasCheck()) {
            source = sourceLayer(fluids, predicate);
            if (source < 0) {
                return null;
            }
        }
        int amount = source < 0 ? 0 : fluids.get(source).getAmount();
        if (predicate.consume() > amount) {
            return null;
        }
        if (predicate.consume() == 0 && predicate.transforms().isEmpty()) {
            return new Plan(fluids, source);
        }
        // 液层只按索引替换，先前的列表可直接用于回滚和读取本次实际扣量的颜色。
        List<FluidStack> updated = new ArrayList<>(fluids);
        if (predicate.consume() > 0) {
            int remainder = amount - predicate.consume();
            updated.set(source, remainder == 0 ? FluidStack.EMPTY : fluids.get(source).copyWithAmount(remainder));
        }
        for (var template : predicate.transforms()) {
            FluidStack result = template.create();
            int target = -1;
            for (int index = 0; index < updated.size(); index++) {
                FluidStack stored = updated.get(index);
                if (FluidStack.isSameFluidSameComponents(stored, result)) {
                    target = index;
                    break;
                }
                if (target < 0 && stored.isEmpty()) {
                    target = index;
                }
            }
            if (target < 0) {
                return null;
            }
            long total = (long) result.getAmount() + updated.get(target).getAmount();
            if (total > LargeCauldronFluidHandler.tankCapacity()) {
                return null;
            }
            updated.set(target, result.copyWithAmount((int) total));
        }
        return new Plan(updated, source);
    }

    public static int sourceLayer(List<FluidStack> fluids, HasCauldron predicate) {
        for (int index = 0; index < fluids.size(); index++) {
            FluidStack fluid = fluids.get(index);
            if (!fluid.isEmpty() && fluid.getAmount() >= predicate.consume() && predicate.matchesFluid(fluid)) {
                return index;
            }
        }
        return -1;
    }

    private record Plan(List<FluidStack> fluids, int source) {
    }

    private record Reservation(HasCauldron predicate, List<FluidStack> before, int source) {
    }

    private static final class State {
        private final List<FluidStack> initial;
        private final Deque<Reservation> rollback = new ArrayDeque<>();
        private List<FluidStack> fluids;
        private int dyeLayer = -1;

        private State(List<FluidStack> fluids) {
            this.initial = new ArrayList<>(fluids);
            while (this.initial.size() < LargeCauldronFluidHandler.TANK_COUNT) {
                this.initial.add(FluidStack.EMPTY);
            }
            this.fluids = this.initial;
        }
    }
}
