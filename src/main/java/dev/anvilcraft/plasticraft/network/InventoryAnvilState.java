package dev.anvilcraft.plasticraft.network;

import dev.anvilcraft.lib.v2.network.packet.IClientboundPacket;
import dev.anvilcraft.lib.v2.network.packet.IPacket;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.client.gui.screen.InventoryAnvilScreen;
import dev.anvilcraft.plasticraft.inventory.HardenedResinAnvilMenu;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** 同一响应内返回输入、结果、等级费用与鼠标物品，避免借用原菜单的槽位编号。 */
public record InventoryAnvilState(
    long source, ItemStack left, ItemStack right, ItemStack result, ItemStack cursor,
    int cost, boolean allowed, boolean valid, boolean click
) implements IClientboundPacket {
    public static final Type<InventoryAnvilState> TYPE = IPacket.type(AnvilcraftPlasticraft.of("inventory_anvil_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, InventoryAnvilState> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.LONG, InventoryAnvilState::source,
        ItemStack.OPTIONAL_STREAM_CODEC, InventoryAnvilState::left,
        ItemStack.OPTIONAL_STREAM_CODEC, InventoryAnvilState::right,
        ItemStack.OPTIONAL_STREAM_CODEC, InventoryAnvilState::result,
        ItemStack.OPTIONAL_STREAM_CODEC, InventoryAnvilState::cursor,
        ByteBufCodecs.VAR_INT, InventoryAnvilState::cost,
        ByteBufCodecs.BOOL, InventoryAnvilState::allowed,
        ByteBufCodecs.BOOL, InventoryAnvilState::valid,
        ByteBufCodecs.BOOL, InventoryAnvilState::click,
        InventoryAnvilState::new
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
