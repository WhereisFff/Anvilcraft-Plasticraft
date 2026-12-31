package dev.anvilcraft.plasticraft.client.renderer;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** 同组宿主以首个模型为坐标系，只缓存相对姿态、实际壳面和观察者所在半空间一致的裁剪结果。 */
final class StickerIntersections {
    private static final Cache<List<Source>, List<PlasticRenderGeometry.Batch>> CUTS = CacheBuilder.newBuilder()
        .maximumWeight(65536).weigher((List<Source> key, List<PlasticRenderGeometry.Batch> meshes) ->
            Math.max(1, key.stream().mapToInt(Source::vertexCount).sum()
                + meshes.stream().mapToInt(PlasticRenderGeometry.Batch::vertexCount).sum()))
        .expireAfterAccess(30, TimeUnit.SECONDS).build();

    private StickerIntersections() {
    }

    interface Source {
        void collect(List<StickerLayers.Polygon> output);

        int vertexCount();
    }

    record Ink(EntityStickerRenderer.Batch mesh, Matrix4f relative, RenderType type,
               int light, int overlay, BitSet visible) implements Source {
        @Override
        public int vertexCount() {
            return mesh.vertexCount();
        }

        @Override
        public void collect(List<StickerLayers.Polygon> output) {
            var pose = new PoseStack();
            pose.mulPose(relative);
            mesh.polygons(pose.last(), type, light, overlay, null, visible, output);
        }
    }

    static final class Shell implements Source {
        private final PlasticRenderGeometry.Batch mesh;
        private final int hash;

        Shell(PlasticRenderGeometry.Batch mesh) {
            this.mesh = mesh;
            this.hash = 31 * System.identityHashCode(mesh.type) + Arrays.hashCode(mesh.vertices);
        }

        @Override
        public int vertexCount() {
            return mesh.vertexCount();
        }

        @Override
        public boolean equals(@Nullable Object other) {
            return other instanceof Shell shell && hash == shell.hash && mesh.type == shell.mesh.type
                && Arrays.equals(mesh.vertices, shell.mesh.vertices);
        }

        @Override
        public int hashCode() {
            return hash;
        }

        @Override
        public void collect(List<StickerLayers.Polygon> output) {
            mesh.collectPolygons(output, null, mesh.type);
        }
    }

    static List<PlasticRenderGeometry.Batch> cut(List<Source> sources) {
        var known = CUTS.getIfPresent(sources);
        if (known != null) {
            return known;
        }
        var polygons = new ArrayList<StickerLayers.Polygon>();
        sources.forEach(source -> source.collect(polygons));
        var meshes = new ArrayList<PlasticRenderGeometry.Batch>();
        var identity = new PoseStack();
        var position = new Vector3f();
        var normal = new Vector3f();
        // 每个分割平面都来自已选中的贴纸可见面。只要眼点未跨越其中任意一面，远近遍历顺序就相同。
        StickerLayers.sortPlanes(polygons, null, layer -> {
            for (var polygon : layer) {
                if (meshes.isEmpty() || meshes.getLast().type != polygon.type()) {
                    meshes.add(new PlasticRenderGeometry.Batch(polygon.type(), 0));
                }
                polygon.emit(identity.last(), meshes.getLast(), position, normal);
            }
        });
        var result = List.copyOf(meshes);
        CUTS.put(List.copyOf(sources), result);
        return result;
    }

    static void clear() {
        CUTS.invalidateAll();
    }

    static void cleanUp() {
        CUTS.cleanUp();
    }
}
