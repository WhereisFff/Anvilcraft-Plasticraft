package dev.anvilcraft.plasticraft.recipe;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.anvilcraft.plasticraft.init.PlasticraftRecipeTypes;
import dev.dubhe.anvilcraft.recipe.FluidMixingRecipe;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.tags.TagKey;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.fluids.crafting.CompoundFluidIngredient;
import net.neoforged.neoforge.fluids.crafting.FluidIngredient;
import net.neoforged.neoforge.fluids.crafting.FluidIngredientType;
import net.neoforged.neoforge.fluids.crafting.SingleFluidIngredient;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;
import net.neoforged.neoforge.fluids.crafting.TagFluidIngredient;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.List;

/** 浓缩配方使用单一流体产物，沿用本体流体混合加工的最大批次数计算。 */
public final class PlasticEnrichmentRecipe extends FluidMixingRecipe {
    private PlasticEnrichmentRecipe(List<SizedFluidIngredient> ingredients, FluidStack result) {
        super(ingredients, List.of(), List.of(result), true);
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return PlasticraftRecipeTypes.FLUID_ENRICHMENT.get();
    }

    public static final class Serializer implements RecipeSerializer<PlasticEnrichmentRecipe> {
        private static final Codec<FluidIngredient> SCALAR = Codec.either(
            TagKey.hashedCodec(Registries.FLUID), FluidStack.FLUID_NON_EMPTY_CODEC)
            .xmap(either -> either.map(FluidIngredient::tag, FluidIngredient::single),
                ingredient -> ingredient instanceof TagFluidIngredient tag ? Either.left(tag.tag())
                    : Either.right(((SingleFluidIngredient) ingredient).fluid()));
        private static final Codec<FluidIngredient> CUSTOM = NeoForgeRegistries.FLUID_INGREDIENT_TYPES.byNameCodec()
            .dispatch("neoforge:ingredient_type", FluidIngredient::getType, FluidIngredientType::codec);
        private static final Codec<FluidIngredient> SCALAR_OR_CUSTOM = Codec.either(SCALAR, CUSTOM)
            .xmap(either -> either.map(ingredient -> ingredient, ingredient -> ingredient), ingredient ->
                ingredient instanceof TagFluidIngredient || ingredient instanceof SingleFluidIngredient
                    ? Either.left(ingredient) : Either.right(ingredient));
        private static final Codec<FluidIngredient> FLUID = Codec.either(
            SCALAR_OR_CUSTOM, ExtraCodecs.nonEmptyList(FluidStack.FLUID_NON_EMPTY_CODEC.listOf())
        ).xmap(either -> either.map(ingredient -> ingredient,
            list -> CompoundFluidIngredient.of(list.stream().map(FluidIngredient::single))), ingredient -> {
                if (ingredient instanceof CompoundFluidIngredient compound
                    && compound.children().stream().allMatch(SingleFluidIngredient.class::isInstance)) {
                    return Either.right(compound.children().stream()
                        .map(SingleFluidIngredient.class::cast).map(SingleFluidIngredient::fluid).toList());
                }
                return Either.left(ingredient);
            });
        private static final Codec<SizedFluidIngredient> INGREDIENT = RecordCodecBuilder.create(instance -> instance.group(
            FLUID.fieldOf("ingredient").forGetter(SizedFluidIngredient::ingredient),
            ExtraCodecs.POSITIVE_INT.optionalFieldOf("amount", FluidType.BUCKET_VOLUME).forGetter(SizedFluidIngredient::amount)
        ).apply(instance, SizedFluidIngredient::new));
        private static final MapCodec<PlasticEnrichmentRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            INGREDIENT.listOf(2, MAX_INGREDIENTS).fieldOf("ingredients").forGetter(FluidMixingRecipe::getFluidIngredients),
            FluidStack.CODEC.fieldOf("result").forGetter(recipe -> recipe.getFluidResults().getFirst())
        ).apply(instance, PlasticEnrichmentRecipe::new));
        private static final StreamCodec<RegistryFriendlyByteBuf, PlasticEnrichmentRecipe> STREAM_CODEC = StreamCodec.composite(
            SizedFluidIngredient.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_INGREDIENTS)), FluidMixingRecipe::getFluidIngredients,
            FluidStack.STREAM_CODEC, recipe -> recipe.getFluidResults().getFirst(),
            PlasticEnrichmentRecipe::new
        );

        @Override
        public MapCodec<PlasticEnrichmentRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, PlasticEnrichmentRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
