package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.CompactVectorArray;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexSorting;
import dev.anvilcraft.plasticraft.client.button.MountedBlockProjection;
import dev.anvilcraft.plasticraft.entity.collision.PlasticConvexShape;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPattern;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.FaceInfo;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.block.dispatch.SingleVariant;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.feature.CustomFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.SimpleModelWrapper;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Direction;
import net.minecraft.world.item.DyeColor;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

public final class StickerFrames implements AutoCloseable {
    static final int LIGHT = 0x00F000F0;
    static final int OVERLAY = 0x000A0000;
    final TextureAtlasSprite sprite;
    private final SpriteContents contents = MissingTextureAtlasSprite.create();
    private final ByteBufferBuilder memory = new ByteBufferBuilder(1 << 20);
    private final MeshBatches buffers = new MeshBatches(this.memory);
    private final CameraRenderState camera = new CameraRenderState();
    private final SingleVariant cube;

    StickerFrames() {
        this.sprite = new TextureAtlasSprite(TextureAtlas.LOCATION_BLOCKS, this.contents, 256, 256, 64, 16, 0) {};
        var material = new BakedQuad.MaterialInfo(this.sprite, ChunkSectionLayer.SOLID,
            RenderTypes.itemCutout(TextureAtlas.LOCATION_BLOCKS), RenderTypes.itemCutoutGlint(TextureAtlas.LOCATION_BLOCKS),
            RenderTypes.itemCutoutGlintSpecial(TextureAtlas.LOCATION_BLOCKS), -1, null, 0, true);
        var quads = new QuadCollection.Builder();
        var min = new Vector3f();
        var max = new Vector3f(1);
        for (Direction direction : Direction.values()) {
            var side = FaceInfo.fromFacing(direction);
            quads.addUnculledFace(new BakedQuad(side.getVertexInfo(0).select(min, max), side.getVertexInfo(1).select(min, max),
                side.getVertexInfo(2).select(min, max), side.getVertexInfo(3).select(min, max),
                UVPair.pack(0, 0), UVPair.pack(0, 1), UVPair.pack(1, 1), UVPair.pack(1, 0), direction, material));
        }
        this.cube = new SingleVariant(new SimpleModelWrapper(quads.build(), true, new Material.Baked(this.sprite, false)));
    }

    public static EntitySticker ink(int color) {
        var plane = new EntitySticker.Plane(Direction.UP.getUnitVec3(), 1);
        var ink = new ImprintPattern(2, 1, new int[]{color, 0x800033FF});
        var patches = StickerSamples.CUBE.paint(plane, new EntitySticker.Point(0.5, 0.5), ink);
        return new EntitySticker(new UUID(0, 1), PlasticMaterial.CLEAR, DyeColor.WHITE, plane, patches);
    }

    public static EntityStickerRenderer.Surface surface(EntityStickerRenderer.Pass pass) {
        var atlas = new StickerAtlas(64, new StickerRenderBenchmarkTest.Pages());
        var sheets = List.of(ink(0xFFFF3300));
        var mesh = EntityStickerRenderer.bake(sheets, atlas,
            back -> new EntityStickerRenderer.Texture(TextureAtlas.LOCATION_BLOCKS, 0, 0, 1, 1, null));
        return new EntityStickerRenderer.Surface(mesh, pass);
    }

    public record Submission(int vertices, boolean depth, boolean deferred) {}

    public static Submission submit(MountedBlockProjection.Frame frame, PoseStack pose) {
        if (!RenderSystem.isOnRenderThread()) {
            RenderSystem.initRenderThread();
        }
        try (var fixture = new StickerFrames()) {
            var storage = new SubmitNodeStorage();
            frame.submit(pose, storage, fixture.camera, LIGHT, OVERLAY, 0);
            fixture.buffers.render(storage);
            var types = fixture.buffers.types;
            return new Submission(fixture.buffers.vertices, types.stream().anyMatch(type -> !type.hasBlending()),
                types.stream().anyMatch(StickerRenderTypes::isDeferred));
        }
    }

    interface Paint {
        void render(List<EntitySticker> sheets, PoseStack pose, PlasticRenderGeometry buffers, boolean glass, boolean depth);
    }

    interface Shell {
        void emit(PoseStack pose, VertexConsumer output);
    }

    interface Placement {
        void apply(int index, PoseStack pose);
    }

    record Result(int vertices, int types, int batches, double micros) {}

    void cube(PoseStack pose, VertexConsumer output) {
        PlasticBlockModel.render(pose.last(), output, this.cube, 1, 1, 1, LIGHT, OVERLAY);
    }

    Result measure(String name, List<List<EntitySticker>> hosts, boolean glass, Paint paint, int repeats) {
        return measure(name, hosts, glass, paint, repeats,
            (index, pose) -> pose.translate((index % 8 - 3.5) * 1.5, (index / 8 - 1.5) * 1.5, -12 - index / 8), this::cube, null);
    }

    Result measure(String name, List<List<EntitySticker>> hosts, boolean glass, Paint paint, int repeats,
                   Placement placement, Shell shell, @Nullable PlasticConvexShape convex) {
        int frames = hosts.size() == 1 ? repeats : 1;
        double[] times = new double[11];
        int warmed = 0;
        long warmUntil = System.nanoTime() + 800_000_000L;
        do {
            frame(hosts, glass, paint, placement, shell, convex);
            warmed++;
        } while (warmed < 96 || System.nanoTime() < warmUntil);
        for (int sample = 0; sample < times.length; sample++) {
            long start = System.nanoTime();
            int completed = 0;
            long elapsed;
            do {
                for (int frame = 0; frame < frames; frame++) {
                    frame(hosts, glass, paint, placement, shell, convex);
                }
                completed += frames;
                elapsed = System.nanoTime() - start;
            } while (elapsed < 6_000_000L);
            times[sample] = elapsed / (completed * 1000d);
        }
        Arrays.sort(times);
        var result = new Result(this.buffers.vertices, this.buffers.types.size(), this.buffers.batches, times[times.length / 2]);
        System.out.printf(Locale.ROOT, "%s hosts=%d faces=%d vertices=%d types=%d batches=%d cpu_us=%.2f%n",
            name, hosts.size(), result.vertices / 4, result.vertices, result.types, result.batches, result.micros);
        return result;
    }

    private void frame(List<List<EntitySticker>> hosts, boolean glass, Paint paint,
                       Placement placement, Shell shell, @Nullable PlasticConvexShape convex) {
        this.buffers.reset();
        var storage = new SubmitNodeStorage();
        var shells = new PlasticRenderGeometry();
        var depth = new PlasticRenderGeometry();
        if (glass && hosts.stream().anyMatch(host -> !host.isEmpty())) {
            shells.trackCubes();
        }
        var base = new PoseStack();
        var type = glass ? ClearPlasticRenderTypes.molded(TextureAtlas.LOCATION_BLOCKS)
            : RenderTypes.entityCutoutCull(TextureAtlas.LOCATION_BLOCKS);
        for (int index = hosts.size() - 1; index >= 0; index--) {
            var pose = new PoseStack();
            placement.apply(index, pose);
            var entity = glass ? shells : new PlasticRenderGeometry();
            int first = glass ? entity.beginCube() : -1;
            var sheets = hosts.get(index);
            if (!sheets.isEmpty()) {
                if (glass) {
                    paint.render(sheets, pose, depth, true, true);
                }
                paint.render(sheets, pose, entity, glass, false);
            }
            shell.emit(pose, entity.getBuffer(type));
            if (glass) {
                if (convex == null) {
                    entity.endCube(first, pose);
                } else {
                    entity.endConvex(first, pose, convex);
                }
            } else {
                entity.submit(base, storage, this.camera);
            }
        }
        if (glass) {
            depth.groupOpaqueMaterials();
            shells.sortWorldStickers(new Matrix4f());
            depth.submitParts(base, storage, this.camera);
            shells.submitWorldLayers(base, storage, this.camera);
        }
        this.buffers.render(storage);
    }

    @Override
    public void close() {
        this.memory.close();
        this.contents.close();
    }

    // 保留原版顶点编码与透明索引排序，在每个实际可刷批边界读取 MeshData 的大小。
    private static final class MeshBatches implements PlasticVertexSource {
        private final ByteBufferBuilder sharedBuffer;
        private final Set<RenderType> types = new HashSet<>();
        private @Nullable RenderType type;
        private @Nullable BufferBuilder builder;
        private int batches;
        private int vertices;

        private MeshBatches(ByteBufferBuilder memory) {
            this.sharedBuffer = memory;
        }

        private void render(SubmitNodeStorage storage) {
            storage.drainPhases(phase -> {
                phase.sortInto((node, ordered) -> {
                    if (node instanceof CustomFeatureRenderer.Submit custom) {
                        custom.customGeometryRenderer().render(custom.pose(), getBuffer(custom.renderType()));
                    }
                });
                endBatch();
            });
        }

        private void reset() {
            this.types.clear();
            this.batches = 0;
            this.vertices = 0;
        }

        @Override
        public VertexConsumer getBuffer(RenderType next) {
            if (next != this.type || this.builder == null) {
                endBatch();
                this.type = next;
                this.builder = new BufferBuilder(this.sharedBuffer, next.primitiveTopology(), next.format());
            }
            return this.builder;
        }

        private void endBatch() {
            if (this.builder == null || this.type == null) {
                return;
            }
            try (MeshData mesh = this.builder.build()) {
                if (mesh != null) {
                    this.types.add(this.type);
                    this.batches++;
                    this.vertices += mesh.drawState().vertexCount();
                    if (this.type.sortOnUpload()) {
                        var centers = new CompactVectorArray(mesh.drawState().vertexCount() / 4);
                        MeshData.decodeQuadCentroids(mesh.vertexBuffer(), mesh.drawState().vertexCount(), this.type.format(), centers, 0);
                        var sort = new MeshData.SortState(centers, mesh.drawState().indexType());
                        try (var indices = sort.buildSortedIndexBuffer(this.sharedBuffer, VertexSorting.DISTANCE_TO_ORIGIN)) {
                            if (indices == null || indices.size() == 0) {
                                throw new AssertionError("透明批次缺少排序索引");
                            }
                        }
                    }
                }
            }
            this.builder = null;
            this.type = null;
        }
    }
}
