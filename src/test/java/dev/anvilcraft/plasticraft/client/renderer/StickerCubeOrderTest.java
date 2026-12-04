package dev.anvilcraft.plasticraft.client.renderer;

import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StickerCubeOrderTest {
    @Test
    void overlappingProjectionOrdersOnlyHostsSharingSightlines() {
        var front = cube(0, -4);
        var far = cube(0, -7);
        var separate = cube(3, -4);
        assertEquals(List.of(List.of(List.of(1), List.of(2)), List.of(List.of(0))),
            StickerCubeOrder.layers(List.of(front, far, separate)));
    }

    @Test
    void intersectingShellsRemainTogether() {
        assertEquals(List.of(List.of(List.of(0, 1), List.of(2))),
            StickerCubeOrder.layers(List.of(cube(0, -4), cube(0.75f, -4), cube(4, -4))));
    }

    private static StickerCubeOrder cube(float x, float z) {
        return new StickerCubeOrder(new AABB(0, 0, 0, 1, 1, 1), new Matrix4f().translation(x, 0, z), new Matrix4f());
    }
}
