package dev.anvilcraft.plasticraft.integration.jei;

import dev.anvilcraft.pigeonplus.init.AddonBlocks;
import dev.anvilcraft.pigeonplus.init.AddonItems;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.client.gui.screen.PlasticMoldingChamberScreen;
import dev.anvilcraft.plasticraft.init.PlasticraftRecipeTypes;
import dev.anvilcraft.plasticraft.init.block.PlasticraftBlocks;
import dev.anvilcraft.plasticraft.init.item.PlasticraftItems;
import dev.anvilcraft.plasticraft.recipe.CondenserRecipe;
import dev.anvilcraft.plasticraft.recipe.PlasmaJetBlastingRecipe;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import dev.dubhe.anvilcraft.integration.jei.AnvilCraftJeiPlugin;
import dev.dubhe.anvilcraft.integration.jei.util.JeiRecipeUtil;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.builder.IClickableIngredientFactory;
import mezz.jei.api.gui.handlers.IGhostIngredientHandler;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.types.IRecipeHolderType;
import mezz.jei.api.recipe.types.IRecipeType;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.runtime.IClickableIngredient;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.fml.ModList;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 可选的 JEI 集成。仅当 JEI 存在时才会发现此类，
 * 因此主模组运行时即使没有仅编译期依赖的 JEI API 也能正常加载。
 */
@JeiPlugin
public final class PlasticraftJeiPlugin implements IModPlugin {
    private static final Identifier UID = AnvilcraftPlasticraft.of("jei_plugin");
    private static final String ENHANCED_RECIPE_PREFIX = "jei/enhanced/";
    public static final IRecipeType<PlasticMeltCatalysisRecipe> PLASTIC_MELT_CATALYSIS = IRecipeType.create(
        AnvilcraftPlasticraft.of("plastic_melt_catalysis"), PlasticMeltCatalysisRecipe.class
    );
    public static final IRecipeHolderType<PlasmaJetBlastingRecipe> PLASMA_JET_BLASTING =
        IRecipeHolderType.create(
            AnvilcraftPlasticraft.of("plasma_jet_blasting")
        );
    public static final IRecipeHolderType<CondenserRecipe> CONDENSER =
        IRecipeHolderType.create(
            AnvilcraftPlasticraft.of("condenser")
        );
    private static final List<IRecipeType<?>> ANVIL_PROCESSING_TYPES = List.of(
        AnvilCraftJeiPlugin.MESH,
        AnvilCraftJeiPlugin.BLOCK_COMPRESS,
        AnvilCraftJeiPlugin.BLOCK_CRUSH,
        AnvilCraftJeiPlugin.BLOCK_SMEAR,
        AnvilCraftJeiPlugin.ITEM_CRUSH,
        AnvilCraftJeiPlugin.SQUEEZING,
        AnvilCraftJeiPlugin.ITEM_INJECT,
        AnvilCraftJeiPlugin.MASS_INJECT,
        AnvilCraftJeiPlugin.ITEM_COMPRESS,
        AnvilCraftJeiPlugin.UNPACK,
        AnvilCraftJeiPlugin.FAST_COOKING,
        AnvilCraftJeiPlugin.STAMPING,
        AnvilCraftJeiPlugin.SUPER_HEATING,
        AnvilCraftJeiPlugin.SOLID_LIQUID,
        AnvilCraftJeiPlugin.TIME_WARP,
        AnvilCraftJeiPlugin.NEUTRON_IRRADIATION,
        AnvilCraftJeiPlugin.PROCEDURAL_PROCESS
    );
    private static final List<IRecipeType<?>> CAULDRON_PROCESSING_TYPES = List.of(
        AnvilCraftJeiPlugin.FAST_COOKING,
        AnvilCraftJeiPlugin.ITEM_COMPRESS,
        AnvilCraftJeiPlugin.NEUTRON_IRRADIATION,
        AnvilCraftJeiPlugin.SOLID_LIQUID,
        AnvilCraftJeiPlugin.SQUEEZING,
        AnvilCraftJeiPlugin.SUPER_HEATING,
        AnvilCraftJeiPlugin.TIME_WARP
    );

    @Override
    public Identifier getPluginUid() {
        return UID;
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        registration.addRecipeCategories(new PlasticMeltCatalysisCategory(
            registration.getJeiHelpers().getGuiHelper()
        ));
        registration.addRecipeCategories(new PlasmaJetBlastingCategory(
            registration.getJeiHelpers().getGuiHelper()
        ));
        registration.addRecipeCategories(new CondenserCategory(
            registration.getJeiHelpers().getGuiHelper()
        ));
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        if (ModList.get().isLoaded("anvilcraft_pigeon_plus")) {
            registration.addItemStackInfo(List.of(
                new ItemStack(PlasticraftItems.HIGH_HEAT_FUEL_BUCKET.get()),
                new ItemStack(AddonItems.LIQUID_OXYGEN_BUCKET.get()),
                new ItemStack(AddonBlocks.NOZZLE.get())
            ), Component.translatable("jei.anvilcraftplasticraft.high_heat_nozzle"));
        }
        registration.addRecipes(PLASTIC_MELT_CATALYSIS, PlasticMeltCatalysisRecipe.all());
        List<RecipeHolder<PlasmaJetBlastingRecipe>> plasmaRecipes =
            JeiRecipeUtil.getRecipeHoldersFromType(PlasticraftRecipeTypes.PLASMA_JET_BLASTING_TYPE.get());
        List<RecipeHolder<PlasmaJetBlastingRecipe>> displayRecipes = new ArrayList<>(plasmaRecipes.size() * 2);
        for (RecipeHolder<PlasmaJetBlastingRecipe> holder : plasmaRecipes) {
            displayRecipes.add(holder);
            displayRecipes.add(new RecipeHolder<>(
                ResourceKey.create(Registries.RECIPE, Identifier.fromNamespaceAndPath(
                    holder.id().identifier().getNamespace(),
                    ENHANCED_RECIPE_PREFIX + holder.id().identifier().getPath()
                )),
                holder.value()
            ));
        }
        registration.addRecipes(
            PLASMA_JET_BLASTING,
            displayRecipes
        );
        registration.addRecipes(
            CONDENSER,
            JeiRecipeUtil.getRecipeHoldersFromType(PlasticraftRecipeTypes.CONDENSER_TYPE.get())
        );
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addGuiContainerHandler(PlasticMoldingChamberScreen.class, new ChamberSlots());
        registration.addGhostIngredientHandler(PlasticMoldingChamberScreen.class, new ImprintTextureDrop());
    }

    private static final class ChamberSlots implements IGuiContainerHandler<PlasticMoldingChamberScreen> {
        @Override
        public List<Rect2i> getGuiExtraAreas(PlasticMoldingChamberScreen screen) {
            return screen.sidePanelBounds();
        }

        @Override
        public Optional<? extends IClickableIngredient<?>> getClickableIngredientUnderMouse(
            IClickableIngredientFactory factory, PlasticMoldingChamberScreen screen, double mouseX, double mouseY
        ) {
            var slot = screen.getRawHoveredSlot();
            if (slot == null || !slot.hasItem()) {
                return Optional.empty();
            }
            Rect2i bounds = screen.slotBounds(slot);
            if (!bounds.contains((int) Math.floor(mouseX), (int) Math.floor(mouseY))) {
                return Optional.empty();
            }
            return factory.createBuilder(slot.getItem()).buildWithArea(bounds);
        }
    }

    private static final class ImprintTextureDrop implements IGhostIngredientHandler<PlasticMoldingChamberScreen> {
        @Override
        public <T> List<Target<T>> getTargetsTyped(PlasticMoldingChamberScreen screen, ITypedIngredient<T> typed, boolean start) {
            if (!screen.acceptsImprintTextureDrop() || typed.getIngredient(VanillaTypes.ITEM_STACK).isEmpty()) {
                return List.of();
            }
            return List.of(new Target<>() {
                @Override
                public Rect2i getArea() {
                    return screen.imprintTextureDropArea();
                }

                @Override
                public void accept(T ingredient) {
                    if (ingredient instanceof ItemStack stack) {
                        screen.previewImprintItem(stack);
                    }
                }
            });
        }

        @Override
        public void onComplete() {
        }
    }

    static boolean isEnhancedRecipe(RecipeHolder<PlasmaJetBlastingRecipe> holder) {
        return holder.id().identifier().getPath().startsWith(ENHANCED_RECIPE_PREFIX);
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addCraftingStation(PLASTIC_MELT_CATALYSIS, Items.CAULDRON, ModBlocks.FISH_TANK,
            ModBlocks.LARGE_CAULDRON, PlasticraftBlocks.HARDEND_RESIN_CAULDRON);
        registration.addCraftingStation(PLASMA_JET_BLASTING, ModBlocks.LARGE_CAULDRON, PlasticraftBlocks.CONDENSER_TOWER);
        registration.addCraftingStation(CONDENSER, PlasticraftBlocks.CONDENSER_TOWER);
        for (IRecipeType<?> recipeType : ANVIL_PROCESSING_TYPES) {
            registration.addCraftingStation(recipeType, PlasticraftBlocks.RESIN_ANVIL, PlasticraftBlocks.HARDEND_RESIN_ANVIL);
        }
        // 液体混合只接受大型炼药锅和巨型铁砧。
        for (IRecipeType<?> recipeType : CAULDRON_PROCESSING_TYPES) {
            registration.addCraftingStation(recipeType, PlasticraftBlocks.HARDEND_RESIN_CAULDRON);
        }
        registration.addCraftingStation(RecipeTypes.ANVIL, PlasticraftBlocks.HARDEND_RESIN_ANVIL);
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime jeiRuntime) {
        // JEI 通常会自行收集这些配方，此处仅补充缺失项，
        // 既避免其他集成将其隐藏，也避免常规环境出现重复项。
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) return;

        Set<Identifier> registeredIds = jeiRuntime.getRecipeManager()
            .createRecipeLookup(RecipeTypes.CRAFTING)
            .includeHidden()
            .get()
            .map(holder -> holder.id().identifier())
            .collect(Collectors.toSet());
        List<RecipeHolder<CraftingRecipe>> missingRecipes = JeiRecipeUtil.getRecipeHoldersFromType(VanillaRecipeTypes.CRAFTING)
            .stream()
            .filter(holder -> holder.id().identifier().getNamespace().equals(AnvilcraftPlasticraft.MOD_ID))
            .filter(holder -> !registeredIds.contains(holder.id().identifier()))
            .toList();
        if (!missingRecipes.isEmpty()) {
            jeiRuntime.getRecipeManager().addRecipes(RecipeTypes.CRAFTING, missingRecipes);
        }
    }
}
