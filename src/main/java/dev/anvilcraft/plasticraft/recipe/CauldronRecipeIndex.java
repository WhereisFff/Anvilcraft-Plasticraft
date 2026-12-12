package dev.anvilcraft.plasticraft.recipe;

import dev.anvilcraft.lib.v2.recipe.InWorldRecipe;
import dev.anvilcraft.lib.v2.recipe.predicate.item.HasItemIngredient;
import dev.anvilcraft.lib.v2.recipe.util.InWorldRecipeManager;
import dev.dubhe.anvilcraft.init.recipe.ModRecipeTriggers;
import dev.dubhe.anvilcraft.recipe.anvil.predicate.block.HasCauldron;
import dev.dubhe.anvilcraft.recipe.anvil.wrap.ItemCompressRecipe;
import net.minecraft.core.HolderSet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.stream.Stream;

/** 按首个原料筛选大锅落砧配方，保留本体的候选顺序和动态谓词。 */
final class CauldronRecipeIndex {
    private static final Map<InWorldRecipeManager, CauldronRecipeIndex> CACHE = new WeakHashMap<>();
    private final List<RecipeHolder<InWorldRecipe>> registered;
    private final List<Candidate> items = new ArrayList<>();
    private final List<Candidate> fluids = new ArrayList<>();
    private final Map<Item, List<Candidate>> byItem = new HashMap<>();

    private CauldronRecipeIndex(Collection<RecipeHolder<InWorldRecipe>> holders) {
        this.registered = List.copyOf(holders);
        for (var holder : this.registered) {
            InWorldRecipe recipe = holder.value();
            HasItemIngredient first = Stream.concat(recipe.nonConflicting().stream(), recipe.conflicting().stream())
                .filter(HasItemIngredient.class::isInstance)
                .map(HasItemIngredient.class::cast)
                .findFirst().orElse(null);
            if (first != null) {
                this.items.add(new Candidate(holder, first));
            } else if (recipe.nonConflicting().stream().anyMatch(HasCauldron.class::isInstance)
                || recipe.conflicting().stream().anyMatch(HasCauldron.class::isInstance)) {
                this.fluids.add(new Candidate(holder, null));
            }
        }
    }

    static synchronized CauldronRecipeIndex get(ServerLevel level) {
        var manager = level.getRecipeManager().anvillib$getInWorldRecipeManager();
        var holders = manager.recipeHolders.get(ModRecipeTriggers.ON_ANVIL_FALL_ON.get());
        var index = CACHE.get(manager);
        if (index == null || !index.matches(holders)) {
            index = new CauldronRecipeIndex(holders);
            CACHE.put(manager, index);
        }
        return index;
    }

    private boolean matches(Collection<RecipeHolder<InWorldRecipe>> holders) {
        if (this.registered.size() != holders.size()) {
            return false;
        }
        // 配方可以在原管理器内按同一标识替换，每次撞击只检查一次引用和顺序。
        int index = 0;
        for (var holder : holders) {
            if (this.registered.get(index++) != holder) {
                return false;
            }
        }
        return true;
    }

    List<Candidate> candidates(ItemStack stack) {
        if (stack.isEmpty()) {
            return this.fluids;
        }
        return this.byItem.computeIfAbsent(stack.getItem(), item ->
            this.items.stream().filter(candidate -> candidate.acceptsType(stack)).toList());
    }

    record Candidate(RecipeHolder<InWorldRecipe> holder, @Nullable HasItemIngredient first) {
        private boolean acceptsType(ItemStack stack) {
            if (this.first == null) {
                return false;
            }
            // 标签可能重绑，定制谓词也可能依赖组件。只有显式列举的固定集合可以缓存排除结果。
            if (this.first.getClass() != HasItemIngredient.class && this.holder.value().getClass() != ItemCompressRecipe.class) {
                return true;
            }
            var types = this.first.getItem().items().orElse(null);
            return !(types instanceof HolderSet.Direct<Item>) || stack.is(types);
        }

        boolean matches(ItemStack stack) {
            return this.first == null || this.first.getItem().test(stack);
        }
    }
}
