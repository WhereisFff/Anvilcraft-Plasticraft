package dev.anvilcraft.plasticraft.entity.redstone;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class RedstonePortIndexTest {
    @Test
    void movingOneSourcePreservesOtherOwnersAndDirections() {
        var index = new RedstonePortIndex<Integer>();
        var position = new BlockPos(3, 4, 5);
        var east = new RedstonePortIndex.SignalKey(position, Direction.EAST);
        var west = new RedstonePortIndex.SignalKey(position, Direction.WEST);
        var shared = Map.of(east, 4);
        var twoFaces = Map.of(east, 9, west, 14);
        index.replace(1, Map.of(), shared);
        index.replace(2, Map.of(), twoFaces);
        assertEquals(List.of(1, 2), index.candidates(position, Direction.EAST));
        assertEquals(List.of(2), index.candidates(position, Direction.WEST));
        var moved = new RedstonePortIndex.SignalKey(position.east(), Direction.EAST);
        var projected = Map.of(moved, 6, west, 1);
        index.replace(2, twoFaces, projected);
        assertEquals(List.of(1), index.candidates(position, Direction.EAST));
        assertEquals(List.of(2), index.candidates(position.east(), Direction.EAST));
        assertEquals(List.of(2), index.candidates(position, Direction.WEST));
        index.replace(2, projected, Map.of());
        assertNull(index.candidates(position.east(), Direction.EAST));
        assertNull(index.candidates(position, Direction.WEST));
        assertEquals(List.of(1), index.candidates(position, Direction.EAST));
        index.replace(1, shared, Map.of());
        assertNull(index.candidates(position, Direction.EAST));
    }
}
