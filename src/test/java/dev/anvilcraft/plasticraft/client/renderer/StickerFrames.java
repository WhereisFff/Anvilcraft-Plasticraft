package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.sun.management.ThreadMXBean;
import dev.anvilcraft.plasticraft.entity.collision.PlasticConvexShape;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPattern;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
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
    private final List<BakedQuad> cube;

    StickerFrames() {
        this.sprite = new TextureAtlasSprite(TextureAtlas.LOCATION_BLOCKS, this.contents, 256, 256, 64, 16) {};
        this.cube = Arrays.stream(Direction.values()).map(side ->
            ImprintOcclusionTest.face(side, this.sprite, ImprintOcclusionTest.Model.CUBE)).toList();
    }

    public static EntitySticker ink(int color) {
        var plane = new EntitySticker.Plane(Vec3.atLowerCornerOf(Direction.UP.getNormal()), 1);
        var ink = new ImprintPattern(2, 1, new int[]{color, 0x800033FF});
        var patches = StickerSamples.CUBE.paint(plane, new EntitySticker.Point(0.5, 0.5), ink);
        return new EntitySticker(new UUID(0, 1), PlasticMaterial.CLEAR, DyeColor.WHITE, plane, patches);
    }

    public static EntityStickerRenderer.Surface surface(EntityStickerRenderer.Pass pass, List<EntitySticker> sheets) {
        var atlas = new StickerAtlas(64, new StickerRenderBenchmarkTest.Pages());
        var mesh = EntityStickerRenderer.bake(sheets, atlas,
            back -> new EntityStickerRenderer.Texture(TextureAtlas.LOCATION_BLOCKS, 0, 0, 1, 1, null));
        return new EntityStickerRenderer.Surface(mesh, pass);
    }

    public record Submitted(int shellVertices, int depthVertices) {}

    public static Submitted submit(EntityStickerRenderer.Surface surface, PoseStack pose, boolean world) {
        try (var shellMemory = new ByteBufferBuilder(1 << 16); var depthMemory = new ByteBufferBuilder(1 << 16)) {
            var shell = new MeshBatches(shellMemory);
            var depth = new MeshBatches(depthMemory);
            surface.render(pose, shell, world ? depth : null, LIGHT, OVERLAY);
            shell.endBatch();
            depth.endBatch();
            return new Submitted(shell.vertices, depth.vertices);
        }
    }

    interface Paint {
        void render(List<EntitySticker> sheets, PoseStack pose, MultiBufferSource buffers, boolean glass, boolean depth);
    }

    interface Shell {
        void emit(PoseStack pose, VertexConsumer output);
    }

    interface Placement {
        void apply(int index, PoseStack pose);
    }

    record Result(int vertices, int types, int batches, double micros) {}

    void cube(PoseStack pose, VertexConsumer output) {
        for (var quad : this.cube) {
            output.putBulkData(pose.last(), quad, 1, 1, 1, 1, LIGHT, OVERLAY);
        }
    }

    Result measure(String name, List<List<EntitySticker>> hosts, boolean glass, Paint paint, int repeats) {
        return measure(name, hosts, glass, paint, repeats,
            (index, pose) -> pose.translate((index % 8 - 3.5) * 1.5, (index / 8 - 1.5) * 1.5, -12 - index / 8), this::cube, null);
    }

    Result measure(String name, List<List<EntitySticker>> hosts, boolean glass, Paint paint, int repeats,
                   Placement placement, Shell shell, @Nullable PlasticConvexShape convex) {
        int frames = hosts.size() == 1 ? repeats : 1;
        double[] times = new double[11];
        double[] bytesPerFrame = new double[times.length];
        var allocations = ManagementFactory.getPlatformMXBean(ThreadMXBean.class);
        boolean countBytes = allocations != null && allocations.isThreadAllocatedMemorySupported();
        if (countBytes && !allocations.isThreadAllocatedMemoryEnabled()) {
            allocations.setThreadAllocatedMemoryEnabled(true);
        }
        int warmed = 0;
        long warmUntil = System.nanoTime() + 800_000_000L;
        do {
            frame(hosts, glass, paint, placement, shell, convex);
            warmed++;
        } while (warmed < 96 || System.nanoTime() < warmUntil);
        for (int sample = 0; sample < times.length; sample++) {
            long allocatedBefore = countBytes ? allocations.getCurrentThreadAllocatedBytes() : 0;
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
            bytesPerFrame[sample] = countBytes ? (allocations.getCurrentThreadAllocatedBytes() - allocatedBefore) / (double) completed
                : Double.NaN;
            times[sample] = elapsed / (completed * 1000d);
        }
        Arrays.sort(times);
        Arrays.sort(bytesPerFrame);
        var result = new Result(this.buffers.vertices, this.buffers.types.size(), this.buffers.batches, times[times.length / 2]);
        System.out.printf(Locale.ROOT, "%s hosts=%d faces=%d vertices=%d types=%d batches=%d cpu_us=%.2f alloc_bytes_per_frame=%.0f%n",
            name, hosts.size(), result.vertices / 4, result.vertices, result.types, result.batches, result.micros,
            bytesPerFrame[bytesPerFrame.length / 2]);
        return result;
    }

    private void frame(List<List<EntitySticker>> hosts, boolean glass, Paint paint,
                       Placement placement, Shell shell, @Nullable PlasticConvexShape convex) {
        this.buffers.reset();
        var shells = new StickerGeometry();
        var depth = new StickerGeometry();
        if (glass && hosts.stream().anyMatch(host -> !host.isEmpty())) {
            shells.trackCubes();
        }
        var base = new PoseStack();
        var type = glass ? ClearPlasticRenderTypes.molded(TextureAtlas.LOCATION_BLOCKS)
            : RenderType.entityCutout(TextureAtlas.LOCATION_BLOCKS);
        for (int index = hosts.size() - 1; index >= 0; index--) {
            var pose = new PoseStack();
            placement.apply(index, pose);
            var colors = glass ? shells : new StickerGeometry();
            int first = glass ? shells.beginCube() : -1;
            var sheets = hosts.get(index);
            if (!sheets.isEmpty()) {
                if (glass) {
                    paint.render(sheets, pose, depth, true, true);
                }
                paint.render(sheets, pose, colors, glass, false);
            }
            shell.emit(pose, colors.getBuffer(type));
            if (glass) {
                if (convex == null) {
                    shells.endCube(first, pose);
                } else {
                    shells.endConvex(first, pose, convex);
                }
            } else {
                colors.draw(base, this.buffers, false, StickerRenderTarget.CURRENT);
            }
        }
        if (glass) {
            depth.groupOpaqueMaterials();
            depth.draw(base, this.buffers, false, StickerRenderTarget.CURRENT);
            this.buffers.endBatch();
            shells.draw(base, this.buffers, false, StickerRenderTarget.WORLD);
        }
        this.buffers.endBatch();
    }

    @Override
    public void close() {
        this.memory.close();
        this.contents.close();
    }

    // 保留原版顶点编码与透明索引排序，在每个实际可刷批边界读取 MeshData 的大小。
    private static final class MeshBatches extends MultiBufferSource.BufferSource {
        private final Set<RenderType> types = new HashSet<>();
        private @Nullable RenderType type;
        private @Nullable BufferBuilder builder;
        private int batches;
        private int vertices;

        private MeshBatches(ByteBufferBuilder memory) {
            super(memory, new LinkedHashMap<>());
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
                this.builder = new BufferBuilder(this.sharedBuffer, next.mode(), next.format());
            }
            return this.builder;
        }

        @Override
        public void endBatch(RenderType target) {
            if (this.type == target) {
                endBatch();
            }
        }

        @Override
        public void endBatch() {
            if (this.builder == null || this.type == null) {
                return;
            }
            try (MeshData mesh = this.builder.build()) {
                if (mesh != null) {
                    this.types.add(this.type);
                    this.batches++;
                    this.vertices += mesh.drawState().vertexCount();
                    if (this.type.sortOnUpload()) {
                        mesh.sortQuads(this.sharedBuffer, VertexSorting.DISTANCE_TO_ORIGIN);
                    }
                }
            }
            this.builder = null;
            this.type = null;
        }
    }
}
