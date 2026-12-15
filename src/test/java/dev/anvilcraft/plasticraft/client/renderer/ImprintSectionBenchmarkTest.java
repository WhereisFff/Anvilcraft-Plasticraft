package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.SectionBufferBuilder;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintTile;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintTileSamples;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.FaceInfo;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.SingleVariant;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.SimpleModelWrapper;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.CardinalLighting;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ImprintSectionBenchmarkTest {
    @Test
    void rebuildFullSection() {
        var patterns = new ArrayList<List<ImprintTile.Area>>();
        for (Direction face : Direction.values()) {
            var pixels = new ArrayList<ImprintTile.Area>(256);
            for (int i = 0; i < 256; i++) {
                int color = StickerSamples.noiseColor(3, face, i, false);
                pixels.add(new ImprintTile.Area(i % 16, i / 16, i % 16 + 1, i / 16 + 1, color));
            }
            assertEquals(256, pixels.stream().map(ImprintTile.Area::color).distinct().count());
            patterns.add(List.copyOf(pixels));
        }
        long[] construction = new long[5];
        long[] shape = new long[5];
        long[] rebuild = new long[5];
        try (var contents = MissingTextureAtlasSprite.create(); var memory = new ByteBufferBuilder(32 << 20)) {
            var ink = new TextureAtlasSprite(TextureAtlas.LOCATION_BLOCKS, contents, 256, 256, 0, 0, 0) {};
            var material = new TextureAtlasSprite(TextureAtlas.LOCATION_BLOCKS, contents, 256, 256, 128, 128, 0) {};
            var model = cube(material);
            for (int run = -2; run < rebuild.length; run++) {
                var region = new Region();
                var models = new BlockStateModelSet(Map.of(Blocks.STONE.defaultBlockState(), model), model) {
                    @Override
                    public BlockStateModel get(BlockState state) {
                        region.modelReads++;
                        return super.get(state);
                    }
                };
                final long start = System.nanoTime();
                var tiles = tiles(patterns);
                final long built = System.nanoTime();
                double extent = 0;
                for (var tile : tiles) {
                    extent += tile.selectionShape().bounds().getSize();
                }
                final long queried = System.nanoTime();
                var surfaces = ImprintTileSamples.surfaces(tiles(patterns));
                final long rebuildStart = System.nanoTime();
                var sectionTiles = surfaces.section(0);
                var nearby = ImprintedSurfaceRenderer.neighboringTiles(BlockPos.ZERO, sectionTiles, pos -> {
                    region.attachmentReads++;
                    return (pos.getX() >> 4) == 0 && (pos.getZ() >> 4) == 0 ? surfaces : null;
                });
                var layer = ChunkSectionLayer.SOLID;
                var buffer = new SectionBufferBuilder(memory, PrimitiveTopology.QUADS, layer);
                Function<ChunkSectionLayer, SectionBufferBuilder> buffers = requested -> {
                    region.bufferReads++;
                    if (requested != layer) {
                        throw new AssertionError(requested);
                    }
                    return buffer;
                };
                ImprintedSurfaceRenderer.renderSection(BlockPos.ZERO, sectionTiles, nearby, ink,
                    id -> material, models, region, buffers);
                try (var mesh = buffer.build()) {
                    final long end = System.nanoTime();
                    assertNotNull(mesh);
                    int vertices = mesh.drawState().vertexCount();
                    assertTrue(vertices >= 384 * 256 * 4);
                    assertTrue(extent > 0);
                    assertEquals(384, nearby.values().stream().mapToInt(List::size).sum());
                    assertTrue(region.brightnessReads > 0 && region.shadeReads > 0 && region.stateReads > 0);
                    var data = ImprintRenderBenchmarkTest.vertices(layer, mesh);
                    assertEquals(vertices * DefaultVertexFormat.BLOCK.getVertexSize(), data.remaining());
                    assertTrue(data.getInt(24) != 0);
                    if (run >= 0) {
                        construction[run] = built - start;
                        shape[run] = queried - built;
                        rebuild[run] = end - rebuildStart;
                    }
                    if (run == rebuild.length - 1) {
                        int frontQuads = countPixelFaces(data, DefaultVertexFormat.BLOCK.getVertexSize());
                        assertEquals(384 * 256, frontQuads);
                        System.out.printf(Locale.ROOT, "imprint full_section blocks=64 tiles=384 pixels=98304 samples=5"
                            + " construct_ms=%.3f shape_ms=%.3f rebuild_ms=%.3f vertices=%d bytes=%d"
                            + " nearby_positions=%d front_quads=%d"
                            + " attachment_reads=%d state_reads=%d model_reads=%d brightness_reads=%d"
                            + " shade_reads=%d buffer_reads=%d%n",
                            median(construction), median(shape), median(rebuild), vertices, data.remaining(),
                            nearby.size(), frontQuads,
                            region.attachmentReads, region.stateReads, region.modelReads, region.brightnessReads,
                            region.shadeReads, region.bufferReads);
                        System.out.printf("imprint samples_ns construct=%s shape=%s rebuild=%s%n",
                            Arrays.toString(construction), Arrays.toString(shape), Arrays.toString(rebuild));
                    }
                }
            }
        }
    }

    private static List<ImprintTile> tiles(List<List<ImprintTile.Area>> patterns) {
        var tiles = new ArrayList<ImprintTile>(384);
        for (int i = 0; i < 64; i++) {
            var pos = new BlockPos((i % 4) * 3, (i / 4 % 4) * 3, (i / 16) * 3);
            for (Direction face : Direction.values()) {
                tiles.add(ImprintTileSamples.tile(pos, face, false, PlasticMaterial.UNIVERSAL,
                    patterns.get(face.ordinal())));
            }
        }
        return tiles;
    }

    private static int countPixelFaces(ByteBuffer data, int stride) {
        int faces = 0;
        for (int offset = 0; offset < data.remaining(); offset += 4 * stride) {
            if (data.getFloat(offset + 16) >= 0.5f) {
                continue;
            }
            for (int axis = 0; axis < 3; axis++) {
                int coordinate = offset + axis * Float.BYTES;
                float plane = data.getFloat(coordinate);
                if (Math.abs(plane - Math.round(plane)) == 1f / 512
                    && data.getFloat(coordinate + stride) == plane
                    && data.getFloat(coordinate + 2 * stride) == plane
                    && data.getFloat(coordinate + 3 * stride) == plane) {
                    faces++;
                    break;
                }
            }
        }
        return faces;
    }

    private static double median(long[] values) {
        values = values.clone();
        Arrays.sort(values);
        return values[values.length / 2] / 1e6;
    }

    private static SingleVariant cube(TextureAtlasSprite sprite) {
        var quads = new QuadCollection.Builder();
        var info = new BakedQuad.MaterialInfo(sprite, ChunkSectionLayer.SOLID,
            RenderTypes.itemCutout(TextureAtlas.LOCATION_BLOCKS), RenderTypes.itemCutoutGlint(TextureAtlas.LOCATION_BLOCKS),
            RenderTypes.itemCutoutGlintSpecial(TextureAtlas.LOCATION_BLOCKS), -1, null, 0, true);
        var min = new Vector3f();
        var max = new Vector3f(1);
        for (var side : Direction.values()) {
            var face = FaceInfo.fromFacing(side);
            quads.addCulledFace(side, new BakedQuad(
                face.getVertexInfo(0).select(min, max), face.getVertexInfo(1).select(min, max),
                face.getVertexInfo(2).select(min, max), face.getVertexInfo(3).select(min, max),
                UVPair.pack(0, 0), UVPair.pack(0, 1), UVPair.pack(1, 1), UVPair.pack(1, 0), side, info));
        }
        return new SingleVariant(new SimpleModelWrapper(quads.build(), true, new Material.Baked(sprite, false)));
    }

    private static final class Region implements BlockAndTintGetter {
        int stateReads;
        int modelReads;
        int brightnessReads;
        int shadeReads;
        int bufferReads;
        int attachmentReads;

        @Override
        public BlockState getBlockState(BlockPos pos) {
            stateReads++;
            return hostCoordinate(pos.getX()) && hostCoordinate(pos.getY()) && hostCoordinate(pos.getZ())
                ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState();
        }

        private static boolean hostCoordinate(int value) {
            return value >= 0 && value <= 9 && value % 3 == 0;
        }

        @Override
        public int getBrightness(LightLayer layer, BlockPos pos) {
            brightnessReads++;
            return layer == LightLayer.SKY ? 15 - (pos.getY() & 7) : (pos.getX() + pos.getZ()) & 15;
        }

        @Override
        public CardinalLighting cardinalLighting() {
            shadeReads++;
            return CardinalLighting.DEFAULT;
        }

        @Override
        public LevelLightEngine getLightEngine() {
            return LevelLightEngine.EMPTY;
        }

        @Override
        public int getBlockTint(BlockPos pos, ColorResolver color) {
            return -1;
        }

        @Override
        public @Nullable BlockEntity getBlockEntity(BlockPos pos) {
            return null;
        }

        @Override
        public FluidState getFluidState(BlockPos pos) {
            return getBlockState(pos).getFluidState();
        }

        @Override
        public int getHeight() {
            return 16;
        }

        @Override
        public int getMinY() {
            return 0;
        }
    }
}
