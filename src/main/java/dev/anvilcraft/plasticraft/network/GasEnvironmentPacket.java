package dev.anvilcraft.plasticraft.network;

import dev.anvilcraft.lib.v2.network.packet.IClientboundPacket;
import dev.anvilcraft.lib.v2.network.packet.IPacket;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.client.renderer.GasEnvironmentRenderer;
import dev.anvilcraft.plasticraft.recipe.GasEnvironment;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.player.Player;

/** 仅同步出口和流量，客户端据此合并相邻气体的边界。零流量移除对应出口。 */
public record GasEnvironmentPacket(BlockPos source, BlockPos center, GasEnvironment gas, int rate) implements IClientboundPacket {
    public static final Type<GasEnvironmentPacket> TYPE = IPacket.type(AnvilcraftPlasticraft.of("gas_environment"));
    public static final StreamCodec<RegistryFriendlyByteBuf, GasEnvironmentPacket> STREAM_CODEC = StreamCodec.composite(
        BlockPos.STREAM_CODEC, GasEnvironmentPacket::source,
        BlockPos.STREAM_CODEC, GasEnvironmentPacket::center,
        ByteBufCodecs.idMapper(index -> GasEnvironment.values()[index], GasEnvironment::ordinal), GasEnvironmentPacket::gas,
        ByteBufCodecs.VAR_INT, GasEnvironmentPacket::rate,
        GasEnvironmentPacket::new
    );

    @Override
    public Type<GasEnvironmentPacket> type() {
        return TYPE;
    }

    @Override
    public void handleOnClient(Player player) {
        GasEnvironmentRenderer.update(player.level(), this);
    }
}
