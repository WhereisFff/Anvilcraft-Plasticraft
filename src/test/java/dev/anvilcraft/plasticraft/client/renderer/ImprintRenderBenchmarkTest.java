package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.SectionBufferBuilder;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import dev.anvilcraft.plasticraft.block.UniversalPlasticShape;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintTile;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintTileSamples;
import net.minecraft.SharedConstants;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ImprintRenderBenchmarkTest {
    private static final int[] LIGHTS = {16, 32, 48, 64, 80, 96};
    private static final int[] TINTS = {0xffaaaaaa, 0xffbbbbbb, 0xffcccccc, 0xffdddddd, 0xffeeeeee, -1};
    private static final double BIAS = 1d / 512;

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private enum Host {
        SOLID, GLASS, WALLPAPER
    }

    private static List<ImprintTile.Area> noise(Direction direction, Host host) {
        var areas = new ArrayList<ImprintTile.Area>(256);
        for (int i = 0; i < 256; i++) {
            int color = StickerSamples.noiseColor(3, direction, i, host == Host.GLASS && i % 2 == 0);
            areas.add(new ImprintTile.Area(i % 16, i / 16, i % 16 + 1, i / 16 + 1, color));
        }
        return List.copyOf(areas);
    }

    @Test
    void measureGeometry() {
        for (Host host : Host.values()) {
            Counts counts = geometry(host);
            System.out.printf(Locale.ROOT, "imprint host=%s front=%d back=%d bevel=%d wall=%d vertices=%d%n",
                host, counts.front, counts.back, counts.bevel, counts.wall, counts.vertices);
            assertEquals(1536, counts.front);
            assertTrue(counts.bevel > 0);
            assertEquals(4 * (counts.front + counts.back + counts.bevel + counts.wall), counts.vertices);
        }
    }

    @Test
    void backingFacesFollowHostOcclusion() {
        assertEquals(0, geometry(Host.SOLID).back);
        for (Host host : List.of(Host.GLASS, Host.WALLPAPER)) {
            var counts = geometry(host);
            assertEquals(6, counts.back);
            assertEquals(6, counts.backArea, 1e-7);
            assertEquals(host == Host.WALLPAPER, counts.wall > 0);
        }
    }

    private static Counts geometry(Host host) {
        var plastic = host == Host.GLASS ? PlasticMaterial.CLEAR : PlasticMaterial.UNIVERSAL;
        var tiles = Arrays.stream(Direction.values()).map(side -> ImprintTileSamples.tile(
            BlockPos.ZERO, side, host == Host.WALLPAPER, plastic, noise(side, host))).toList();
        var hosts = Map.of(BlockPos.ZERO, tiles);
        var section = new ImprintCorners.Section(hosts);
        var result = new Counts();
        try (var sprites = MissingTextureAtlasSprite.create(); var buffers = new Buffers(1 << 20)) {
            var ink = new TextureAtlasSprite(TextureAtlas.LOCATION_BLOCKS, sprites, 256, 256, 0, 0, 0) {};
            var material = new TextureAtlasSprite(TextureAtlas.LOCATION_BLOCKS, sprites, 256, 256, 128, 128, 0) {};
            for (var tile : tiles) {
                buffers.begin();
                ImprintedSurfaceRenderer.renderTile(tile, Vec3.ZERO, ink, material, section, buffers::get,
                    LIGHTS, TINTS, 0.75f, host == Host.SOLID);
                assertEquals(host == Host.GLASS, buffers.requestedGlass);
                result.vertices += buffers.finish((layer, mesh) -> result.inspect(tile, layer, mesh, material));
            }
        }
        return result;
    }

    @Test
    void wallpaperUnderTranslucentInkRetainsBothDepths() {
        var wallpaper = ImprintTileSamples.tile(BlockPos.ZERO, Direction.UP, true, PlasticMaterial.UNIVERSAL,
            List.of(new ImprintTile.Area(0, 0, 16, 16, -1)));
        var overlay = ImprintTileSamples.tile(BlockPos.ZERO, Direction.UP, false, PlasticMaterial.CLEAR,
            List.of(new ImprintTile.Area(0, 0, 8, 16, 0x80ff0000)));
        var section = new ImprintCorners.Section(Map.of(BlockPos.ZERO, List.of(wallpaper, overlay)));
        try (var sprites = MissingTextureAtlasSprite.create(); var buffers = new Buffers(1 << 20)) {
            var ink = new TextureAtlasSprite(TextureAtlas.LOCATION_BLOCKS, sprites, 256, 256, 0, 0, 0) {};
            var material = new TextureAtlasSprite(TextureAtlas.LOCATION_BLOCKS, sprites, 256, 256, 128, 128, 0) {};
            for (var tile : List.of(wallpaper, overlay)) {
                buffers.begin();
                ImprintedSurfaceRenderer.renderTile(tile, Vec3.ZERO, ink, material, section, buffers::get, LIGHTS, TINTS, 1, false);
                double[] areas = new double[2];
                buffers.finish((layer, mesh) -> {
                    var data = vertices(layer, mesh);
                    int stride = DefaultVertexFormat.BLOCK.getVertexSize();
                    for (int i = 0; i < mesh.drawState().vertexCount(); i += 4) {
                        int start = i * stride;
                        if (data.getFloat(start + 16) >= 0.5f) {
                            continue;
                        }
                        float height = data.getFloat(start + 4);
                        double area = 0;
                        boolean planar = true;
                        double center = 0;
                        for (int j = 0; j < 4; j++) {
                            int a = start + j * stride;
                            int b = start + (j + 1) % 4 * stride;
                            planar &= data.getFloat(a + 4) == height;
                            center += data.getFloat(a);
                            area += data.getFloat(a + 8) * data.getFloat(b) - data.getFloat(a) * data.getFloat(b + 8);
                        }
                        if (planar && area > 0) {
                            int half = center < 2 ? 0 : 1;
                            double expected = tile == wallpaper && half == 0 ? 1 + BIAS - 1d / 8192 : 1 + BIAS;
                            assertEquals(expected, height, 1e-7);
                            assertEquals(tile == wallpaper ? ChunkSectionLayer.SOLID : ChunkSectionLayer.TRANSLUCENT, layer);
                            areas[half] += area / 2;
                        }
                    }
                });
                assertEquals(0.5, areas[0], 1e-7);
                assertEquals(tile == wallpaper ? 0.5 : 0, areas[1], 1e-7);
            }
        }
    }

    @Test
    void hiddenClearBackingNeedsOnlyTheOpaqueInkBuffer() {
        var tile = ImprintTileSamples.tile(BlockPos.ZERO, Direction.UP, false, PlasticMaterial.CLEAR,
            List.of(new ImprintTile.Area(0, 0, 16, 16, -1)));
        var section = new ImprintCorners.Section(Map.of(BlockPos.ZERO, List.of(tile)));
        try (var sprites = MissingTextureAtlasSprite.create(); var buffers = new Buffers(1 << 16)) {
            var sprite = new TextureAtlasSprite(TextureAtlas.LOCATION_BLOCKS, sprites, 16, 16, 0, 0, 0) {};
            buffers.begin();
            ImprintedSurfaceRenderer.renderTile(tile, Vec3.ZERO, sprite, sprite, section, buffers::get, LIGHTS, TINTS, 1, true);
            assertFalse(buffers.requestedGlass);
            assertTrue(buffers.finish((layer, mesh) -> assertEquals(ChunkSectionLayer.SOLID, layer)) > 0);
        }
    }

    @Test
    void onlyFullOpaqueSupportHidesOrdinaryBacks() {
        var area = List.of(new ImprintTile.Area(0, 0, 16, 16, -1));
        var sticker = ImprintTileSamples.tile(BlockPos.ZERO, Direction.UP, false, PlasticMaterial.UNIVERSAL, area);
        final var wallpaper = ImprintTileSamples.tile(BlockPos.ZERO, Direction.UP, true, PlasticMaterial.UNIVERSAL, area);
        assertTrue(ImprintedSurfaceRenderer.hidesBack(sticker, ImprintedSurfaceRenderer.opaqueState(Blocks.STONE.defaultBlockState())));
        assertFalse(ImprintedSurfaceRenderer.hidesBack(sticker, ImprintedSurfaceRenderer.opaqueState(Blocks.GLASS.defaultBlockState())));
        assertFalse(ImprintedSurfaceRenderer.hidesBack(sticker,
            ImprintedSurfaceRenderer.opaqueState(Blocks.OAK_STAIRS.defaultBlockState())));
        assertFalse(ImprintedSurfaceRenderer.hidesBack(wallpaper, ImprintedSurfaceRenderer.opaqueState(Blocks.STONE.defaultBlockState())));
    }

    @Test
    void slabBackPreservesHoleAndMaterialCoordinates() {
        var areas = noise(Direction.UP, Host.SOLID).stream().filter(p -> p.x() < 8 || p.y() < 8).toList();
        var tile = ImprintTileSamples.tile(BlockPos.ZERO, Direction.UP, 0.5, false, PlasticMaterial.UNIVERSAL, areas);
        var section = new ImprintCorners.Section(Map.of(BlockPos.ZERO, List.of(tile)));
        try (var contents = MissingTextureAtlasSprite.create(); var buffers = new Buffers(1 << 20)) {
            var ink = new TextureAtlasSprite(TextureAtlas.LOCATION_BLOCKS, contents, 256, 256, 0, 0, 0) {};
            var material = new TextureAtlasSprite(TextureAtlas.LOCATION_BLOCKS, contents, 256, 256, 128, 128, 0) {};
            buffers.begin();
            var state = Blocks.STONE_SLAB.defaultBlockState();
            boolean hide = ImprintedSurfaceRenderer.hidesBack(tile, ImprintedSurfaceRenderer.opaqueState(state));
            ImprintedSurfaceRenderer.renderTile(tile, Vec3.ZERO, ink, material, section, buffers::get, LIGHTS, TINTS, 1, hide);
            buffers.finish((layer, mesh) -> {
                int[] coverage = new int[256];
                int faces = 0;
                var data = vertices(layer, mesh);
                int stride = DefaultVertexFormat.BLOCK.getVertexSize();
                for (int i = 0; i < mesh.drawState().vertexCount(); i += 4) {
                    int start = i * stride;
                    if (data.getFloat(start + 16) < 0.5f) {
                        continue;
                    }
                    faces++;
                    int x0 = 16;
                    int z0 = 16;
                    int x1 = 0;
                    int z1 = 0;
                    for (int j = 0; j < 4; j++) {
                        int at = start + j * stride;
                        var p = new Vec3(data.getFloat(at), data.getFloat(at + 4), data.getFloat(at + 8));
                        assertEquals(0.5, p.y);
                        verifyUv(Direction.DOWN, p, data, at, material);
                        x0 = Math.min(x0, (int) (16 * p.x));
                        z0 = Math.min(z0, (int) (16 * p.z));
                        x1 = Math.max(x1, (int) (16 * p.x));
                        z1 = Math.max(z1, (int) (16 * p.z));
                    }
                    for (int z = z0; z < z1; z++) {
                        for (int x = x0; x < x1; x++) {
                            coverage[z * 16 + x]++;
                        }
                    }
                }
                assertEquals(2, faces);
                for (int i = 0; i < coverage.length; i++) {
                    assertEquals(i % 16 < 8 || i / 16 < 8 ? 1 : 0, coverage[i]);
                }
            });
        }
    }

    private static final class Counts {
        int front;
        int back;
        int bevel;
        int wall;
        int vertices;
        double backArea;

        void inspect(ImprintTile tile, ChunkSectionLayer layer, MeshData mesh, TextureAtlasSprite material) {
            var data = vertices(layer, mesh);
            int stride = DefaultVertexFormat.BLOCK.getVertexSize();
            for (int i = 0; i < mesh.drawState().vertexCount(); i += 4) {
                int start = i * stride;
                var points = new Vec3[4];
                for (int j = 0; j < 4; j++) {
                    int offset = start + j * stride;
                    points[j] = new Vec3(data.getFloat(offset), data.getFloat(offset + 4), data.getFloat(offset + 8));
                }
                var normal = points[1].subtract(points[0]).cross(points[2].subtract(points[0]));
                double facing = normal.dot(Vec3.atLowerCornerOf(tile.face().getUnitVec3i()));
                if (data.getFloat(start + 16) < 0.5f) {
                    int color = readColor(data, start);
                    int alpha = color >>> 24;
                    assertEquals(LIGHTS[tile.face().ordinal()], Short.toUnsignedInt(data.getShort(start + 24)));
                    assertEquals(alpha == 255 ? ChunkSectionLayer.SOLID : ChunkSectionLayer.TRANSLUCENT, layer);
                    boolean planar = Arrays.stream(points).allMatch(p -> Math.abs(depth(tile.face(), p) - 1 - BIAS) < 1e-7);
                    if (planar) {
                        assertTrue(facing > 0);
                        Vec3 center = points[0].add(points[2]).scale(0.5);
                        int x = (int) (16 * depth(ImprintTile.right(tile.face()), center));
                        int y = (int) (16 * depth(ImprintTile.down(tile.face()), center));
                        assertEquals(ARGB.scaleRGB(tile.areas().get(y * 16 + x).color(), 0.75f), color);
                        this.front++;
                    } else {
                        this.bevel++;
                    }
                } else {
                    assertEquals(tile.material().isTransparent() ? ChunkSectionLayer.TRANSLUCENT : ChunkSectionLayer.SOLID, layer);
                    if (facing < 0) {
                        var back = tile.face().getOpposite();
                        assertEquals(TINTS[back.ordinal()], readColor(data, start));
                        assertEquals(LIGHTS[back.ordinal()], Short.toUnsignedInt(data.getShort(start + 24)));
                        for (int j = 0; j < 4; j++) {
                            assertEquals(tile.wallpaper() ? tile.backDepth() : tile.depth(), depth(tile.face(), points[j]), 1e-7);
                            verifyUv(tile.face().getOpposite(), points[j], data, start + j * stride, material);
                        }
                        this.backArea -= facing;
                        this.back++;
                    } else {
                        assertEquals(0, facing, 1e-7);
                        this.wall++;
                    }
                }
            }
        }
    }

    /** 从区块实际提交的实例和烘焙面还原顶点，使几何检查同时覆盖位置、色值、亮度和图集坐标。 */
    static ByteBuffer vertices(ChunkSectionLayer layer, MeshData mesh) {
        ByteBuffer data = mesh.vertexBuffer().order(ByteOrder.nativeOrder());
        int vertices = mesh.drawState().vertexCount();
        ByteBuffer result = ByteBuffer.allocate(vertices * DefaultVertexFormat.BLOCK.getVertexSize()).order(ByteOrder.nativeOrder());
        int bakedStart = vertices / 4 * layer.vertexBufferFaceSize();
        for (int pos = 0; pos < bakedStart; pos += layer.vertexBufferFaceSize()) {
            int origin = data.getInt(pos);
            int baked = bakedStart + data.getInt(pos + 20) * layer.vertexBufferBakedFaceSize();
            for (int corner = 0; corner < 4; corner++) {
                int vertex = baked + corner * layer.vertexBufferBakedFaceSize() / 4;
                for (int axis = 0; axis < 3; axis++) {
                    result.putFloat(SectionBufferBuilder.unpackPositionChannel(origin >> (8 * axis)) + data.getFloat(vertex + axis * 4));
                }
                result.put(data.get(pos + 5)).put(data.get(pos + 6)).put(data.get(pos + 7)).put(data.get(pos + 4));
                result.putLong(data.getLong(vertex + 12));
                result.putShort((short) Byte.toUnsignedInt(data.get(pos + 12 + 2 * corner)));
                result.putShort((short) Byte.toUnsignedInt(data.get(pos + 13 + 2 * corner)));
            }
        }
        return result.flip();
    }

    private static int readColor(ByteBuffer data, int start) {
        return ARGB.color(Byte.toUnsignedInt(data.get(start + 15)), Byte.toUnsignedInt(data.get(start + 12)),
            Byte.toUnsignedInt(data.get(start + 13)), Byte.toUnsignedInt(data.get(start + 14)));
    }

    private static double depth(Direction face, Vec3 point) {
        double coordinate = point.get(face.getAxis());
        return face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? coordinate : 1 - coordinate;
    }

    private static void verifyUv(Direction back, Vec3 point, ByteBuffer data, int offset, TextureAtlasSprite material) {
        var region = UniversalPlasticShape.uv(back);
        var layout = UniversalPlasticShape.TEXTURE_LAYOUT;
        double horizontal = switch (back) {
            case NORTH -> 1 - point.x;
            case EAST -> 1 - point.z;
            case WEST -> point.z;
            default -> point.x;
        };
        double vertical = switch (back) {
            case DOWN -> 1 - point.z;
            case UP -> point.z;
            default -> 1 - point.y;
        };
        assertEquals(material.getU((float) ((region.x() + horizontal * region.width()) / layout.atlasWidth())),
            data.getFloat(offset + 16), 1e-7);
        assertEquals(material.getV((float) ((region.y() + vertical * region.height()) / layout.atlasHeight())),
            data.getFloat(offset + 20), 1e-7);
    }

    private static final class Buffers implements AutoCloseable {
        final ByteBufferBuilder solidMemory;
        final ByteBufferBuilder glassMemory;
        SectionBufferBuilder solid;
        SectionBufferBuilder glass;
        boolean requestedGlass;

        Buffers(int capacity) {
            this.solidMemory = new ByteBufferBuilder(capacity);
            this.glassMemory = new ByteBufferBuilder(1 << 20);
        }

        void begin() {
            this.requestedGlass = false;
            this.solid = new SectionBufferBuilder(this.solidMemory, PrimitiveTopology.QUADS, ChunkSectionLayer.SOLID);
            this.glass = new SectionBufferBuilder(this.glassMemory, PrimitiveTopology.QUADS, ChunkSectionLayer.TRANSLUCENT);
        }

        SectionBufferBuilder get(ChunkSectionLayer layer) {
            this.requestedGlass |= layer == ChunkSectionLayer.TRANSLUCENT;
            return layer == ChunkSectionLayer.SOLID ? this.solid : this.glass;
        }

        int finish(BiConsumer<ChunkSectionLayer, MeshData> inspect) {
            int vertices = 0;
            try (var solidMesh = this.solid.build(); var glassMesh = this.glass.build()) {
                if (solidMesh != null) {
                    vertices += solidMesh.drawState().vertexCount();
                    inspect.accept(ChunkSectionLayer.SOLID, solidMesh);
                }
                if (glassMesh != null) {
                    vertices += glassMesh.drawState().vertexCount();
                    inspect.accept(ChunkSectionLayer.TRANSLUCENT, glassMesh);
                }
            }
            return vertices;
        }

        @Override
        public void close() {
            this.solidMemory.close();
            this.glassMemory.close();
        }
    }
}
