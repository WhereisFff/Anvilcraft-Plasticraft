package dev.anvilcraft.plasticraft.network;

import dev.anvilcraft.lib.v2.codec.StreamCodecUtil;
import dev.anvilcraft.lib.v2.network.packet.IPacket;
import dev.anvilcraft.lib.v2.network.packet.IServerboundPacket;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.entity.PlasticEntityOrientation;
import dev.anvilcraft.plasticraft.init.PlasticraftDataComponents;
import dev.anvilcraft.plasticraft.item.AbstractPlasticEntityItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** 服务端按手和物品栏位置修改当前物品堆。 */
public record LockPlasticPlacementPacket(InteractionHand hand, byte slot, Item item, byte orientation) implements IServerboundPacket {
    private static final byte UNLOCK = -2;
    public static final Type<LockPlasticPlacementPacket> TYPE = IPacket.type(AnvilcraftPlasticraft.of("lock_plastic_placement"));
    public static final StreamCodec<RegistryFriendlyByteBuf, LockPlasticPlacementPacket> STREAM_CODEC = StreamCodec.composite(
        StreamCodecUtil.enumStreamCodec(InteractionHand.class), LockPlasticPlacementPacket::hand,
        ByteBufCodecs.BYTE, LockPlasticPlacementPacket::slot,
        ByteBufCodecs.registry(Registries.ITEM), LockPlasticPlacementPacket::item,
        ByteBufCodecs.BYTE, LockPlasticPlacementPacket::orientation,
        LockPlasticPlacementPacket::new
    );

    /** 解除固定沿用放置轮盘的手持物品校验，保留其余组件。 */
    public static LockPlasticPlacementPacket unlock(InteractionHand hand, byte slot, Item item) {
        return new LockPlasticPlacementPacket(hand, slot, item, UNLOCK);
    }

    @Override
    public Type<LockPlasticPlacementPacket> type() {
        return TYPE;
    }

    @Override
    public void handleOnServer(Player player) {
        ItemStack stack = player.getItemInHand(this.hand);
        if (!player.isAlive() || player.isSpectator() || stack.isEmpty() || !(stack.getItem() instanceof AbstractPlasticEntityItem<?>)
            || stack.getItem() != this.item
            || this.hand == InteractionHand.MAIN_HAND && player.getInventory().getSelectedSlot() != this.slot) {
            return;
        }
        var component = PlasticraftDataComponents.PLACEMENT_ORIENTATION.get();
        if (this.orientation == UNLOCK) {
            stack.remove(component);
        } else if (PlasticEntityOrientation.isValidPacked(this.orientation)) {
            stack.set(component, PlasticEntityOrientation.unpack(this.orientation));
        } else {
            return;
        }
        player.getInventory().setChanged();
    }
}
