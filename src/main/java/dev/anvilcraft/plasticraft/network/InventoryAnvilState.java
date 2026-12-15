package dev.anvilcraft.plasticraft.network;

import dev.anvilcraft.lib.v2.network.packet.IClientboundPacket;
import dev.anvilcraft.lib.v2.network.packet.IPacket;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.client.gui.screen.InventoryAnvilScreen;
import dev.anvilcraft.plasticraft.inventory.HardenedResinAnvilMenu;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** 同一响应内返回输入、结果、等级费用与鼠标物品，避免借用原菜单的槽位编号。 */
public record InventoryAnvilState(
    long source, ItemStack left, ItemStack right, ItemStack result, ItemStack cursor,
    int cost, boolean allowed, boolean valid, boolean click
) implements IClientboundPacket {
    public static final Type<InventoryAnvilState> TYPE = IPacket.type(AnvilcraftPlasticraft.of("inventory_anvil_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, InventoryAnvilState> STREAM_CODEC = StreamCodec.of(
        (buffer, state) -> {
            buffer.writeLong(state.source);
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, state.left);
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, state.right);
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, state.result);
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, state.cursor);
            buffer.writeVarInt(state.cost);
            buffer.writeBoolean(state.allowed);
            buffer.writeBoolean(state.valid);
            buffer.writeBoolean(state.click);
        },
        buffer -> new InventoryAnvilState(
            buffer.readLong(),
            ItemStack.OPTIONAL_STREAM_CODEC.decode(buffer),
            ItemStack.OPTIONAL_STREAM_CODEC.decode(buffer),
            ItemStack.OPTIONAL_STREAM_CODEC.decode(buffer),
            ItemStack.OPTIONAL_STREAM_CODEC.decode(buffer),
            buffer.readVarInt(), buffer.readBoolean(), buffer.readBoolean(), buffer.readBoolean()
        )
    );

    public static InventoryAnvilState of(InventoryAnvilAction action, HardenedResinAnvilMenu menu, ItemStack cursor, Player player) {
        return new InventoryAnvilState(action.source(), menu.getSlot(0).getItem().copy(), menu.getSlot(1).getItem().copy(),
            menu.getSlot(2).getItem().copy(), cursor.copy(), menu.getCost(), menu.getSlot(2).mayPickup(player), true, !action.renaming());
    }

    public static InventoryAnvilState invalid(long source) {
        return new InventoryAnvilState(source, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, 0, false, false, false);
    }

    @Override
    public Type<InventoryAnvilState> type() {
        return TYPE;
    }

    @Override
    public void handleOnClient(Player player) {
        InventoryAnvilScreen.accept(this);
    }
}
