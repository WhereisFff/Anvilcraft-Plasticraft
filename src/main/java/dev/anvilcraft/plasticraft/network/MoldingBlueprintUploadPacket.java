package dev.anvilcraft.plasticraft.network;

import dev.anvilcraft.lib.v2.network.packet.IPacket;
import dev.anvilcraft.lib.v2.network.packet.IServerboundPacket;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.molding.blueprint.BlueprintException;
import dev.anvilcraft.plasticraft.molding.blueprint.MoldingBlueprintLibrary;
import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.MoldingModelStreams;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** 只传玩家确认的可编辑模型，源文件、贴图和路径保留在客户端。 */
public record MoldingBlueprintUploadPacket(
    BlockPos chamberPos,
    UUID sessionId,
    List<EditableMoldingModel> models
) implements IServerboundPacket {
    public static final int BATCH_SIZE = 8;
    public static final int MAX_MODELS_BYTES = 512 * 1024;
    public static final Type<MoldingBlueprintUploadPacket> TYPE = IPacket.type(
        AnvilcraftPlasticraft.of("molding_blueprint_upload")
    );
    public static final StreamCodec<RegistryFriendlyByteBuf, MoldingBlueprintUploadPacket> STREAM_CODEC = StreamCodec.of(
        (buffer, packet) -> {
            buffer.writeBlockPos(packet.chamberPos);
            buffer.writeUUID(packet.sessionId);
            buffer.writeVarInt(packet.models.size());
            int start = buffer.writerIndex();
            for (var model : packet.models) {
                MoldingModelStreams.writeModel(buffer, model);
                checkSize(buffer.writerIndex() - start);
            }
        },
        buffer -> {
            BlockPos pos = buffer.readBlockPos();
            UUID session = buffer.readUUID();
            int count = buffer.readVarInt();
            if (count <= 0 || count > BATCH_SIZE) {
                throw new IllegalArgumentException("Invalid model upload count");
            }
            int start = buffer.readerIndex();
            var models = new ArrayList<EditableMoldingModel>(count);
            for (int index = 0; index < count; index++) {
                models.add(MoldingModelStreams.readModel(buffer));
                checkSize(buffer.readerIndex() - start);
            }
            return new MoldingBlueprintUploadPacket(pos, session, models);
        }
    );

    public MoldingBlueprintUploadPacket {
        models = List.copyOf(models);
        if (models.isEmpty() || models.size() > BATCH_SIZE) {
            throw new IllegalArgumentException("Invalid model upload count");
        }
    }

    private static void checkSize(int bytes) {
        if (bytes > MAX_MODELS_BYTES) {
            throw new IllegalArgumentException("Molding upload exceeds the encoded model size limit");
        }
    }

    @Override
    public Type<MoldingBlueprintUploadPacket> type() {
        return TYPE;
    }

    @Override
    public void handleOnServer(Player player) {
        if (!(player instanceof ServerPlayer serverPlayer)
            || MoldingPacketAccess.chamber(serverPlayer, this.chamberPos, this.sessionId) == null) {
            return;
        }
        try {
            var result = MoldingBlueprintLibrary.importModels(serverPlayer, this.models);
            PacketDistributor.sendToPlayer(serverPlayer,
                new MoldingBlueprintListPacket(this.chamberPos, result.summaries(), result.selectedFileId()));
            MoldingBlueprintResultPacket.send(serverPlayer, this.chamberPos, "blueprint_uploaded", "");
        } catch (BlueprintException | IllegalArgumentException exception) {
            String reason = exception instanceof BlueprintException failure ? failure.reason() : "invalid_import";
            MoldingBlueprintResultPacket.send(serverPlayer, this.chamberPos, reason, exception.getMessage());
        }
    }
}
