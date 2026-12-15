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

/** 撤销对应浮窗的访问权限，保留原菜单。 */
public record InventoryWindowClose(long source) implements IServerboundPacket {
    public static final Type<InventoryWindowClose> TYPE = IPacket.type(AnvilcraftPlasticraft.of("inventory_window_close"));
    public static final StreamCodec<RegistryFriendlyByteBuf, InventoryWindowClose> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_LONG, InventoryWindowClose::source, InventoryWindowClose::new
    );

    @Override
    public Type<InventoryWindowClose> type() {
        return TYPE;
    }

    @Override
    public void handleOnServer(Player player) {
        if (player instanceof ServerPlayer serverPlayer) {
            InventoryWindowSession.close(serverPlayer, this.source);
        }
    }
}
