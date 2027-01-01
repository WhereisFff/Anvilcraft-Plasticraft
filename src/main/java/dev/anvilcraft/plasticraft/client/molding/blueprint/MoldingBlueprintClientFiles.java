package dev.anvilcraft.plasticraft.client.molding.blueprint;

import com.mojang.blaze3d.Blaze3D;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.client.gui.screen.PlasticMoldingChamberScreen;
import dev.anvilcraft.plasticraft.inventory.PlasticMoldingChamberMenu;
import dev.anvilcraft.plasticraft.molding.bake.MoldingModelBaker;
import dev.anvilcraft.plasticraft.molding.blueprint.BlueprintException;
import dev.anvilcraft.plasticraft.molding.blueprint.MoldingBlueprint;
import dev.anvilcraft.plasticraft.molding.blueprint.MoldingBlueprintCodec;
import dev.anvilcraft.plasticraft.molding.blueprint.MoldingBlueprintImporter;
import dev.anvilcraft.plasticraft.molding.blueprint.MoldingBlueprintLibrary;
import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.MoldingModelStreams;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;
import dev.anvilcraft.plasticraft.network.MoldingBlueprintUploadPacket;
import dev.anvilcraft.plasticraft.network.MoldingHeartbeatPacket;
import io.netty.buffer.Unpooled;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.network.connection.ConnectionType;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import org.jspecify.annotations.Nullable;

/** 每个连接目标和世界独立存放导入原件和导出副本，只有玩家确认的模型才会上传。 */
public final class MoldingBlueprintClientFiles {
    private static final String MESSAGE = "message.anvilcraftplasticraft.molding.";
    private static long scanId;

    private MoldingBlueprintClientFiles() {
    }

    public static void open(
        Player player,
        BlockPos chamberPos,
        UUID sessionId,
        String fileId,
        String text,
        UUID worldId,
        boolean openFolder
    ) {
        var minecraft = Minecraft.getInstance();
        if (!(minecraft.gui.screen() instanceof PlasticMoldingChamberScreen screen)
            || !(player.containerMenu instanceof PlasticMoldingChamberMenu menu)
            || !menu.isForChamber(chamberPos) || !menu.sessionId().equals(sessionId)) {
            return;
        }
        var local = minecraft.getSingleplayerServer();
        var remote = minecraft.getCurrentServer();
        if (local == null && remote == null) {
            return;
        }
        String target = local != null ? local.getWorldData().getLevelName() : remote.ip;
        String scope = (local != null ? "world:" : "server:") + target + "/" + worldId;
        long request = ++scanId;
        Path game = minecraft.gameDirectory.toPath().toAbsolutePath().normalize();
        Path root = game.resolve(AnvilcraftPlasticraft.MOD_ID).resolve("blueprints")
            .resolve(UUID.nameUUIDFromBytes(scope.getBytes(StandardCharsets.UTF_8)).toString());
        Path imports = root.resolve("imports");
        if (openFolder) {
            CompletableFuture.runAsync(() -> {
                try {
                    prepareFolder(game, root, fileId, text);
                    openDirectory(imports);
                } catch (IOException | BlueprintException exception) {
                    throw new CompletionException(exception);
                }
            }, Util.ioPool()).whenCompleteAsync((ignored, error) -> {
                if (error == null) {
                    return;
                }
                AnvilcraftPlasticraft.LOGGER.warn("打开模型文件夹 {} 失败", imports, error);
                if (request == scanId && minecraft.gui.screen() == screen && player.containerMenu == menu
                    && menu.sessionId().equals(sessionId)) {
                    menu.showTitleMessage(Component.translatable(MESSAGE + "open_folder_failed", imports.toString()));
                    try {
                        minecraft.keyboardHandler.setClipboard(imports.toString());
                    } catch (RuntimeException exception) {
                        AnvilcraftPlasticraft.LOGGER.warn("复制模型文件夹路径 {} 失败", imports, exception);
                    }
                }
            }, minecraft);
            return;
        }
        int remaining = MoldingBlueprintLibrary.MAX_LIBRARY_FILES - menu.blueprints().size();
        if (remaining <= 0) {
            menu.showTitleMessage(Component.translatable(MESSAGE + "library_full"));
            return;
        }
        Set<String> known = new HashSet<>();
        for (var row : menu.blueprints()) {
            if (row.ownerId().equals(player.getUUID())) {
                known.add(row.contentHash());
            }
        }
        ResourceManager resources = minecraft.getResourceManager();
        CompletableFuture.supplyAsync(() -> {
            try {
                prepareFolder(game, root, "", "");
            } catch (IOException | BlueprintException exception) {
                throw new CompletionException(exception);
            }
            return scan(imports, known, remaining, resources);
        }, Util.ioPool()).whenCompleteAsync((batch, error) -> {
            if (request != scanId || minecraft.gui.screen() != screen || player.containerMenu != menu
                || !menu.sessionId().equals(sessionId)) {
                return;
            }
            if (error != null) {
                menu.showTitleMessage(Component.translatable(MESSAGE + "import_failed", imports.getFileName().toString())
                    .append(" " + error.getMessage()));
                return;
            }
            if (!batch.failure().isEmpty()) {
                menu.showTitleMessage(Component.translatable(MESSAGE + "import_failed", batch.failure()));
            }
            if (!batch.models().isEmpty()) {
                confirm(minecraft, screen, menu, sessionId, target, batch, 0);
            }
        }, minecraft);
    }

    static Batch scan(Path root, Set<String> known, int remaining) {
        return scan(root, known, remaining, null);
    }

    private static Batch scan(Path root, Set<String> known, int remaining, @Nullable ResourceManager resources) {
        // 名称和分组会改变编码长度，使用与上传包相同的编码器测量。
        var encoded = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY, ConnectionType.NEOFORGE);
        int limit = Math.min(remaining, MoldingBlueprintUploadPacket.BATCH_SIZE);
        int bytes = 0;
        List<Candidate> models = new ArrayList<>();
        String failure = "";
        try (var files = Files.newDirectoryStream(root)) {
            for (Path path : files) {
                String filename = path.getFileName().toString();
                String lower = filename.toLowerCase(Locale.ROOT);
                if ((!lower.endsWith(".json") && !lower.endsWith(".bbmodel"))
                    || !Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
                    continue;
                }
                try {
                    var preview = MoldingBlueprintImporter.inspect(path, resources);
                    var translation = preview.suggestedTranslation();
                    var model = MoldingBlueprintImporter.translated(preview, translation);
                    String hash = MoldingBlueprint.contentHash(model);
                    if (known.contains(hash)) {
                        continue;
                    }
                    encoded.clear();
                    MoldingModelStreams.writeModel(encoded, model);
                    if (encoded.readableBytes() > MoldingBlueprintUploadPacket.MAX_MODELS_BYTES) {
                        throw new IOException("Model exceeds the upload size limit");
                    }
                    if (models.size() >= limit || bytes + encoded.readableBytes() > MoldingBlueprintUploadPacket.MAX_MODELS_BYTES) {
                        // 下一批实际上传前再做完整烘焙，超出工作区预算的文件不计入剩余候选。
                        if (!MoldingModelBaker.fitsWorkspaceBudget(model)) {
                            throw new BlueprintException("invalid_model", "Model exceeds the supported workspace budget");
                        }
                        return new Batch(List.copyOf(models), failure, true);
                    }
                    MoldingBlueprintImporter.validateImportedModel(model);
                    bytes += encoded.readableBytes();
                    known.add(hash);
                    models.add(new Candidate(filename, model, translation));
                } catch (IOException | BlueprintException | RuntimeException exception) {
                    failure = filename + " (" + exception.getMessage() + ")";
                }
            }
        } catch (IOException exception) {
            failure = root.getFileName() + " (" + exception.getMessage() + ")";
        } finally {
            encoded.release();
        }
        return new Batch(List.copyOf(models), failure, false);
    }

    private static void confirm(Minecraft minecraft, PlasticMoldingChamberScreen screen, PlasticMoldingChamberMenu menu,
                                UUID sessionId, String target, Batch batch, int first) {
        var message = Component.translatable(MESSAGE + "import_destination", target);
        int width = minecraft.getWindow().getGuiScaledWidth() - 50;
        int last = first;
        while (last < batch.models().size()) {
            var line = batch.models().get(last).label();
            var proposed = message.copy().append("\n").append(line);
            if (last > first && minecraft.font.split(proposed, width).size() > 10) {
                break;
            }
            message = proposed;
            last++;
        }
        if (!batch.failure().isEmpty()) {
            message.append("\n").append(Component.translatable(MESSAGE + "import_failed", batch.failure()));
        }
        if (batch.more()) {
            message.append("\n").append(Component.translatable(MESSAGE + "import_more"));
        }
        int next = last;
        minecraft.gui.setScreen(new ConfirmScreen(accepted -> {
            if (minecraft.player == null || minecraft.player.containerMenu != menu || !menu.sessionId().equals(sessionId)) {
                return;
            }
            if (accepted && next < batch.models().size()) {
                confirm(minecraft, screen, menu, sessionId, target, batch, next);
                return;
            }
            minecraft.gui.setScreen(screen);
            if (accepted) {
                ClientPacketDistributor.sendToServer(new MoldingBlueprintUploadPacket(menu.chamberPos(), sessionId,
                    batch.models().stream().map(Candidate::model).toList()));
            }
        }, Component.translatable(MESSAGE + "import_confirm"), message) {
            private int ticks;

            @Override
            public void tick() {
                super.tick();
                if (minecraft.player == null || minecraft.player.containerMenu != menu) {
                    minecraft.gui.setScreen(null);
                } else if (!menu.sessionId().equals(sessionId)) {
                    minecraft.gui.setScreen(screen);
                } else if (menu.writable() && ++this.ticks % 20 == 0) {
                    ClientPacketDistributor.sendToServer(new MoldingHeartbeatPacket(menu.chamberPos(), sessionId, menu.revision()));
                }
            }
        });
    }

    private static void openDirectory(Path imports) throws IOException {
        if (Util.getPlatform() != Util.OS.WINDOWS) {
            Blaze3D.openPath(imports);
            return;
        }
        // 让资源管理器自行处理目录，避免在游戏进程里通过 SDL 加载 Windows 外壳扩展。
        String systemRoot = System.getenv("SystemRoot");
        if (systemRoot == null || systemRoot.isBlank()) {
            throw new IOException("Windows system directory is unavailable");
        }
        new ProcessBuilder(Path.of(systemRoot, "explorer.exe").toString(), imports.toString()).start();
    }

    // 连续点击打开和刷新时，两个后台任务可能同时创建目录或写入同一份只读副本。
    static synchronized void prepareFolder(Path game, Path root, String fileId, String text) throws IOException, BlueprintException {
        createCheckedDirectory(game.resolve(AnvilcraftPlasticraft.MOD_ID));
        createCheckedDirectory(root.getParent());
        createCheckedDirectory(root);
        if (!root.toRealPath().startsWith(game.toRealPath())) {
            throw new IOException("Client blueprint directory escapes the game directory");
        }
        createCheckedDirectory(root.resolve("imports"));
        Path exports = root.resolve("exports");
        createCheckedDirectory(exports);
        if (!fileId.isEmpty()) {
            export(exports, fileId, text);
        }
    }

    private static void export(Path root, String fileId, String text) throws IOException, BlueprintException {
        if (!MoldingBlueprintLibrary.isSafeFileId(fileId)) {
            throw new IOException("Unsafe blueprint filename");
        }
        var blueprint = MoldingBlueprintCodec.decode(text);
        String stem = MoldingBlueprintLibrary.safeStem(MoldingBlueprintLibrary.displayName(fileId));
        String name = stem + "-r" + blueprint.fileRevision() + "-" + blueprint.contentHash().substring(0, 12) + ".json";
        Path path = root.resolve(name);
        if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) {
            writeReadOnly(path, text);
        }
    }

    private static void createCheckedDirectory(Path path) throws IOException {
        if (Files.exists(path, LinkOption.NOFOLLOW_LINKS)) {
            if (Files.isSymbolicLink(path) || !Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
                throw new IOException("Blueprint export path is not a real directory");
            }
            return;
        }
        Files.createDirectory(path);
        if (Files.isSymbolicLink(path)) throw new IOException("Blueprint export path is a symbolic link");
    }

    private static void writeReadOnly(Path target, String text) throws IOException {
        Path temporary = Files.createTempFile(target.getParent(), ".blueprint-export-", ".tmp");
        try {
            Files.writeString(
                temporary,
                text,
                StandardCharsets.UTF_8,
                StandardOpenOption.TRUNCATE_EXISTING,
                StandardOpenOption.WRITE
            );
            Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE);
            temporary = null;
            target.toFile().setReadOnly();
        } catch (AtomicMoveNotSupportedException exception) {
            throw new IOException("Filesystem does not support atomic blueprint exports", exception);
        } finally {
            if (temporary != null) Files.deleteIfExists(temporary);
        }
    }

    record Batch(List<Candidate> models, String failure, boolean more) {
    }

    record Candidate(String filename, EditableMoldingModel model, MoldingVec3 translation) {
        Component label() {
            if (this.translation.equals(MoldingVec3.ZERO)) {
                return Component.literal(this.filename);
            }
            return Component.translatable(MESSAGE + "import_translation_prompt", this.filename,
                this.translation.x(), this.translation.y(), this.translation.z());
        }
    }
}
