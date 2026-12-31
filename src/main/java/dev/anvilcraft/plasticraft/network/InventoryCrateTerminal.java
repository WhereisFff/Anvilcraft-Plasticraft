package dev.anvilcraft.plasticraft.network;

import dev.anvilcraft.lib.v2.network.packet.IPacket;
import dev.anvilcraft.lib.v2.network.packet.IServerboundPacket;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.molding.product.storage.InventoryCrateAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** 只交换服务端已持有的两件物品，客户端快照用于识别过期点击。 */
public record InventoryCrateTerminal(int request, long source, ItemStack cursor, ItemStack installed) implements IServerboundPacket {
    public static final Type<InventoryCrateTerminal> TYPE = IPacket.type(AnvilcraftPlasticraft.of("inventory_crate_terminal"));
    private static final StreamCodec<RegistryFriendlyByteBuf, ItemStack> STACK =
        ItemStack.validatedStreamCodec(ItemStack.OPTIONAL_UNTRUSTED_STREAM_CODEC);
    public static final StreamCodec<RegistryFriendlyByteBuf, InventoryCrateTerminal> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, InventoryCrateTerminal::request,
        ByteBufCodecs.LONG, InventoryCrateTerminal::source,
        STACK, InventoryCrateTerminal::cursor,
        STACK, InventoryCrateTerminal::installed,
        InventoryCrateTerminal::new
    );

    @Override
    public Type<InventoryCrateTerminal> type() {
        return TYPE;
    }

    @Override
    public void handleOnServer(Player player) {
        if (player instanceof ServerPlayer serverPlayer) {
            InventoryCrateAccess.swapTerminal(serverPlayer, this.source, this.cursor, this.installed);
            PacketDistributor.sendToPlayer(serverPlayer, new InventoryWindowResponse(this.request, 0, player.containerMenu.getCarried()));
        }
    }
}
