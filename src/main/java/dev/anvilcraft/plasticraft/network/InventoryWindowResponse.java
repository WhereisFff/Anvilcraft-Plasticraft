package dev.anvilcraft.plasticraft.network;

import dev.anvilcraft.lib.v2.network.packet.IClientboundPacket;
import dev.anvilcraft.lib.v2.network.packet.IPacket;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.client.gui.screen.InventoryWindows;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** 请求编号防止迟到的响应替换当前浮窗。 */
public record InventoryWindowResponse(int request, long source, ItemStack remaining) implements IClientboundPacket {
    public static final Type<InventoryWindowResponse> TYPE = IPacket.type(AnvilcraftPlasticraft.of("inventory_window_response"));
    public static final StreamCodec<RegistryFriendlyByteBuf, InventoryWindowResponse> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, InventoryWindowResponse::request,
        ByteBufCodecs.VAR_LONG, InventoryWindowResponse::source,
        ItemStack.OPTIONAL_STREAM_CODEC, InventoryWindowResponse::remaining,
        InventoryWindowResponse::new
    );

    @Override
    public Type<InventoryWindowResponse> type() {
        return TYPE;
    }

    @Override
    public void handleOnClient(Player player) {
        InventoryWindows.accept(this.request, this.source, this.remaining);
    }
}
