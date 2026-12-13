package dev.anvilcraft.plasticraft.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.anvilcraft.plasticraft.block.entity.CondenserTowerBlockEntity;
import dev.anvilcraft.plasticraft.init.PlasticraftRecipeTypes;
import dev.dubhe.anvilcraft.recipe.anvil.builder.AbstractRecipeBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

import java.util.Objects;

/** 冷凝塔把内部虚拟气体转成真实流体的配方。 */
public final class CondenserRecipe implements Recipe<CondenserRecipe.Input> {
    private final ResourceLocation gas;
    private final int consume;
    private final ResourceLocation fluid;
    private final int produce;
    private final int towerLevel;

    public CondenserRecipe(ResourceLocation gas, int consume, ResourceLocation fluid, int produce, int towerLevel) {
        validateBatch(consume, produce, towerLevel);
        this.gas = Objects.requireNonNull(CondenserGas.canonicalize(gas), "gas");
        this.consume = consume;
        this.fluid = Objects.requireNonNull(fluid, "fluid");
        this.produce = produce;
        this.towerLevel = towerLevel;
    }

    private static void validateBatch(int consume, int produce, int towerLevel) {
        if (consume <= 0 || consume > CondenserTowerBlockEntity.CAPACITY || produce <= 0 || produce > CondenserTowerBlockEntity.CAPACITY) {
            throw new IllegalArgumentException("Invalid condenser batch: " + consume + " -> " + produce);
        }
        if (towerLevel <= 0 || towerLevel > CondenserTowerProcess.MAX_PRODUCTIVE_TOWERS) {
            throw new IllegalArgumentException("Invalid condenser tower level " + towerLevel);
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    public ResourceLocation gas() {
        return this.gas;
    }

    public int consume() {
        return this.consume;
    }

    public ResourceLocation fluid() {
        return this.fluid;
    }

    public int produce() {
        return this.produce;
    }

    public int towerLevel() {
        return this.towerLevel;
    }

    public boolean matches(ResourceLocation gasId, int amount) {
        return this.gas.equals(gasId) && amount >= this.consume;
    }

    @Override
    public boolean matches(Input input, Level level) {
        return this.matches(input.gas(), input.amount());
    }

    @Override
    public ItemStack assemble(Input input, HolderLookup.Provider registries) {
        return ItemStack.EMPTY;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return true;
    }

    @Override
    public RecipeSerializer<CondenserRecipe> getSerializer() {
        return PlasticraftRecipeTypes.CONDENSER_SERIALIZER.get();
    }

    @Override
    public RecipeType<CondenserRecipe> getType() {
        return PlasticraftRecipeTypes.CONDENSER_TYPE.get();
    }

    @Override
    public boolean isSpecial() {
        return true;
    }

    /** 配方管理器只需要气体标识和数量作为匹配输入。 */
    public record Input(ResourceLocation gas, int amount) implements RecipeInput {
        @Override
        public ItemStack getItem(int slot) {
            return ItemStack.EMPTY;
        }

        @Override
        public int size() {
            return 0;
        }

        @Override
        public boolean isEmpty() {
            return this.amount <= 0;
        }
    }

    public static final class Serializer implements RecipeSerializer<CondenserRecipe> {
        private static final MapCodec<CondenserRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            ResourceLocation.CODEC.fieldOf("gas").forGetter(CondenserRecipe::gas),
            Codec.intRange(1, CondenserTowerBlockEntity.CAPACITY).fieldOf("consume").forGetter(CondenserRecipe::consume),
            ResourceLocation.CODEC.fieldOf("fluid").forGetter(CondenserRecipe::fluid),
            Codec.intRange(1, CondenserTowerBlockEntity.CAPACITY).fieldOf("produce").forGetter(CondenserRecipe::produce),
            Codec.intRange(1, CondenserTowerProcess.MAX_PRODUCTIVE_TOWERS).optionalFieldOf("tower_level", 1)
                .forGetter(CondenserRecipe::towerLevel)
        ).apply(instance, CondenserRecipe::new));

        private static final StreamCodec<RegistryFriendlyByteBuf, CondenserRecipe> STREAM_CODEC =
            StreamCodec.composite(
                ResourceLocation.STREAM_CODEC,
                CondenserRecipe::gas,
                ByteBufCodecs.INT,
                CondenserRecipe::consume,
                ResourceLocation.STREAM_CODEC,
                CondenserRecipe::fluid,
                ByteBufCodecs.INT,
                CondenserRecipe::produce,
                ByteBufCodecs.INT,
                CondenserRecipe::towerLevel,
                CondenserRecipe::new
            );

        @Override
        public MapCodec<CondenserRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, CondenserRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }

    public static final class Builder extends AbstractRecipeBuilder<CondenserRecipe> {
        private ResourceLocation gas;
        private ResourceLocation fluid;
        private int consume;
        private int produce;
        private int towerLevel = 1;

        public Builder gas(ResourceLocation gas) {
            this.gas = gas;
            return this;
        }

        public Builder consume(int consume) {
            this.consume = consume;
            return this;
        }

        public Builder fluid(ResourceLocation fluid) {
            this.fluid = fluid;
            return this;
        }

        public Builder produce(int produce) {
            this.produce = produce;
            return this;
        }

        public Builder towerLevel(int towerLevel) {
            this.towerLevel = towerLevel;
            return this;
        }

        @Override
        public CondenserRecipe buildRecipe() {
            return new CondenserRecipe(this.gas, this.consume, this.fluid, this.produce, this.towerLevel);
        }

        @Override
        public void validate(ResourceLocation id) {
            if (this.gas == null) {
                throw new IllegalArgumentException("Condenser gas must not be empty, RecipeId: " + id);
            }
            validateBatch(this.consume, this.produce, this.towerLevel);
            if (this.fluid == null) {
                throw new IllegalArgumentException("Condenser output fluid must not be empty, RecipeId: " + id);
            }
        }

        @Override
        public String getType() {
            return "condenser";
        }

        @Override
        public Item getResult() {
            if (this.fluid == null) return Items.AIR;
            Fluid value = BuiltInRegistries.FLUID.get(this.fluid);
            return value == null || value == Fluids.EMPTY ? Items.AIR : value.getBucket();
        }
    }
}
