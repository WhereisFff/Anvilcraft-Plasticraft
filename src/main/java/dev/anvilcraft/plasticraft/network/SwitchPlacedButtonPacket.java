package dev.anvilcraft.plasticraft.network;

import dev.anvilcraft.lib.v2.codec.StreamCodecUtil;
import dev.anvilcraft.lib.v2.network.packet.IPacket;
import dev.anvilcraft.lib.v2.network.packet.IServerboundPacket;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.button.ButtonCap;
import dev.anvilcraft.plasticraft.button.ButtonCaps;
import dev.dubhe.anvilcraft.block.entity.BigRedButtonBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

public record SwitchPlacedButtonPacket(BlockPos pos, Vec3 hit, boolean wasBare) implements IServerboundPacket {
    public static final Type<SwitchPlacedButtonPacket> TYPE = IPacket.type(AnvilcraftPlasticraft.of("switch_placed_button"));
    public static final StreamCodec<FriendlyByteBuf, SwitchPlacedButtonPacket> STREAM_CODEC = StreamCodec.composite(
        BlockPos.STREAM_CODEC, SwitchPlacedButtonPacket::pos, StreamCodecUtil.VEC3, SwitchPlacedButtonPacket::hit,
        ByteBufCodecs.BOOL, SwitchPlacedButtonPacket::wasBare, SwitchPlacedButtonPacket::new
    );

    @Override
    public Type<SwitchPlacedButtonPacket> type() {
        return TYPE;
    }

    @Override
    public void handleOnServer(Player player) {
        var level = player.level();
        if (!player.isAlive() || player.isSpectator() || !player.mayBuild() || !level.hasChunkAt(this.pos)
            || !level.mayInteract(player, this.pos) || !(level.getBlockEntity(this.pos) instanceof BigRedButtonBlockEntity button)
            || this.wasBare != ButtonCaps.isBare(button.components()) || ButtonCaps.visibleHit(player, button, this.hit, false) == null) {
            return;
        }
        var material = ButtonCaps.material(button.components());
        ButtonCaps.set(button, this.wasBare ? null : ButtonCap.BASE, null, null);
        if (material != null) {
            player.getInventory().placeItemBackInInventory(material.create(), Prediction.SERVER_ONLY);
        }
    }
}
