package dev.anvilcraft.plasticraft.network;

import dev.anvilcraft.lib.v2.network.packet.IPacket;
import dev.anvilcraft.lib.v2.network.packet.IServerboundPacket;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.inventory.InventoryWindowSession;
import dev.anvilcraft.plasticraft.molding.product.ChuteContents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** 背包溜槽的按钮和槽位共用会话，槽号始终独立于父容器的排列。 */
public record InventoryChuteAction(
    long source, int slot, int button, ClickType input, boolean creative, ItemStack cursor
) implements IServerboundPacket {
    public static final Type<InventoryChuteAction> TYPE = IPacket.type(AnvilcraftPlasticraft.of("inventory_chute_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, InventoryChuteAction> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_LONG, InventoryChuteAction::source,
        ByteBufCodecs.VAR_INT, InventoryChuteAction::slot,
        ByteBufCodecs.VAR_INT, InventoryChuteAction::button,
        StreamCodec.of(RegistryFriendlyByteBuf::writeEnum, buffer -> buffer.readEnum(ClickType.class)), InventoryChuteAction::input,
        ByteBufCodecs.BOOL, InventoryChuteAction::creative,
        ItemStack.validatedStreamCodec(ItemStack.OPTIONAL_STREAM_CODEC), InventoryChuteAction::cursor,
        InventoryChuteAction::new
    );

    public boolean valid(int bound) {
        // 拖拽将全部目标编码为九位掩码，服务端能在同一次会话校验内完成分配。
        if (this.input == ClickType.QUICK_CRAFT) {
            return this.slot > 0 && this.slot < (1 << ChuteContents.SLOTS) && this.button >= 0 && this.button <= 2;
        }
        if (this.slot == -1) {
            return this.button >= 0 && this.input == ClickType.PICKUP;
        }
        if (this.slot >= ChuteContents.SLOTS) {
            int index = this.slot - ChuteContents.SLOTS;
            return index < Inventory.INVENTORY_SIZE && index != bound && this.input == ClickType.QUICK_MOVE
                && (this.button == 0 || this.button == 1);
        }
        if (this.slot < 0) {
            return false;
        }
        return switch (this.input) {
            case PICKUP, QUICK_MOVE, THROW -> this.button == 0 || this.button == 1;
            case SWAP -> this.button != bound && (Inventory.isHotbarSlot(this.button) || this.button == Inventory.SLOT_OFFHAND);
            case CLONE -> this.button == 2;
            case PICKUP_ALL -> this.button == 0;
            default -> false;
        };
    }

    @Override
    public Type<InventoryChuteAction> type() {
        return TYPE;
    }

    @Override
    public void handleOnServer(Player player) {
        if (player instanceof ServerPlayer serverPlayer) {
            PacketDistributor.sendToPlayer(serverPlayer, InventoryWindowSession.useChute(serverPlayer, this));
        }
    }
}
