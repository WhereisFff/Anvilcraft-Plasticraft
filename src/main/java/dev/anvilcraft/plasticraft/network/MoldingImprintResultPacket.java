package dev.anvilcraft.plasticraft.network;

import dev.anvilcraft.lib.v2.network.packet.IClientboundPacket;
import dev.anvilcraft.lib.v2.network.packet.IPacket;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.inventory.PlasticMoldingChamberMenu;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPattern;
import dev.anvilcraft.plasticraft.molding.session.MoldingSessionSnapshot;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.UUID;

/** 压印编辑只向当前查看成型舱的玩家同步像素，不重复传输和烘焙三维模型。 */
public record MoldingImprintResultPacket(BlockPos chamberPos, UUID sessionId, long revision,
                                        ImprintPattern pattern, boolean wallpaper, String reason) implements IClientboundPacket {
    public static final Type<MoldingImprintResultPacket> TYPE = IPacket.type(AnvilcraftPlasticraft.of("molding_imprint_result"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MoldingImprintResultPacket> STREAM_CODEC = StreamCodec.of(
        (buffer, packet) -> {
            buffer.writeBlockPos(packet.chamberPos);
            buffer.writeUUID(packet.sessionId);
            buffer.writeVarLong(packet.revision);
            ImprintPattern.STREAM_CODEC.encode(buffer, packet.pattern);
            buffer.writeBoolean(packet.wallpaper);
            buffer.writeUtf(packet.reason, 64);
        },
        buffer -> new MoldingImprintResultPacket(buffer.readBlockPos(), buffer.readUUID(), buffer.readVarLong(),
            ImprintPattern.STREAM_CODEC.decode(buffer), buffer.readBoolean(), buffer.readUtf(64))
    );

    @Override
    public Type<MoldingImprintResultPacket> type() {
        return TYPE;
    }

    static void send(ServerPlayer sender, BlockPos pos, MoldingSessionSnapshot snapshot, boolean broadcast, String reason) {
        for (ServerPlayer viewer : sender.level().players()) {
            if ((viewer == sender || broadcast) && viewer.containerMenu instanceof PlasticMoldingChamberMenu menu
                && menu.isForChamber(pos)) {
                PacketDistributor.sendToPlayer(viewer, new MoldingImprintResultPacket(pos, menu.sessionId(), snapshot.revision(),
                    snapshot.imprintPattern(), snapshot.imprintWallpaper(), reason));
            }
        }
    }

    @Override
    public void handleOnClient(Player player) {
        if (player.containerMenu instanceof PlasticMoldingChamberMenu menu && menu.isForChamber(this.chamberPos)
            && menu.sessionId().equals(this.sessionId)) {
            if (this.revision < menu.revision()) {
                return;
            }
            if (this.revision > menu.revision() + 1 || !this.reason.isEmpty() && this.revision != menu.revision()) {
                ClientPacketDistributor.sendToServer(new MoldingProjectionRequestPacket(this.chamberPos, menu.revision()));
            }
            menu.applyImprintResponse(this.revision, this.pattern, this.wallpaper);
            if (!this.reason.isEmpty()) {
                menu.showTitleMessage(Component.translatable("message.anvilcraftplasticraft.molding." + this.reason));
            }
        }
    }
}
