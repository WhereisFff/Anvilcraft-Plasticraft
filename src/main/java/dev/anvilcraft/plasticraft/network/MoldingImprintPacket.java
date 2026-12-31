package dev.anvilcraft.plasticraft.network;

import dev.anvilcraft.lib.v2.network.packet.IPacket;
import dev.anvilcraft.lib.v2.network.packet.IServerboundPacket;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPattern;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.UUID;

/** 画笔松开后提交整张小画布，使一次笔画只占一个会话修订。 */
public record MoldingImprintPacket(BlockPos chamberPos, UUID sessionId, long baseRevision,
                                  ImprintPattern pattern, boolean wallpaper) implements IServerboundPacket {
    public static final Type<MoldingImprintPacket> TYPE = IPacket.type(AnvilcraftPlasticraft.of("molding_imprint"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MoldingImprintPacket> STREAM_CODEC = StreamCodec.of(
        (buffer, packet) -> {
            buffer.writeBlockPos(packet.chamberPos);
            buffer.writeUUID(packet.sessionId);
            buffer.writeVarLong(packet.baseRevision);
            ImprintPattern.STREAM_CODEC.encode(buffer, packet.pattern);
            buffer.writeBoolean(packet.wallpaper);
        },
        buffer -> new MoldingImprintPacket(buffer.readBlockPos(), buffer.readUUID(), buffer.readVarLong(),
            ImprintPattern.STREAM_CODEC.decode(buffer), buffer.readBoolean())
    );

    @Override
    public Type<MoldingImprintPacket> type() {
        return TYPE;
    }

    @Override
    public void handleOnServer(Player player) {
        if (!(player instanceof ServerPlayer sender)) {
            return;
        }
        var chamber = MoldingPacketAccess.chamber(sender, this.chamberPos, this.sessionId);
        if (chamber == null) {
            return;
        }
        var result = chamber.editImprint(sender, this.sessionId, this.baseRevision, this.pattern, this.wallpaper);
        var snapshot = chamber.sessionSnapshot(sender, this.sessionId);
        MoldingImprintResultPacket.send(sender, this.chamberPos, snapshot, result.accepted(), result.reason());
    }
}
