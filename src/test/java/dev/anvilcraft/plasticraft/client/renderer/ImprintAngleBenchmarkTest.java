package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.SectionBufferBuilder;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import dev.anvilcraft.plasticraft.entity.collision.PlasticEntityGeometry;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPattern;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPlacement;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintTileSamples;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintedSurfaces;
import dev.anvilcraft.plasticraft.molding.imprint.StickerSurface;
import io.netty.buffer.Unpooled;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.neoforged.neoforge.attachment.AttachmentHolder;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ImprintAngleBenchmarkTest {
    private static final StickerSurface HOST = StickerSurface.of(PlasticEntityGeometry.of(Shapes.box(-2, 0, -2, 3, 1, 3)));

    @Test
    void comparePlacementAndBaking() {
        for (int size : new int[]{10, 16, 48}) {
            var source = noise(size);
            var straight = measure(new ImprintPlacement.Print(source, 0));
            for (int angle : new int[]{1, 37, 45}) {
                var tilted = measure(new ImprintPlacement.Print(source, angle));
                assertEquals(straight.vertices, tilted.vertices);
                assertEquals(straight.texels, tilted.texels);
                assertTrue(tilted.bytes <= straight.bytes);
            }
        }
    }

    private static ImprintPattern noise(int size) {
        int[] pixels = new int[size * size];
        Arrays.setAll(pixels, i -> StickerSamples.noiseColor(1, Direction.UP, i, false));
        return new ImprintPattern(size, size, pixels);
    }

    @Test
    void rotateLargeImageContinuously() {
        var source = noise(ImprintPattern.SIZE);
        var frame = new ImprintPlacement.Frame(new BlockPos(8, 8, 8), Direction.UP, -16, -16, 1);
        var preview = ImprintGhost.Blocks.build(null, frame, new ImprintPlacement.Print(source, 0), ImprintPlacement.Preview.COMPLETE);
        var mesh = preview.mesh();
        long[] times = new long[89];
        for (int angle = 1; angle <= times.length; angle++) {
            long start = System.nanoTime();
            var print = new ImprintPlacement.Print(source, angle);
            int cells = ImprintTileSamples.previewCells(frame, print);
            preview = ImprintGhost.Blocks.build(preview, frame, print, ImprintPlacement.Preview.COMPLETE);
            times[angle - 1] = System.nanoTime() - start;
            assertTrue(cells > 1);
            assertSame(mesh, preview.mesh());
        }
        Arrays.sort(times);
        System.out.printf(Locale.ROOT, "ANGLE size=%d rotation_us median=%d p95=%d%n",
            source.width(), times[times.length / 2] / 1000, times[times.length * 95 / 100] / 1000);
    }

    private record Cost(int bytes, int vertices, int texels) {
    }

    private static Cost measure(ImprintPlacement.Print print) {
        var times = new long[7][15];
        var frame = new ImprintPlacement.Frame(new BlockPos(8, 8, 8), Direction.UP,
            (16 - print.pattern().width()) / 2d, (16 - print.pattern().height()) / 2d, 1);
        int[] lights = new int[6];
        int[] tints = new int[6];
        int bytes = 0;
        int vertices = 0;
        int texels = 0;
        try (var contents = MissingTextureAtlasSprite.create(); var memory = new ByteBufferBuilder(1 << 20)) {
            var sprite = new TextureAtlasSprite(TextureAtlas.LOCATION_BLOCKS, contents, 16, 16, 0, 0, 0) {};
            var holder = new AttachmentHolder() {};
            var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY, ConnectionType.NEOFORGE);
            try {
                for (int run = -6; run < times[0].length; run++) {
                    buf.clear();
                    long begin = System.nanoTime();
                    var tiles = ImprintTileSamples.place(print);
                    long placed = System.nanoTime();
                    ImprintGhost.Blocks.build(null, frame, print, ImprintPlacement.Preview.COMPLETE);
                    long drawn = System.nanoTime();
                    var surfaces = ImprintTileSamples.surfaces(tiles);
                    ImprintedSurfaces.SYNC.write(buf, surfaces, true);
                    bytes = buf.writerIndex();
                    var decoded = ImprintedSurfaces.SYNC.read(holder, buf, null);
                    long synced = System.nanoTime();
                    assertNotNull(decoded);
                    var restored = decoded.section(0);
                    assertEquals(tiles.size(), restored.size());
                    var nearby = ImprintedSurfaceRenderer.neighboringTiles(BlockPos.ZERO, restored, pos -> decoded);
                    var section = new ImprintCorners.Section(nearby, restored, tile -> 0);
                    var buffer = new SectionBufferBuilder(memory, PrimitiveTopology.QUADS, ChunkSectionLayer.SOLID);
                    for (var tile : restored) {
                        ImprintedSurfaceRenderer.renderTile(tile, Vec3.atLowerCornerOf(tile.pos()), sprite, sprite,
                            section, layer -> buffer, lights, tints, 1, true);
                    }
                    try (var mesh = buffer.build()) {
                        assertNotNull(mesh);
                        vertices = mesh.drawState().vertexCount();
                        if (run == -1) {
                            checkFront(ImprintRenderBenchmarkTest.vertices(ChunkSectionLayer.SOLID, mesh), print);
                        }
                    }
                    long baked = System.nanoTime();
                    for (var tile : restored) {
                        assertFalse(tile.selectionShape().isEmpty());
                    }
                    long selected = System.nanoTime();
                    var sheet = ImprintTileSamples.paint(HOST, print);
                    long painted = System.nanoTime();
                    var images = StickerRaster.bake(List.of(sheet));
                    long finished = System.nanoTime();
                    texels = images.stream().mapToInt(tile -> tile.image().width() * tile.image().height()).sum();
                    if (run == 0) {
                        for (int i = 0; i < tiles.size(); i++) {
                            assertEquals(tiles.get(i).areas(), restored.get(i).areas());
                        }
                        var data = EntitySticker.CODEC.encodeStart(NbtOps.INSTANCE, sheet).getOrThrow();
                        assertEquals(sheet, EntitySticker.CODEC.parse(NbtOps.INSTANCE, data).getOrThrow());
                        buf.clear();
                        EntitySticker.STREAM_CODEC.encode(buf, List.of(sheet));
                        assertEquals(List.of(sheet), EntitySticker.STREAM_CODEC.decode(buf));
                        var image = images.getFirst().image();
                        for (int y = 0; y < print.pattern().height(); y++) {
                            for (int x = 0; x < print.pattern().width(); x++) {
                                assertEquals(print.pattern().argb(x, y), image.argb(x, y));
                            }
                        }
                    }
                    if (run >= 0) {
                        times[0][run] = placed - begin;
                        times[1][run] = drawn - placed;
                        times[2][run] = synced - drawn;
                        times[3][run] = baked - synced;
                        times[4][run] = selected - baked;
                        times[5][run] = painted - selected;
                        times[6][run] = finished - painted;
                    }
                }
            } finally {
                buf.release();
            }
        }
        System.out.printf(Locale.ROOT, "ANGLE size=%d deg=%d bytes=%d vertices=%d texels=%d "
            + "us[split,preview,sync,section,selection,entity,bake]=%s%n",
            print.pattern().width(), print.angle(), bytes, vertices, texels, Arrays.toString(Arrays.stream(times).mapToLong(samples -> {
                Arrays.sort(samples);
                return samples[samples.length / 2] / 1000;
            }).toArray()));
        return new Cost(bytes, vertices, texels);
    }

    private static void checkFront(ByteBuffer data, ImprintPlacement.Print print) {
        int stride = DefaultVertexFormat.BLOCK.getVertexSize();
        double area = 0;
        double left = Double.POSITIVE_INFINITY;
        double right = Double.NEGATIVE_INFINITY;
        for (int quad = 0; quad < data.limit(); quad += 4 * stride) {
            for (int i = 0; i < 4; i++) {
                int a = quad + i * stride;
                int b = quad + (i + 1) % 4 * stride;
                double x = data.getFloat(a);
                double z = data.getFloat(a + 8);
                area += z * data.getFloat(b) - x * data.getFloat(b + 8);
                left = Math.min(left, x);
                right = Math.max(right, x);
            }
        }
        double size = print.pattern().width() / 16d;
        double radians = Math.toRadians(print.angle());
        assertEquals(size * size, area / 2, 1e-5);
        assertEquals(8.5, (left + right) / 2, 1e-6);
        assertEquals(size * (Math.sin(radians) + Math.cos(radians)), right - left, 2e-6);
    }
}
