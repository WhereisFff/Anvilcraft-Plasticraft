package dev.anvilcraft.plasticraft.gametest;

import dev.dubhe.anvilcraft.init.item.ModItems;
import dev.dubhe.anvilcraft.network.HammerUsePacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

final class PlasticraftTestData {
    private PlasticraftTestData() {
    }

    static void dismantle(ServerPlayer player, BlockPos pos) {
        player.setPos(Vec3.atBottomCenterOf(pos.north(2)));
        player.setItemInHand(InteractionHand.MAIN_HAND, ModItems.ANVIL_HAMMER.asStack());
        player.setShiftKeyDown(true);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos).relative(Direction.NORTH, 0.5), Direction.NORTH, pos, false);
        new HammerUsePacket(pos, InteractionHand.MAIN_HAND, hit).handleOnServer(player);
    }
}
