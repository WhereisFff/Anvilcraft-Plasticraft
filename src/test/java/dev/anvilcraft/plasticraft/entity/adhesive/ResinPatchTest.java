package dev.anvilcraft.plasticraft.entity.adhesive;

import dev.anvilcraft.plasticraft.block.BlockAdhesionState;
import dev.anvilcraft.plasticraft.block.ResinPatch;
import dev.anvilcraft.plasticraft.network.AdhesivePlacePatchPacket;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResinPatchTest {
    @Test
    void packetDistinguishesFreePlacementFromRemovingAnOverhang() {
        var pos = new BlockPos(-100, 32, 17);
        var patch = new ResinPatch(Direction.UP, new Vec3(-0.439, 0, 0.313));
        var surface = new BlockHitResult(patch.center(pos), patch.face(), pos, false);
        var point = patch.center(pos).add(-0.2, 0.125, 0);
        var removal = new SurfaceAdhesiveService.PatchHit(pos, patch, point);
        var hand = InteractionHand.OFF_HAND;
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            var codec = AdhesivePlacePatchPacket.STREAM_CODEC;
            codec.encode(buffer, new AdhesivePlacePatchPacket(hand, surface, true));
            codec.encode(buffer, new AdhesivePlacePatchPacket(hand, removal));
            var placing = codec.decode(buffer);
            assertNull(placing.removalOffset());
            assertTrue(placing.free());
            var removing = codec.decode(buffer);
            assertEquals(hand, removing.hand());
            assertEquals(pos, removing.hit().getBlockPos());
            assertEquals(patch.face(), removing.hit().getDirection());
            assertEquals(patch.offset(), removing.removalOffset());
            assertTrue(point.distanceTo(removing.hit().getLocation()) < 1e-6);
        } finally {
            buffer.release();
        }
    }

    @Test
    void reloadKeepsEntitiesAndVisibilityOnTheirOwnPatches() {
        var first = new ResinPatch(Direction.SOUTH, new Vec3(-0.38, 0, 0)).hidden();
        var second = new ResinPatch(Direction.SOUTH, new Vec3(0.39, 0, 0)).withEntity(UUID.randomUUID(), true);
        var state = new BlockAdhesionState(ResourceLocation.parse("minecraft:stone"), 0, 0, 0, 0, List.of(first, second));
        var restored = BlockAdhesionState.load(state.save());
        assertEquals(first, restored.patch(first.face(), first.offset()));
        assertEquals(second, restored.patch(second.face(), second.offset()));
    }
}
