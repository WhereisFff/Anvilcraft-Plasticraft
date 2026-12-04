package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.anvilcraft.plasticraft.entity.collision.PlasticConvexShape;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPattern;
import dev.anvilcraft.plasticraft.molding.imprint.StickerSurface;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StickerRenderBenchmarkTest {
    @Test
    void sortedShellInkAndGlintUseOneTargetWithoutResortingQuads() {
        var ink = StickerRenderTypes.FRONT.type(TextureAtlas.LOCATION_BLOCKS, false, true);
        var shell = ClearPlasticRenderTypes.molded(TextureAtlas.LOCATION_BLOCKS);
        var foil = RenderType.glint();
        var passes = List.of(ink, shell, StickerItemRenderer.FOIL_DEPTH, foil, ink);
        for (var target : StickerRenderTarget.values()) {
            var geometry = new StickerGeometry();
            for (int i = 0; i < passes.size(); i++) {
                var quad = geometry.getBuffer(passes.get(i));
                float z = i == 0 ? -4 : i == passes.size() - 1 ? -2 : -3;
                for (var vertex : List.of(Vec3.ZERO, new Vec3(1, 0, 0), new Vec3(1, 1, 0), new Vec3(0, 1, 0))) {
                    quad.addVertex((float) vertex.x, (float) vertex.y, z, -1, 0, 0, 0, 0, 0, 0, 1);
                }
            }
            var submitted = new ArrayList<RenderType>();
            var sink = new StickerGeometry();
            geometry.draw(new PoseStack(), type -> {
                submitted.add(type);
                return sink.getBuffer(type);
            }, true, target);
            assertEquals(passes.stream().map(type -> target.route(type, true)).toList(), submitted);
            assertTrue(submitted.stream().noneMatch(RenderType::sortOnUpload));
        }
        assertSame(StickerRenderTarget.CURRENT, StickerRenderTarget.forItem(ItemDisplayContext.GUI));
        assertSame(StickerRenderTarget.CURRENT, StickerRenderTarget.forItem(ItemDisplayContext.FIRST_PERSON_LEFT_HAND));
        assertSame(StickerRenderTarget.ITEM, StickerRenderTarget.forItem(ItemDisplayContext.GROUND));
        assertSame(StickerRenderTarget.ITEM, StickerRenderTarget.forItem(ItemDisplayContext.FIXED));
        assertNotSame(StickerRenderTarget.ITEM.route(ink, true), StickerRenderTarget.WORLD.route(ink, true));
    }

    @Test
    void repeatedPlacementTrimsOverlapsAndLeavesHoles() {
        var plane = new EntitySticker.Plane(new Vec3(0, 1, 0), 1);
        var center = new EntitySticker.Point(0.5, 0.5);
        int[] pixels = new int[256];
        for (int i = 0; i < pixels.length; i++) {
            pixels[i] = StickerSamples.noiseColor(3, Direction.UP, i, false);
        }
        var whole = new ImprintPattern(16, 16, pixels);
        pixels[7 * 16 + 7] = 0;
        var hole = new ImprintPattern(16, 16, pixels);
        List<EntitySticker> hosts = List.of();
        long[] timings = new long[30];
        for (int i = 0; i < timings.length; i++) {
            long start = System.nanoTime();
            var pattern = i % 2 == 0 ? whole : hole;
            var sheet = new EntitySticker(new UUID(0, i), PlasticMaterial.UNIVERSAL, DyeColor.WHITE, plane,
                StickerSamples.CUBE.paint(plane, center, pattern));
            hosts = StickerSurface.overpaint(hosts, sheet, StickerSamples.CUBE.coverage(plane, center, pattern));
            timings[i] = System.nanoTime() - start;
            assertEquals(i % 2 == 0 ? 1 : 2, hosts.size());
            if (i % 2 == 1) {
                var older = hosts.getFirst();
                assertEquals(new UUID(0, i - 1), older.sheetId());
                assertEquals(1, older.patches().size());
                assertTrue(StickerSurface.contains(older.patches().getFirst().vertices(), new EntitySticker.Point(7.5 / 16, 7.5 / 16)));
            }
        }
        Arrays.sort(timings);
        System.out.printf(Locale.ROOT, "placement count=30 cpu_us_median=%.2f%n", timings[timings.length / 2] / 1e3);
    }

    @Test
    void coldBakeAndCachedFrames() {
        var noise = StickerSamples.noise(3, false);
        assertEquals(1536, noise.stream().mapToInt(sheet -> sheet.patches().size()).sum());
        try (var frames = new StickerFrames()) {
            var pages = new Pages();
            var atlas = new StickerAtlas(1024, pages);
            var builds = new AtomicInteger();
            var cache = new StickerAppearance<>(sheets -> {
                builds.incrementAndGet();
                return prepare(sheets, frames, atlas);
            });
            long[] times = new long[9];
            long[] meshTimes = new long[times.length];
            int faces = 0;
            for (int i = -3; i < times.length; i++) {
                cache.clear();
                atlas.clear();
                var unseen = StickerSamples.noise(101 + i, false);
                long start = System.nanoTime();
                cache.get(unseen);
                long elapsed = System.nanoTime() - start;
                start = System.nanoTime();
                faces = StickerMesh.bake(unseen).size();
                long meshElapsed = System.nanoTime() - start;
                if (i >= 0) {
                    times[i] = elapsed;
                    meshTimes[i] = meshElapsed;
                }
            }
            Arrays.sort(times);
            Arrays.sort(meshTimes);
            System.out.printf(Locale.ROOT, "noise patches=1536 mesh_faces=%d mesh_ms=%.3f cold_cpu_bake_ms=%.3f pages=%d%n",
                faces, meshTimes[times.length / 2] / 1e6, times[times.length / 2] / 1e6, pages.live.size());
            StickerFrames.Paint paint = (sheets, pose, geometry, glass, depth) -> {
                var pass = !glass ? EntityStickerRenderer.Pass.OPAQUE_HOST
                    : depth ? EntityStickerRenderer.Pass.OPAQUE_DEPTH : EntityStickerRenderer.Pass.TRANSLUCENT_SHELL;
                cache.get(sheets).render(pose, geometry, StickerFrames.LIGHT, StickerFrames.OVERLAY, pass);
            };
            for (boolean glass : List.of(false, true)) {
                String mode = glass ? "glass" : "solid";
                var single = glass ? StickerSamples.noise(3, true) : noise;
                var plain = frames.measure("plain " + mode, List.of(List.of()), glass, paint, 24);
                assertEquals(24, plain.vertices());
                var one = frames.measure("noise " + mode, List.of(single), glass, paint, 24);
                ratio(mode, one, plain);
                assertTrue(one.vertices() > plain.vertices() && one.vertices() < 1536, "整面噪图的网格应由轮廓决定");
                if (!glass) {
                    for (boolean overlap : List.of(true, false)) {
                        var singleSheet = StickerSamples.regions(1, overlap);
                        var manySheets = StickerSamples.regions(30, overlap);
                        coldMillis("one region overlap=" + overlap, singleSheet, frames);
                        coldMillis("30 regions overlap=" + overlap, manySheets, frames);
                        var region = frames.measure("one region overlap=" + overlap, List.of(singleSheet), false, paint, 24);
                        var thirty = frames.measure("30 regions overlap=" + overlap, List.of(manySheets), false, paint, 24);
                        ratio("regions overlap=" + overlap, thirty, region);
                        assertEquals(region.vertices(), thirty.vertices(), "同一覆盖轮廓的顶点数应与贴纸张数无关");
                    }
                    var scattered = frames.measure("30 islands one sheet", List.of(StickerSamples.islands(1)), false, paint, 24);
                    var split = frames.measure("30 islands 30 sheets", List.of(StickerSamples.islands(30)), false, paint, 24);
                    assertEquals(scattered.vertices(), split.vertices(), "断开的轮廓按张分组后应使用相同的网格");
                }
                int count = 32;
                var group = frames.measure("plain group " + mode, Collections.nCopies(count, List.of()), glass, paint, 1);
                for (boolean same : List.of(true, false)) {
                    var hosts = new ArrayList<List<EntitySticker>>();
                    cache.clear();
                    atlas.clear();
                    int before = builds.get();
                    for (int i = 0; i < count; i++) {
                        var sheets = same ? StickerSamples.copies(single) : StickerSamples.noise(100 + i, glass);
                        hosts.add(sheets);
                        cache.get(sheets);
                    }
                    int unique = builds.get() - before;
                    assertEquals(same ? 1 : count, unique, "独立贴放 UUID 应共用相同外观");
                    String name = "group " + mode + " shared=" + same;
                    var scene = frames.measure(name, hosts, glass, paint, 1);
                    System.out.printf("%s baked=%d atlas_pages=%d%n", name, unique, pages.live.size());
                    ratio(name, scene, group);
                }
            }
            atlas.clear();
            assertTrue(pages.live.isEmpty());
        }
    }

    private static void coldMillis(String name, List<EntitySticker> sheets, StickerFrames frames) {
        long[] times = new long[7];
        for (int i = -2; i < times.length; i++) {
            var atlas = new StickerAtlas(1024, new Pages());
            StickerAppearance.clearContents();
            long start = System.nanoTime();
            prepare(sheets, frames, atlas);
            long elapsed = System.nanoTime() - start;
            atlas.clear();
            if (i >= 0) {
                times[i] = elapsed;
            }
        }
        Arrays.sort(times);
        System.out.printf(Locale.ROOT, "%s cold_ms=%.3f%n", name, times[times.length / 2] / 1e6);
    }

    static EntityStickerRenderer.Prepared prepare(List<EntitySticker> sheets, StickerFrames frames, StickerAtlas atlas) {
        return EntityStickerRenderer.bake(sheets, atlas, back -> {
            var sprite = frames.sprite;
            return new EntityStickerRenderer.Texture(TextureAtlas.LOCATION_BLOCKS,
                sprite.getU0(), sprite.getV0(), sprite.getU1(), sprite.getV1(), null);
        });
    }

    private static void ratio(String name, StickerFrames.Result actual, StickerFrames.Result base) {
        System.out.printf(Locale.ROOT, "%s cpu_ratio=%.2f%n", name, actual.micros() / base.micros());
    }

    @Test
    void mixedInkUsesDepthAndBlendAndThinHostsKeepTheBack() {
        var sheets = StickerSamples.noise(3, true);
        var sheet = sheets.getFirst();
        var patches = new ArrayList<>(sheet.patches());
        var first = patches.getFirst();
        patches.set(0, new EntitySticker.Patch(first.color() | 0xFF000000, first.vertices()));
        var mixed = new EntitySticker(sheet.sheetId(), sheet.material(), DyeColor.WHITE, sheet.plane(), patches);
        var pages = new Pages();
        var atlas = new StickerAtlas(64, pages);
        try (var frames = new StickerFrames()) {
            var prepared = prepare(List.of(mixed), frames, atlas);
            var page = pages.live.iterator().next();
            var depth = types(prepared, EntityStickerRenderer.Pass.OPAQUE_DEPTH);
            var translucent = types(prepared, EntityStickerRenderer.Pass.TRANSLUCENT_SHELL);
            var back = StickerRenderTypes.BACK.type(TextureAtlas.LOCATION_BLOCKS, false, false);
            assertTrue(depth.contains(StickerRenderTypes.FRONT.type(page, true, false)));
            assertTrue(translucent.contains(StickerRenderTypes.FRONT.type(page, false, true)));
            assertFalse(types(prepared, EntityStickerRenderer.Pass.OPAQUE_HOST).contains(back));
            assertTrue(types(prepared, EntityStickerRenderer.Pass.THIN_HOST).contains(back));
            assertTrue(types(prepare(List.of(sheet), frames, atlas), EntityStickerRenderer.Pass.OPAQUE_DEPTH).isEmpty());
        } finally {
            atlas.clear();
        }
    }

    private static Set<RenderType> types(EntityStickerRenderer.Prepared prepared, EntityStickerRenderer.Pass pass) {
        var geometry = new StickerGeometry();
        Set<RenderType> submitted = new HashSet<>();
        prepared.render(new PoseStack(), type -> {
            submitted.add(type);
            return geometry.getBuffer(type);
        }, StickerFrames.LIGHT, StickerFrames.OVERLAY, pass);
        return submitted;
    }

    @Test
    void thinPartOfAnOpaqueHostKeepsOnlyItsExposedBack() {
        var top = StickerSamples.noise(2, false).get(Direction.UP.ordinal());
        var thin = new PlasticConvexShape.Face(
            List.of(new Vec3(0, 1, 0), new Vec3(0, 1, 1), new Vec3(0.5, 1, 1), new Vec3(0.5, 1, 0)), new Vec3(0, 1, 0));
        var atlas = new StickerAtlas(64, new Pages());
        var back = StickerRenderTypes.BACK.type(TextureAtlas.LOCATION_BLOCKS, true, false);
        try (var buffer = new ByteBufferBuilder(4096)) {
            var builder = new BufferBuilder(buffer, back.mode(), back.format());
            var others = new StickerGeometry();
            var mesh = EntityStickerRenderer.bake(List.of(top), atlas,
                substrate -> new EntityStickerRenderer.Texture(TextureAtlas.LOCATION_BLOCKS, 0, 0, 1, 1, null), List.of(thin));
            mesh.render(new PoseStack(), type -> type == back ? builder : others.getBuffer(type),
                StickerFrames.LIGHT, StickerFrames.OVERLAY, EntityStickerRenderer.Pass.THIN_HOST);
            try (var emitted = builder.buildOrThrow()) {
                var vertices = emitted.vertexBuffer().order(ByteOrder.nativeOrder());
                int stride = back.format().getVertexSize();
                double area = 0;
                for (int i = 0; i < emitted.drawState().vertexCount(); i += 4) {
                    for (int j = 0; j < 4; j++) {
                        int p = (i + j) * stride;
                        int q = (i + (j + 1) % 4) * stride;
                        float x = vertices.getFloat(p);
                        assertTrue(x >= 0 && x <= 0.5f);
                        assertEquals(1f, vertices.getFloat(p + 4));
                        area += x * vertices.getFloat(q + 8) - vertices.getFloat(q) * vertices.getFloat(p + 8);
                    }
                }
                assertEquals(0.5, Math.abs(area) / 2, 1e-8);
            }
        } finally {
            atlas.clear();
        }
    }

    @Test
    void identicalContentsShareAPaddedRegionUntilReload() {
        var pages = new Pages();
        var atlas = new StickerAtlas(32, pages);
        var sheets = StickerSamples.noise(4, false);
        var raster = StickerRaster.bake(List.of(sheets.getFirst())).getFirst().image();
        var copy = StickerRaster.bake(List.of(StickerSamples.copies(sheets).getFirst())).getFirst().image();
        var region = atlas.region(raster);
        assertSame(region, atlas.region(copy));
        assertEquals(1, pages.uploads);
        assertEquals(raster.argb(0, 0), pages.pixels[0]);
        assertEquals(raster.argb(raster.width() - 1, raster.height() - 1), pages.pixels[pages.pixels.length - 1]);
        for (int y = 0; y < raster.height(); y++) {
            int stride = raster.width() + 2;
            assertEquals(raster.argb(0, y), pages.pixels[(y + 1) * stride]);
            assertEquals(raster.argb(raster.width() - 1, y), pages.pixels[(y + 2) * stride - 1]);
        }
        var adjacent = atlas.region(StickerRaster.bake(List.of(sheets.getLast())).getFirst().image());
        assertFalse(region.texture().equals(adjacent.texture()), "32 像素的页不能容纳两个带边距的 16 像素区域");
        atlas.clear();
        assertTrue(pages.live.isEmpty());
        var restored = atlas.region(copy);
        assertNotSame(region, restored);
        assertEquals(3, pages.uploads, "重载后应重新上传图像");
        atlas.clear();
    }

    @Test
    void adjacentRegionsSampleTheirOwnEdgesAndRetryFailedUploads() {
        var red = StickerRaster.detail(2, 2, new int[]{0xFF000001, 0xFF000002, 0xFF000003, 0xFF000004});
        var green = StickerRaster.detail(2, 2, new int[]{0xFF00FF00, 0xFF00FF00, 0xFF00FF00, 0xFF00FF00});
        var page = new int[64];
        var uploads = new AtomicInteger();
        var released = new AtomicInteger();
        var atlas = new StickerAtlas(8, new StickerAtlas.Textures() {
            @Override
            public void create(ResourceLocation id, int size) {
                Arrays.fill(page, 0);
            }

            @Override
            public void upload(ResourceLocation id, int x, int y, int width, int height, int[] pixels) {
                if (uploads.getAndIncrement() == 0) {
                    throw new IllegalStateException("首次上传失败");
                }
                for (int row = 0; row < height; row++) {
                    System.arraycopy(pixels, row * width, page, (row + y) * 8 + x, width);
                }
            }

            @Override
            public void release(ResourceLocation id) {
                released.incrementAndGet();
            }
        });
        assertThrows(IllegalStateException.class, () -> atlas.region(red));
        assertEquals(1, released.get());
        var ink = atlas.region(red);
        var neighbor = atlas.region(green);
        assertEquals(ink.texture(), neighbor.texture());
        for (double u : new double[]{0, 0.25, 0.75, 1}) {
            for (double v : new double[]{0, 0.25, 0.75, 1}) {
                int pixel = page[(int) (ink.mapV(v) * 8) * 8 + (int) (ink.mapU(u) * 8)];
                assertEquals(red.argb(u < 0.5 ? 0 : 1, v < 0.5 ? 0 : 1), pixel);
            }
        }
        atlas.clear();
        assertEquals(2, released.get());
    }

    @Test
    void guiIdentitySharesIndependentlyDecodedCopies() {
        var sheets = StickerSamples.regions(1, true);
        var sheet = sheets.getFirst();
        var patches = sheet.patches().stream().map(patch -> new EntitySticker.Patch(patch.color(), patch.vertices().stream()
            .map(point -> new EntitySticker.Point(point.u(), point.v())).toList())).toList();
        var copy = List.of(new EntitySticker(UUID.randomUUID(), sheet.material(), sheet.color(), sheet.plane(), patches));
        var original = StickerAppearance.identity(sheets);
        var duplicate = StickerAppearance.identity(copy);
        assertEquals(original, duplicate);
        assertEquals(original.hashCode(), duplicate.hashCode());
        var split = List.of(new EntitySticker(UUID.randomUUID(), sheet.material(), sheet.color(), sheet.plane(), patches.subList(0, 128)),
            new EntitySticker(UUID.randomUUID(), sheet.material(), sheet.color(), sheet.plane(), patches.subList(128, 256)));
        var cache = new StickerAppearance<>(ignored -> new Object());
        assertSame(cache.get(sheets), cache.get(split), "两份贴纸分张记录合成相同墨色与基材时应共享顶点");
        assertEquals(original, StickerAppearance.identity(split));
    }

    static final class Pages implements StickerAtlas.Textures {
        private final Set<ResourceLocation> live = new HashSet<>();
        private int uploads;
        private int[] pixels = {};

        @Override
        public void create(ResourceLocation id, int size) {
            assertTrue(this.live.add(id));
        }

        @Override
        public void upload(ResourceLocation id, int x, int y, int width, int height, int[] argb) {
            assertTrue(this.live.contains(id));
            this.uploads++;
            this.pixels = argb;
        }

        @Override
        public void release(ResourceLocation id) {
            assertTrue(this.live.remove(id));
        }
    }
}
