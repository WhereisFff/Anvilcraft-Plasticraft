package dev.anvilcraft.plasticraft.recipe;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.anvilcraft.plasticraft.block.entity.CondenserTowerBlockEntity;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 自定义冷凝配方必须能按完整批次消耗气体并在有效塔层产出液体。 */
class CondenserRecipeTest {
    @Test
    void rejectInvalidBatchesAndTowerLevels() {
        var codec = new CondenserRecipe.Serializer().codec().codec();
        var data = new JsonObject();
        data.addProperty("gas", "yukkuri:gaseous_water");
        data.addProperty("fluid", "minecraft:water");
        data.addProperty("consume", 3);
        data.addProperty("produce", 2);
        var valid = codec.parse(JsonOps.INSTANCE, data).getOrThrow();
        assertFalse(valid.matches(CondenserGas.GASEOUS_WATER, 2));
        assertTrue(valid.matches(CondenserGas.GASEOUS_WATER, 3));
        for (String field : new String[]{"consume", "produce", "tower_level"}) {
            for (int value : new int[]{0, -1}) {
                var invalid = data.deepCopy();
                invalid.addProperty(field, value);
                assertTrue(codec.parse(JsonOps.INSTANCE, invalid).error().isPresent(), field + " = " + value);
            }
        }
        for (String field : new String[]{"consume", "produce"}) {
            var boundary = data.deepCopy();
            boundary.addProperty(field, CondenserTowerBlockEntity.CAPACITY);
            assertTrue(codec.parse(JsonOps.INSTANCE, boundary).isSuccess(), field);
            boundary.addProperty(field, CondenserTowerBlockEntity.CAPACITY + 1);
            assertTrue(codec.parse(JsonOps.INSTANCE, boundary).error().isPresent(), field);
        }
        data.addProperty("tower_level", CondenserTowerProcess.MAX_PRODUCTIVE_TOWERS + 1);
        assertTrue(codec.parse(JsonOps.INSTANCE, data).error().isPresent());
        assertThrows(IllegalArgumentException.class, () -> new CondenserRecipe(valid.gas(), 3, valid.fluid(), 0, 1));
    }
}
