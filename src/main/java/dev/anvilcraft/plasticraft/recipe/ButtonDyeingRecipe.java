package dev.anvilcraft.plasticraft.recipe;

import com.mojang.serialization.MapCodec;
import dev.anvilcraft.plasticraft.init.PlasticraftDataComponents;
import dev.anvilcraft.plasticraft.init.PlasticraftRecipeTypes;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.Level;

/** 原装按钮染色时保留名称和其余物品组件。 */
public final class ButtonDyeingRecipe extends ShapelessRecipe {
    private final DyeColor color;

    public ButtonDyeingRecipe(DyeColor color) {
        super("anvilcraft:big_red_button", CraftingBookCategory.REDSTONE, dye(ModBlocks.BIG_RED_BUTTON.asStack(), color),
            NonNullList.of(Ingredient.EMPTY, Ingredient.of(ModBlocks.BIG_RED_BUTTON.asItem()), Ingredient.of(color.getTag())));
        this.color = color;
    }

    private static ItemStack dye(ItemStack stack, DyeColor color) {
        if (color == DyeColor.RED) {
            stack.remove(DataComponents.BASE_COLOR);
        } else {
            stack.set(DataComponents.BASE_COLOR, color);
        }
        return stack;
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        if (!super.matches(input, level)) {
            return false;
        }
        for (ItemStack stack : input.items()) {
            if (stack.is(ModBlocks.BIG_RED_BUTTON.asItem())) {
                return !stack.has(PlasticraftDataComponents.BUTTON_CAP.get()) && !stack.has(PlasticraftDataComponents.MOUNTED_BLOCK.get())
                    && !stack.has(PlasticraftDataComponents.PLASTIC_BUTTON_CAP.get());
            }
        }
        return false;
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        for (ItemStack stack : input.items()) {
            if (stack.is(ModBlocks.BIG_RED_BUTTON.asItem())) {
                return dye(stack.copyWithCount(1), this.color);
            }
        }
        return ItemStack.EMPTY;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return PlasticraftRecipeTypes.BUTTON_DYEING.get();
    }

    public static final class Serializer implements RecipeSerializer<ButtonDyeingRecipe> {
        private static final MapCodec<ButtonDyeingRecipe> CODEC = DyeColor.CODEC.fieldOf("color")
            .xmap(ButtonDyeingRecipe::new, recipe -> recipe.color);
        private static final StreamCodec<RegistryFriendlyByteBuf, ButtonDyeingRecipe> STREAM_CODEC =
            DyeColor.STREAM_CODEC.map(ButtonDyeingRecipe::new, recipe -> recipe.color).cast();

        @Override
        public MapCodec<ButtonDyeingRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, ButtonDyeingRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
