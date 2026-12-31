package dev.anvilcraft.plasticraft.network;

import dev.anvilcraft.lib.v2.network.packet.IClientboundPacket;
import dev.anvilcraft.lib.v2.network.packet.IPacket;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.client.gui.screen.PlasticCrateScreen;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;

/** 使用服务端授予的仓储来源打开本体板条箱界面。 */
public record MoldedPlasticCrateOpenPacket(BlockPos source, Component title, PlasticMaterial material, DyeColor dye)
    implements IClientboundPacket {
    public static final Type<MoldedPlasticCrateOpenPacket> TYPE = IPacket.type(AnvilcraftPlasticraft.of("molded_crate_open"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MoldedPlasticCrateOpenPacket> STREAM_CODEC = StreamCodec.composite(
        BlockPos.STREAM_CODEC, MoldedPlasticCrateOpenPacket::source,
        ComponentSerialization.STREAM_CODEC, MoldedPlasticCrateOpenPacket::title,
        StreamCodec.of(RegistryFriendlyByteBuf::writeEnum, buffer -> buffer.readEnum(PlasticMaterial.class)),
        MoldedPlasticCrateOpenPacket::material,
        DyeColor.STREAM_CODEC, MoldedPlasticCrateOpenPacket::dye,
        MoldedPlasticCrateOpenPacket::new
    );

    @Override
    public Type<MoldedPlasticCrateOpenPacket> type() {
        return TYPE;
    }

    @Override
    public void handleOnClient(Player player) {
        player.level().playSound(player, player.blockPosition(), SoundEvents.BARREL_OPEN, SoundSource.BLOCKS, 1f, 1f);
        PlasticCrateScreen.open(this.source, this.title, this.material, this.dye);
    }
}
