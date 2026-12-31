package dev.anvilcraft.plasticraft.network;

import dev.anvilcraft.lib.v2.network.packet.IPacket;
import dev.anvilcraft.lib.v2.network.packet.IServerboundPacket;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.inventory.InventoryWindowSession;
import dev.anvilcraft.plasticraft.molding.product.storage.CrateTerminals;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Optional;
import java.util.UUID;

/** 使用原菜单的槽号区分同号容器槽。生存模式的指针快照只用于校验。 */
public record InventoryWindowRequest(int request, int menu, int slot, Optional<UUID> storage, ItemStack cursor)
    implements IServerboundPacket {
    public static final Type<InventoryWindowRequest> TYPE = IPacket.type(AnvilcraftPlasticraft.of("inventory_window_request"));
    public static final StreamCodec<RegistryFriendlyByteBuf, InventoryWindowRequest> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, InventoryWindowRequest::request,
        ByteBufCodecs.VAR_INT, InventoryWindowRequest::menu,
        ByteBufCodecs.VAR_INT, InventoryWindowRequest::slot,
        ByteBufCodecs.optional(UUIDUtil.STREAM_CODEC), InventoryWindowRequest::storage,
        ItemStack.validatedStreamCodec(ItemStack.OPTIONAL_UNTRUSTED_STREAM_CODEC), InventoryWindowRequest::cursor,
        InventoryWindowRequest::new
    );

    @Override
    public Type<InventoryWindowRequest> type() {
        return TYPE;
    }

    @Override
    public void handleOnServer(Player player) {
        if (player instanceof ServerPlayer serverPlayer) {
            var host = serverPlayer.containerMenu;
            if (host.containerId != this.menu || this.slot < 0 || this.slot >= host.slots.size()
                || !this.storage.equals(Optional.ofNullable(CrateTerminals.crateId(host.getSlot(this.slot).getItem())))) {
                PacketDistributor.sendToPlayer(serverPlayer, new InventoryWindowResponse(this.request, 0, this.cursor));
                return;
            }
            long source = this.cursor.isEmpty() ? InventoryWindowSession.open(serverPlayer, this.menu, this.slot) : 0;
            ItemStack remaining = this.cursor.isEmpty() ? ItemStack.EMPTY
                : InventoryWindowSession.insert(serverPlayer, this.menu, this.slot, this.cursor);
            PacketDistributor.sendToPlayer(serverPlayer, new InventoryWindowResponse(this.request, source, remaining));
        }
    }
}
