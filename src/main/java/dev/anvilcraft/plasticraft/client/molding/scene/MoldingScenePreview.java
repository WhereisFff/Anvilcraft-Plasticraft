package dev.anvilcraft.plasticraft.client.molding.scene;

import com.mojang.logging.LogUtils;
import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.ForkJoinPool;

/** 每个视口最多执行一次遮蔽计算，编辑时同步显示方向光，完成后只接纳当前模型的结果。 */
public final class MoldingScenePreview {
    private static final Logger LOGGER = LogUtils.getLogger();
    private final Executor executor;
    private volatile @Nullable EditableMoldingModel model;
    private @Nullable EditorSceneMesh mesh;
    private @Nullable CompletableFuture<EditorSceneMesh> lighting;
    private boolean requested;

    public MoldingScenePreview() {
        this(ForkJoinPool.commonPool());
    }

    MoldingScenePreview(Executor executor) {
        this.executor = executor;
    }

    public EditorSceneMesh update(long revision, EditableMoldingModel current, boolean dragging) {
        if (this.model != current || this.mesh == null) {
            this.model = current;
            this.requested = false;
            this.mesh = MoldingSceneBuilder.buildModel(revision, current, false);
        }
        if (this.lighting != null && this.lighting.isDone()) {
            try {
                var shaded = this.lighting.join();
                if (this.requested) {
                    this.mesh = shaded;
                }
            } catch (CompletionException failure) {
                if (!(failure.getCause() instanceof CancellationException)) {
                    LOGGER.warn("Failed to compute molding viewport lighting for revision {}", revision, failure);
                }
            }
            this.lighting = null;
        }
        if (!dragging && !this.requested && this.lighting == null && !this.mesh.parts().isEmpty()) {
            this.requested = true;
            this.lighting = CompletableFuture.supplyAsync(() -> {
                if (this.model != current) {
                    throw new CancellationException();
                }
                return MoldingSceneBuilder.buildModel(revision, current, true, () -> this.model != current);
            }, this.executor);
        }
        if (this.mesh.staticRevision() != revision) {
            this.mesh = new EditorSceneMesh(revision, 0, this.mesh.parts());
        }
        return this.mesh;
    }

    public void clear() {
        this.model = null;
        this.mesh = null;
        this.requested = false;
    }
}
