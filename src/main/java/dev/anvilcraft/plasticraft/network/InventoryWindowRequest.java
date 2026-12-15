package dev.anvilcraft.plasticraft.network;

import dev.anvilcraft.lib.v2.network.packet.IPacket;
import dev.anvilcraft.lib.v2.network.packet.IServerboundPacket;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.inventory.InventoryWindowSession;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;

/** 只上报原菜单和背包槽位，物品类型与服务端访问权限由实际槽位决定。 */
public record InventoryWindowRequest(int request, int menu, int slot) implements IServerboundPacket {
    public static final Type<InventoryWindowRequest> TYPE = IPacket.type(AnvilcraftPlasticraft.of("inventory_window_request"));
    public static final StreamCodec<RegistryFriendlyByteBuf, InventoryWindowRequest> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, InventoryWindowRequest::request,
        ByteBufCodecs.VAR_INT, InventoryWindowRequest::menu,
        ByteBufCodecs.VAR_INT, InventoryWindowRequest::slot,
        InventoryWindowRequest::new
    );

    @Override
    public Type<InventoryWindowRequest> type() {
        return TYPE;
    }

    @Override
    public void handleOnServer(Player player) {
        if (player instanceof ServerPlayer serverPlayer) {
            long source = InventoryWindowSession.open(serverPlayer, this.menu, this.slot);
            PacketDistributor.sendToPlayer(serverPlayer, new InventoryWindowResponse(this.request, source));
        }
    }
}
