package dev.anvilcraft.plasticraft.network;

import dev.anvilcraft.lib.v2.codec.StreamCodecUtil;
import dev.anvilcraft.lib.v2.network.packet.IPacket;
import dev.anvilcraft.lib.v2.network.packet.IServerboundPacket;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.button.ButtonCaps;
import dev.dubhe.anvilcraft.init.block.ModBlocks;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;

public record SwitchButtonBasePacket(InteractionHand hand, DyeColor color, boolean wasBase) implements IServerboundPacket {
    public static final Type<SwitchButtonBasePacket> TYPE = IPacket.type(AnvilcraftPlasticraft.of("switch_button_base"));
    public static final StreamCodec<ByteBuf, SwitchButtonBasePacket> STREAM_CODEC = StreamCodec.composite(
        StreamCodecUtil.enumStreamCodec(InteractionHand.class), SwitchButtonBasePacket::hand,
        DyeColor.STREAM_CODEC, SwitchButtonBasePacket::color,
        ByteBufCodecs.BOOL, SwitchButtonBasePacket::wasBase,
        SwitchButtonBasePacket::new
    );

    @Override
    public Type<SwitchButtonBasePacket> type() {
        return TYPE;
    }

    @Override
    public void handleOnServer(Player player) {
        ItemStack stack = player.getItemInHand(this.hand);
        if (player.isSpectator() || !stack.is(ModBlocks.BIG_RED_BUTTON.asItem())
            || stack.getOrDefault(DataComponents.BASE_COLOR, DyeColor.RED) != this.color
            || ButtonCaps.isBare(stack) != this.wasBase) {
            return;
        }
        ItemStack material = ButtonCaps.switchBase(stack);
        if (!material.isEmpty()) {
            player.getInventory().placeItemBackInInventory(material, Prediction.SERVER_ONLY);
        }
    }
}
