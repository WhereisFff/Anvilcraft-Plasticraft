package dev.anvilcraft.plasticraft.network;

import dev.anvilcraft.lib.v2.network.packet.IPacket;
import dev.anvilcraft.lib.v2.network.packet.IServerboundPacket;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.inventory.InventoryWindowSession;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;

/** 背包砧只接受三个砧槽的操作和名称编辑。生存模式的指针始终取自实际菜单。 */
public record InventoryAnvilAction(
    long source, int slot, int button, ClickType input, String name, boolean creative, ItemStack cursor
) implements IServerboundPacket {
    public static final Type<InventoryAnvilAction> TYPE = IPacket.type(AnvilcraftPlasticraft.of("inventory_anvil_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, InventoryAnvilAction> STREAM_CODEC = NeoForgeStreamCodecs.composite(
        ByteBufCodecs.VAR_LONG, InventoryAnvilAction::source,
        ByteBufCodecs.VAR_INT, InventoryAnvilAction::slot,
        ByteBufCodecs.VAR_INT, InventoryAnvilAction::button,
        StreamCodec.of(RegistryFriendlyByteBuf::writeEnum, buffer -> buffer.readEnum(ClickType.class)), InventoryAnvilAction::input,
        ByteBufCodecs.stringUtf8(AnvilMenu.MAX_NAME_LENGTH), InventoryAnvilAction::name,
        ByteBufCodecs.BOOL, InventoryAnvilAction::creative,
        ItemStack.validatedStreamCodec(ItemStack.OPTIONAL_STREAM_CODEC), InventoryAnvilAction::cursor,
        InventoryAnvilAction::new
    );

    public static InventoryAnvilAction rename(long source, String name) {
        return new InventoryAnvilAction(source, -1, 0, ClickType.PICKUP, name, false, ItemStack.EMPTY);
    }

    public boolean renaming() {
        return this.slot == -1;
    }

    public boolean valid(int sourceSlot) {
        if (this.renaming()) {
            return this.name.length() <= AnvilMenu.MAX_NAME_LENGTH;
        }
        if (this.slot < 0 || this.slot > AnvilMenu.RESULT_SLOT) {
            return false;
        }
        return switch (this.input) {
            case PICKUP, QUICK_MOVE, THROW -> this.button == 0 || this.button == 1;
            case SWAP -> this.button != sourceSlot && (Inventory.isHotbarSlot(this.button) || this.button == Inventory.SLOT_OFFHAND);
            case CLONE -> this.button == 2;
            default -> false;
        };
    }

    @Override
    public Type<InventoryAnvilAction> type() {
        return TYPE;
    }

    @Override
    public void handleOnServer(Player player) {
        if (player instanceof ServerPlayer serverPlayer) {
            var result = InventoryWindowSession.useAnvil(serverPlayer, this);
            PacketDistributor.sendToPlayer(serverPlayer, result == null ? InventoryAnvilState.invalid(this.source) : result);
        }
    }
}
