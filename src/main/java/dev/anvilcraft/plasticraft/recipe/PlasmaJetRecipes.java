package dev.anvilcraft.plasticraft.recipe;

import dev.anvilcraft.plasticraft.init.PlasticraftRecipeTypes;
import dev.dubhe.anvilcraft.init.recipe.ModRecipeTypes;
import dev.dubhe.anvilcraft.recipe.anvil.wrap.SuperHeatingRecipe;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** 按服务端配方表预排喷流配方，数据包重载更换配方表时重新索引。 */
final class PlasmaJetRecipes {
    private static final Map<RecipeManager, PlasmaJetRecipes> CACHE = new WeakHashMap<>();
    private final Collection<RecipeHolder<?>> snapshot;
    private final Map<ResourceLocation, @Nullable CondenserRecipe[]> condensers = new HashMap<>();
    final List<PlasmaJetBlastingRecipe> vaporization;
    final List<PlasmaJetBlastingRecipe> processing;
    final List<PlasmaJetBlastingRecipe> withoutItems;
    final List<SuperHeatingRecipe> heating;

    private PlasmaJetRecipes(RecipeManager recipes) {
        this.snapshot = recipes.getRecipes();
        var plasma = recipes.getAllRecipesFor(PlasticraftRecipeTypes.PLASMA_JET_BLASTING_TYPE.get()).stream()
            .map(RecipeHolder::value)
            .sorted(Comparator.comparingInt(PlasmaJetBlastingRecipe::priority).reversed()).toList();
        this.vaporization = plasma.stream().filter(CondenserTowerProcess::isDirectVaporizationRecipe).toList();
        this.processing = plasma.stream().filter(recipe -> !CondenserTowerProcess.isDirectVaporizationRecipe(recipe)).toList();
        this.withoutItems = this.processing.stream().filter(recipe -> recipe.getInputItems().isEmpty()).toList();
        this.heating = recipes.getAllRecipesFor(ModRecipeTypes.SUPER_HEATING_TYPE.get()).stream()
            .map(RecipeHolder::value).filter(recipe -> !recipe.getInputItems().isEmpty())
            .sorted(Comparator.comparingInt(SuperHeatingRecipe::priority).reversed()).toList();
        recipes.getAllRecipesFor(PlasticraftRecipeTypes.CONDENSER_TYPE.get()).stream()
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
        var manager = level.getRecipeManager();
        var cached = CACHE.get(manager);
        if (cached == null || cached.snapshot != manager.getRecipes()) {
            cached = new PlasmaJetRecipes(manager);
            CACHE.put(manager, cached);
        }
        return cached;
    }

    @Nullable CondenserRecipe condenser(ResourceLocation gas, int index) {
        var layers = this.condensers.get(CondenserGas.canonicalize(gas));
        return layers == null ? null : layers[index];
    }
}
