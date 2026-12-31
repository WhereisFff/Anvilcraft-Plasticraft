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

/** 创造物品栏仅同步槽位，仓储存取额外需要当前鼠标物品。校验与原版创造槽位保持一致。 */
public record InventoryCrateCursor(long source, ItemStack stack) implements IServerboundPacket {
    public static final Type<InventoryCrateCursor> TYPE = IPacket.type(AnvilcraftPlasticraft.of("inventory_crate_cursor"));
    public static final StreamCodec<RegistryFriendlyByteBuf, InventoryCrateCursor> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.LONG, InventoryCrateCursor::source,
        ItemStack.validatedStreamCodec(ItemStack.OPTIONAL_UNTRUSTED_STREAM_CODEC), InventoryCrateCursor::stack,
        InventoryCrateCursor::new
    );

    @Override
    public Type<InventoryCrateCursor> type() {
        return TYPE;
    }

    @Override
    public void handleOnServer(Player player) {
        if (player instanceof ServerPlayer serverPlayer) {
            InventoryCrateAccess.creativeCursor(serverPlayer, this.source, this.stack);
        }
    }
}
