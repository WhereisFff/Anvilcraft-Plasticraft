package dev.anvilcraft.plasticraft.network;

import dev.anvilcraft.lib.v2.network.packet.IClientboundPacket;
import dev.anvilcraft.lib.v2.network.packet.IPacket;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.client.gui.screen.PlasticChuteScreen;
import dev.anvilcraft.plasticraft.molding.product.ChuteContents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.Optional;

/** 仅在来源仍有效时确认浮窗操作，创造物品栏的独立光标随响应更新。 */
public record InventoryChuteState(long source, Optional<ChuteContents> contents, ItemStack cursor) implements IClientboundPacket {
    public static final Type<InventoryChuteState> TYPE = IPacket.type(AnvilcraftPlasticraft.of("inventory_chute_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, InventoryChuteState> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_LONG, InventoryChuteState::source,
        ByteBufCodecs.optional(ChuteContents.STREAM_CODEC), InventoryChuteState::contents,
        ItemStack.OPTIONAL_STREAM_CODEC, InventoryChuteState::cursor,
        InventoryChuteState::new
    );

    public static InventoryChuteState invalid(long source) {
        return new InventoryChuteState(source, Optional.empty(), ItemStack.EMPTY);
    }

    @Override
    public Type<InventoryChuteState> type() {
        return TYPE;
    }

    @Override
    public void handleOnClient(Player player) {
        PlasticChuteScreen.accept(this);
    }
}
