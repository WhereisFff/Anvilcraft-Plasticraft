package dev.anvilcraft.plasticraft.molding.blueprint;

import dev.anvilcraft.plasticraft.block.PlasticMoldingMachineState;
import dev.anvilcraft.plasticraft.block.entity.PlasticMoldingChamberBlockEntity;
import dev.anvilcraft.plasticraft.molding.machine.MoldingFormingMode;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.UUID;

/** 成型舱、磁盘槽与共享文件之间的服务端事务。 */
public final class MoldingBlueprintService {
    private MoldingBlueprintService() {
    }

    public static OperationResult storeModel(
        ServerPlayer player,
        PlasticMoldingChamberBlockEntity chamber,
        UUID sessionId,
        long baseRevision,
        String expectedDiskToken,
        boolean overwriteConfirmed
    ) throws BlueprintException {
        requireDiskSession(chamber, player, sessionId, baseRevision, false);
        ItemStack currentDisk = requireDisk(chamber);
        verifyDisk(currentDisk, expectedDiskToken, overwriteConfirmed);

        MinecraftServer server = player.level().getServer();
        if (server == null) throw failure("server_unavailable", "Server is unavailable");
        long time = System.currentTimeMillis();
        MoldingBlueprint blueprint = MoldingBlueprint.create(
            chamber.model(),
            player.getUUID(),
            player.getGameProfile().name(),
            time
        );
        ItemStack replacement = MoldingBlueprintDisk.writeCopy(currentDisk, blueprint);
        MoldingBlueprintLibrary.StoredBlueprint stored = MoldingBlueprintLibrary.saveNew(server, blueprint);
        try {
            chamber.inventory().setItem(PlasticMoldingChamberBlockEntity.DISK_SLOT, replacement);
            chamber.inventory().setChanged();
        } catch (RuntimeException exception) {
            MoldingBlueprintLibrary.rollbackNew(server, stored);
            throw new BlueprintException("disk_write_failed", exception.getMessage(), exception);
        }
        return new OperationResult(stored.fileId(), stored.blueprint().fileRevision());
    }

    public static OperationResult transferImprint(ServerPlayer player, PlasticMoldingChamberBlockEntity chamber, UUID sessionId,
                                                  long baseRevision, String expectedDiskToken, boolean confirmed,
                                                  MoldingBlueprintDiskAction action) throws BlueprintException {
        requireDiskSession(chamber, player, sessionId, baseRevision, true);
        ItemStack disk = requireDisk(chamber);
        var draft = chamber.sessionSnapshot(player, sessionId);
        if (action == MoldingBlueprintDiskAction.STORE_IMPRINT) {
            verifyDisk(disk, expectedDiskToken, confirmed);
            if (draft.imprintPattern().meltCost() == 0) {
                throw failure("imprint_empty", "");
            }
            chamber.inventory().setItem(PlasticMoldingChamberBlockEntity.DISK_SLOT,
                MoldingBlueprintDisk.writeImprint(disk, draft.imprintPattern(), draft.imprintWallpaper()));
            chamber.inventory().setChanged();
        } else if (action == MoldingBlueprintDiskAction.LOAD_IMPRINT) {
            verifyDisk(disk, expectedDiskToken, true);
            var imprint = MoldingBlueprintDisk.readImprint(disk).orElseThrow(() -> failure("imprint_disk_invalid", ""));
            if (!confirmed && draft.imprintPattern().meltCost() > 0) {
                throw failure("imprint_confirm_load", "");
            }
            var result = chamber.editImprint(player, sessionId, baseRevision, imprint.pattern(), imprint.wallpaper());
            if (!result.accepted()) {
                throw failure(result.reason(), "");
            }
        } else {
            throw new IllegalArgumentException("Unsupported imprint disk action " + action);
        }
        return new OperationResult("", 0);
    }

    public static OperationResult writeSharedModelToDisk(
        ServerPlayer player,
        PlasticMoldingChamberBlockEntity chamber,
        UUID sessionId,
        long baseRevision,
        String fileId,
        long fileRevision,
        String expectedDiskToken,
        boolean overwriteConfirmed
    ) throws BlueprintException {
        requireDiskSession(chamber, player, sessionId, baseRevision, false);
        ItemStack currentDisk = requireDisk(chamber);
        MinecraftServer server = player.level().getServer();
        if (server == null) throw failure("server_unavailable", "Server is unavailable");
        MoldingBlueprint blueprint = MoldingBlueprintLibrary.read(server, fileId, fileRevision);
        boolean alreadyStored = MoldingBlueprintDisk.read(currentDisk)
            .filter(existing -> existing.name().equals(blueprint.name())
                && existing.modelHash().equals(blueprint.modelHash()))
            .isPresent();
        verifyDisk(currentDisk, expectedDiskToken, overwriteConfirmed || alreadyStored);
        ItemStack replacement = MoldingBlueprintDisk.writeCopy(currentDisk, blueprint);
        chamber.inventory().setItem(PlasticMoldingChamberBlockEntity.DISK_SLOT, replacement);
        chamber.inventory().setChanged();
        return new OperationResult(fileId, blueprint.fileRevision());
    }

    public static OperationResult loadDiskModel(
        ServerPlayer player,
        PlasticMoldingChamberBlockEntity chamber,
        UUID sessionId,
        long baseRevision,
        String expectedDiskToken,
        boolean draftOverwriteConfirmed
    ) throws BlueprintException {
        requireDiskSession(chamber, player, sessionId, baseRevision, false);
        ItemStack currentDisk = requireDisk(chamber);
        if (!MoldingBlueprintDisk.stateToken(currentDisk).equals(expectedDiskToken)) {
            throw failure("stale_disk", "The disk changed before the operation completed");
        }
        MoldingBlueprint blueprint = MoldingBlueprintDisk.read(currentDisk)
            .orElseThrow(() -> failure("invalid_disk_blueprint", "The structure disk has no valid molding blueprint"));
        if (chamber.machineState() != PlasticMoldingMachineState.EDITABLE) {
            throw failure("not_editable", "Unlock the chamber before loading a disk");
        }
        if (chamber.moldedClayBalls() != 0) throw failure("reserved_clay", "Return reserved clay before loading a disk");
        if (chamber.batchFluidAmount() != 0) {
            throw failure("drain_batch_first", "Drain the molding region before loading a disk");
        }
        boolean hasDraft = !chamber.model().isEmpty();
        if (hasDraft && !draftOverwriteConfirmed) {
            throw failure("confirm_model_overwrite", "Loading this disk will replace the current draft");
        }
        PlasticMoldingChamberBlockEntity.MachineOutcome outcome = chamber.replaceEditableModel(
            blueprint.model(),
            baseRevision
        );
        if (!outcome.accepted()) throw failure(outcome.reason(), outcome.reason());
        return new OperationResult("", blueprint.fileRevision());
    }

    private static void requireDiskSession(
        PlasticMoldingChamberBlockEntity chamber,
        ServerPlayer player,
        UUID sessionId,
        long baseRevision,
        boolean imprintDisk
    ) throws BlueprintException {
        PlasticMoldingChamberBlockEntity.MachineOutcome outcome = chamber.validateBlueprintSession(
            player,
            sessionId,
            baseRevision
        );
        if (!outcome.accepted()) throw failure(outcome.reason(), outcome.reason());
        boolean editable = chamber.machineState() == PlasticMoldingMachineState.EDITABLE;
        MoldingFormingMode mode = editable ? chamber.formingMode() : chamber.cycleFormingMode();
        // 切换工作界面前发出的磁盘请求也必须服从当前压印周期的编辑锁。
        boolean imprint = mode == MoldingFormingMode.IMPRINTING;
        if (imprint != imprintDisk || imprint && !editable) {
            throw failure("not_editable", "");
        }
    }

    private static ItemStack requireDisk(PlasticMoldingChamberBlockEntity chamber) throws BlueprintException {
        ItemStack disk = chamber.inventory().getItem(PlasticMoldingChamberBlockEntity.DISK_SLOT);
        if (!MoldingBlueprintDisk.isStructureDisk(disk)) {
            throw failure("missing_disk", "Place an AnvilCraft structure disk in the slot");
        }
        return disk;
    }

    private static void verifyDisk(
        ItemStack disk,
        String expectedDiskToken,
        boolean overwriteConfirmed
    ) throws BlueprintException {
        String currentToken = MoldingBlueprintDisk.stateToken(disk);
        if (!currentToken.equals(expectedDiskToken)) {
            throw failure("stale_disk", "The disk changed before the operation completed");
        }
        if (!currentToken.isEmpty() && !overwriteConfirmed) {
            throw failure("confirm_disk_overwrite", "The disk already contains data");
        }
    }

    private static BlueprintException failure(String reason, String detail) {
        return new BlueprintException(reason, detail);
    }

    public record OperationResult(String selectedFileId, long fileRevision) {
    }
}
