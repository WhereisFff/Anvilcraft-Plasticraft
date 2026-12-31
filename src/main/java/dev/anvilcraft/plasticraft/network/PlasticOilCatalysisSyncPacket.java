package dev.anvilcraft.plasticraft.network;

import dev.anvilcraft.lib.v2.network.packet.IClientboundPacket;
import dev.anvilcraft.lib.v2.network.packet.IPacket;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.client.renderer.PlasticOilCatalysisRenderer;
import dev.anvilcraft.plasticraft.recipe.PlasticOilCatalysis.Reaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.Optional;
import java.util.UUID;

/** 将指定反应位置的催化进度同步给客户端渲染器。 */
public record PlasticOilCatalysisSyncPacket(
    BlockPos pos,
    Optional<UUID> owner,
    Optional<Reaction> reaction,
    float progress,
    float progressPerTick,
    long serverGameTime
) implements IClientboundPacket {
    private static final StreamCodec<RegistryFriendlyByteBuf, Reaction> REACTION = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, Reaction::layer,
        FluidStack.STREAM_CODEC, Reaction::input,
        FluidStack.STREAM_CODEC, Reaction::result,
        Reaction::new
    );

    public static final Type<PlasticOilCatalysisSyncPacket> TYPE = IPacket.type(
        AnvilcraftPlasticraft.of("plastic_oil_catalysis_sync")
    );
    public static final StreamCodec<RegistryFriendlyByteBuf, PlasticOilCatalysisSyncPacket> STREAM_CODEC = StreamCodec.composite(
        BlockPos.STREAM_CODEC,
        PlasticOilCatalysisSyncPacket::pos,
        ByteBufCodecs.optional(UUIDUtil.STREAM_CODEC),
        PlasticOilCatalysisSyncPacket::owner,
        ByteBufCodecs.optional(REACTION),
        PlasticOilCatalysisSyncPacket::reaction,
        ByteBufCodecs.FLOAT,
        PlasticOilCatalysisSyncPacket::progress,
        ByteBufCodecs.FLOAT,
        PlasticOilCatalysisSyncPacket::progressPerTick,
        ByteBufCodecs.VAR_LONG,
        PlasticOilCatalysisSyncPacket::serverGameTime,
        PlasticOilCatalysisSyncPacket::new
    );

    @Override
    public Type<PlasticOilCatalysisSyncPacket> type() {
        return TYPE;
    }

    @Override
    public void handleOnClient(Player player) {
        PlasticOilCatalysisRenderer.handleSync(player.level(), this);
    }
}
