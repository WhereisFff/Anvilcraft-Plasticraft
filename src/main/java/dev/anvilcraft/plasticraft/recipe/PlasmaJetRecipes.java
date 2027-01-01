package dev.anvilcraft.plasticraft.recipe;

import dev.anvilcraft.plasticraft.init.PlasticraftRecipeTypes;
import dev.dubhe.anvilcraft.init.recipe.ModRecipeTypes;
import dev.dubhe.anvilcraft.recipe.anvil.wrap.SuperHeatingRecipe;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeMap;
import org.jspecify.annotations.Nullable;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** 按服务端配方表预排喷流配方，数据包重载更换配方表时重新索引。 */
final class PlasmaJetRecipes {
    private static final Map<RecipeMap, PlasmaJetRecipes> CACHE = new WeakHashMap<>();
    private final Map<Identifier, @Nullable CondenserRecipe[]> condensers = new HashMap<>();
    final List<PlasmaJetBlastingRecipe> vaporization;
    final List<PlasmaJetBlastingRecipe> processing;
    final List<PlasmaJetBlastingRecipe> withoutItems;
    final List<SuperHeatingRecipe> heating;

    private PlasmaJetRecipes(RecipeMap recipes) {
        var plasma = recipes.byType(PlasticraftRecipeTypes.PLASMA_JET_BLASTING_TYPE.get()).stream()
            .map(RecipeHolder::value)
            .sorted(Comparator.comparingInt(PlasmaJetBlastingRecipe::priority).reversed()).toList();
        this.vaporization = plasma.stream().filter(CondenserTowerProcess::isDirectVaporizationRecipe).toList();
        this.processing = plasma.stream().filter(recipe -> !CondenserTowerProcess.isDirectVaporizationRecipe(recipe)).toList();
        this.withoutItems = this.processing.stream().filter(recipe -> recipe.getInputItems().isEmpty()).toList();
        this.heating = recipes.byType(ModRecipeTypes.SUPER_HEATING.get()).stream()
            .map(RecipeHolder::value).filter(recipe -> !recipe.getInputItems().isEmpty())
            .sorted(Comparator.comparingInt(SuperHeatingRecipe::priority).reversed()).toList();
        recipes.byType(PlasticraftRecipeTypes.CONDENSER_TYPE.get()).stream()
            .sorted(Comparator.comparing(holder -> holder.id().toString()))
            .map(RecipeHolder::value).forEach(recipe -> {
                var layers = this.condensers.computeIfAbsent(recipe.gas(),
                    ignored -> new CondenserRecipe[CondenserTowerProcess.MAX_PRODUCTIVE_TOWERS]);
                int index = recipe.towerLevel() - 1;
                if (layers[index] == null) {
                    layers[index] = recipe;
                }
            });
    }

    static PlasmaJetRecipes get(ServerLevel level) {
        return CACHE.computeIfAbsent(level.recipeAccess().recipeMap(), PlasmaJetRecipes::new);
    }

    @Nullable CondenserRecipe condenser(Identifier gas, int index) {
        var layers = this.condensers.get(CondenserGas.canonicalize(gas));
        return layers == null ? null : layers[index];
    }
}
