package dev.anvilcraft.plasticraft.recipe;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.anvilcraft.plasticraft.init.PlasticraftRecipeTypes;
import dev.dubhe.anvilcraft.init.recipe.ModRecipeTypes;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlasticEnrichmentRecipeTest {
    private static final String RECIPE = """
        {"type":"anvilcraftplasticraft:fluid_enrichment","ingredients":[
          {"ingredient":"minecraft:water","amount":2},
          {"ingredient":["minecraft:lava","minecraft:flowing_lava"],"amount":1}
        ],"result":{"id":"minecraft:water","amount":5}}
        """;

    @Test
    void preservesFluidTagsAndRejectsInvalidIngredientCounts() {
        var registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var ops = RegistryOps.create(JsonOps.INSTANCE, registries);
        var tagged = JsonParser.parseString(RECIPE).getAsJsonObject();
        tagged.getAsJsonArray("ingredients").get(0).getAsJsonObject().addProperty("ingredient", "#minecraft:water");
        var encoded = Recipe.CODEC.encodeStart(ops, Recipe.CODEC.parse(ops, tagged).getOrThrow()).getOrThrow();
        var ingredients = encoded.getAsJsonObject().getAsJsonArray("ingredients");
        assertEquals("#minecraft:water", ingredients.get(0).getAsJsonObject().get("ingredient").getAsString());
        ingredients.remove(1);
        assertTrue(Recipe.CODEC.parse(ops, encoded).error().isPresent());
    }

    @Test
    void datapackAndNetworkUseMaximumBatchesOnTheNativeRecipeType() {
        var registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var ops = RegistryOps.create(JsonOps.INSTANCE, registries);
        var recipe = Recipe.CODEC.parse(ops, JsonParser.parseString(RECIPE)).getOrThrow();
        var encoded = Recipe.CODEC.encodeStart(ops, recipe).getOrThrow().getAsJsonObject();
        assertEquals("anvilcraftplasticraft:fluid_enrichment", encoded.get("type").getAsString());
        assertTrue(encoded.getAsJsonArray("ingredients").get(0).getAsJsonObject().get("ingredient").isJsonPrimitive());
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), registries, ConnectionType.NEOFORGE);
        try {
            Recipe.STREAM_CODEC.encode(buffer, recipe);
            var synced = Recipe.STREAM_CODEC.decode(buffer);
            for (var value : List.of(recipe, synced)) {
                var mixing = assertInstanceOf(PlasticEnrichmentRecipe.class, value);
                assertSame(PlasticraftRecipeTypes.FLUID_ENRICHMENT.get(), mixing.getSerializer());
                assertSame(ModRecipeTypes.FLUID_MIXING_TYPE.get(), mixing.getType());
                var stored = List.of(new FluidStack(Fluids.WATER, 9), new FluidStack(Fluids.LAVA, 6));
                int batches = mixing.getMaximumBatches(stored);
                assertEquals(4, batches);
                assertEquals(List.of(1, 2), mixing.consume(stored, batches).orElseThrow().stream().map(FluidStack::getAmount).toList());
                assertEquals(20, mixing.getFluidResults(batches).orElseThrow().getFirst().getAmount());
                assertTrue(mixing.getFluidResults(Integer.MAX_VALUE).isEmpty());
            }
        } finally {
            buffer.release();
        }
    }
}
