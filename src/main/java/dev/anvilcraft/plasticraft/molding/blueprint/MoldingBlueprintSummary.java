package dev.anvilcraft.plasticraft.molding.blueprint;

import net.minecraft.network.RegistryFriendlyByteBuf;

import java.util.UUID;

/** 共享列表只同步渲染和权限判断所需的有界元数据。 */
public record MoldingBlueprintSummary(
    String fileId,
    long fileToken,
    String name,
    UUID ownerId,
    String ownerName,
    String modelHash,
    String contentHash,
    long updatedAt,
    boolean pinned
) {
    public static final int MAX_FILE_ID_LENGTH = MoldingBlueprintLibrary.MAX_FILE_ID_LENGTH;

    public MoldingBlueprintSummary {
        if (!MoldingBlueprintLibrary.isSafeFileId(fileId)) throw new IllegalArgumentException("Invalid blueprint file id");
        if (fileToken < 1L) {
            throw new IllegalArgumentException("Invalid blueprint file token");
        }
        if (name.isBlank() || name.length() > 64) throw new IllegalArgumentException("Invalid blueprint summary name");
        if (ownerName.isBlank() || ownerName.length() > MoldingBlueprint.MAX_OWNER_NAME_LENGTH) {
            throw new IllegalArgumentException("Invalid blueprint summary owner");
        }
        if (modelHash.length() != 64 || contentHash.length() != 64) {
            throw new IllegalArgumentException("Invalid blueprint summary hash");
        }
    }

    static MoldingBlueprintSummary of(MoldingBlueprintLibrary.StoredBlueprint file, boolean pinned) {
        MoldingBlueprint blueprint = file.blueprint();
        return new MoldingBlueprintSummary(
            file.fileId(),
            file.fileToken(),
            blueprint.name(),
            blueprint.ownerId(),
            blueprint.ownerName(),
            blueprint.modelHash(),
            blueprint.contentHash(),
            blueprint.updatedAt(),
            pinned
        );
    }

    public String displayName() {
        return MoldingBlueprintLibrary.displayName(this.fileId);
    }

    public void write(RegistryFriendlyByteBuf buffer) {
        buffer.writeUtf(this.fileId, MAX_FILE_ID_LENGTH);
        buffer.writeVarLong(this.fileToken);
        buffer.writeUtf(this.name, 64);
        buffer.writeUUID(this.ownerId);
        buffer.writeUtf(this.ownerName, MoldingBlueprint.MAX_OWNER_NAME_LENGTH);
        buffer.writeUtf(this.modelHash, 64);
        buffer.writeUtf(this.contentHash, 64);
        buffer.writeVarLong(this.updatedAt);
        buffer.writeBoolean(this.pinned);
    }

    public static MoldingBlueprintSummary read(RegistryFriendlyByteBuf buffer) {
        return new MoldingBlueprintSummary(
            buffer.readUtf(MAX_FILE_ID_LENGTH),
            buffer.readVarLong(),
            buffer.readUtf(64),
            buffer.readUUID(),
            buffer.readUtf(MoldingBlueprint.MAX_OWNER_NAME_LENGTH),
            buffer.readUtf(64),
            buffer.readUtf(64),
            buffer.readVarLong(),
            buffer.readBoolean()
        );
    }
}
