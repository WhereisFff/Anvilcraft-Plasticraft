package dev.anvilcraft.plasticraft.recipe;

import com.mojang.serialization.MapCodec;
import dev.anvilcraft.lib.v2.recipe.util.InWorldRecipeContext;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import dev.dubhe.anvilcraft.recipe.anvil.wrap.BlockProcessingRecipe;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/** 方块序列的经验时移步骤以半成品所在格判定环境，保留本体的信标和落砧条件。 */
public final class ExperienceTimeWarpRecipe extends BlockProcessingRecipe {
    public static final RecipeSerializer<BlockProcessingRecipe> SERIALIZER = new BlockProcessingRecipe.Serializer() {
        private final MapCodec<BlockProcessingRecipe> codec = super.codec().xmap(ExperienceTimeWarpRecipe::new, recipe -> recipe);
        private final StreamCodec<RegistryFriendlyByteBuf, BlockProcessingRecipe> stream =
            super.streamCodec().map(ExperienceTimeWarpRecipe::new, recipe -> recipe);

        @Override
        public MapCodec<BlockProcessingRecipe> codec() {
            return codec;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, BlockProcessingRecipe> streamCodec() {
            return stream;
        }
    };

    private ExperienceTimeWarpRecipe(BlockProcessingRecipe recipe) {
        super(recipe.getInputBlocks(), recipe.getFirstResultBlock());
    }

    public static ExperienceTimeWarpRecipe forWip() {
        return new ExperienceTimeWarpRecipe(BlockProcessingRecipe.builder()
            .fakeTimeWarp(ModBlocks.WIP_BLOCK.get())
            .result(ModBlocks.WIP_BLOCK.get()).buildRecipe());
    }

    @Override
    public RecipeSerializer<BlockProcessingRecipe> getSerializer() {
        return SERIALIZER;
    }

    @Override
    public boolean matches(InWorldRecipeContext context, Level level) {
        return GasEnvironment.EXPERIENCE.contains(context.getLevel(), BlockPos.containing(context.getPos()).below())
            && super.matches(context, level);
    }
}
