package dev.anvilcraft.plasticraft.network;

import dev.anvilcraft.lib.v2.network.packet.IClientboundPacket;
import dev.anvilcraft.lib.v2.network.packet.IPacket;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.client.molding.blueprint.MoldingBlueprintClientFiles;
import dev.anvilcraft.plasticraft.molding.blueprint.MoldingBlueprintCodec;
import dev.anvilcraft.plasticraft.molding.blueprint.MoldingBlueprintSummary;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.player.Player;

import java.util.UUID;

/** 客户端按连接目标和世界标识隔离导入目录，选中模型单独导出。 */
public record MoldingBlueprintOpenPacket(
    BlockPos chamberPos,
    UUID sessionId,
    String fileId,
    String text,
    UUID worldId,
    boolean openFolder
) implements IClientboundPacket {
    public static final Type<MoldingBlueprintOpenPacket> TYPE = IPacket.type(
        AnvilcraftPlasticraft.of("molding_blueprint_open")
    );
    public static final StreamCodec<RegistryFriendlyByteBuf, MoldingBlueprintOpenPacket> STREAM_CODEC = StreamCodec.of(
        (buffer, packet) -> {
            buffer.writeBlockPos(packet.chamberPos);
            buffer.writeUUID(packet.sessionId);
            buffer.writeUtf(packet.fileId, MoldingBlueprintSummary.MAX_FILE_ID_LENGTH);
            buffer.writeUtf(packet.text, MoldingBlueprintCodec.MAX_TEXT_BYTES);
            buffer.writeUUID(packet.worldId);
            buffer.writeBoolean(packet.openFolder);
        },
        buffer -> new MoldingBlueprintOpenPacket(
            buffer.readBlockPos(),
            buffer.readUUID(),
            buffer.readUtf(MoldingBlueprintSummary.MAX_FILE_ID_LENGTH),
            buffer.readUtf(MoldingBlueprintCodec.MAX_TEXT_BYTES),
            buffer.readUUID(),
            buffer.readBoolean()
        )
    );

    @Override
    public Type<MoldingBlueprintOpenPacket> type() {
        return TYPE;
    }

    @Override
    public void handleOnClient(Player player) {
        MoldingBlueprintClientFiles.open(
            player,
            this.chamberPos,
            this.sessionId,
            this.fileId,
            this.text,
            this.worldId,
            this.openFolder
        );
    }
}
