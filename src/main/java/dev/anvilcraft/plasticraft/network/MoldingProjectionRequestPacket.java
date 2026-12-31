package dev.anvilcraft.plasticraft.network;

import dev.anvilcraft.lib.v2.network.packet.IPacket;
import dev.anvilcraft.lib.v2.network.packet.IServerboundPacket;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.block.entity.PlasticMoldingChamberBlockEntity;
import dev.anvilcraft.plasticraft.inventory.PlasticMoldingChamberMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.network.PacketDistributor;

/** 菜单失步要恢复草稿和权限，区块观察者只需补发投影模型。 */
public record MoldingProjectionRequestPacket(BlockPos chamberPos, long revision) implements IServerboundPacket {
    public static final Type<MoldingProjectionRequestPacket> TYPE = IPacket.type(
        AnvilcraftPlasticraft.of("molding_projection_request")
    );
    public static final StreamCodec<RegistryFriendlyByteBuf, MoldingProjectionRequestPacket> STREAM_CODEC = StreamCodec.of(
        (buffer, packet) -> {
            buffer.writeBlockPos(packet.chamberPos);
            buffer.writeVarLong(packet.revision);
        },
        buffer -> new MoldingProjectionRequestPacket(buffer.readBlockPos(), buffer.readVarLong())
    );

    @Override
    public Type<MoldingProjectionRequestPacket> type() {
        return TYPE;
    }

    @Override
    public void handleOnServer(Player player) {
        if (!(player instanceof ServerPlayer viewer) || !viewer.level().isLoaded(this.chamberPos)) {
            return;
        }
        if (viewer.containerMenu instanceof PlasticMoldingChamberMenu menu && menu.isForChamber(this.chamberPos)) {
            var chamber = MoldingPacketAccess.chamber(viewer, this.chamberPos, menu.sessionId());
            if (chamber != null) {
                var snapshot = chamber.sessionSnapshot(viewer, menu.sessionId());
                PacketDistributor.sendToPlayer(viewer, MoldingSessionSnapshotPacket.of(this.chamberPos, snapshot, ""));
            }
        } else if (viewer.getChunkTrackingView().contains(ChunkPos.containing(this.chamberPos))
            && viewer.level().getBlockEntity(this.chamberPos) instanceof PlasticMoldingChamberBlockEntity chamber
            && chamber.revision() > this.revision) {
            PacketDistributor.sendToPlayer(viewer,
                new MoldingProjectionSnapshotPacket(this.chamberPos, chamber.revision(), chamber.model()));
        }
    }
}
