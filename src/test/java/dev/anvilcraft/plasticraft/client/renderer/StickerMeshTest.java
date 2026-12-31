package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.anvilcraft.plasticraft.entity.collision.PlasticEntityGeometry;
import dev.anvilcraft.plasticraft.material.PlasticMaterial;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPattern;
import dev.anvilcraft.plasticraft.molding.imprint.StickerSurface;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.CustomFeatureRenderer;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.EntityRenderPipelineVariant;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.Direction;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StickerMeshTest {
    private static final Vec3 EAST = new Vec3(1, 0, 0);
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final Vec3 SOUTH = new Vec3(0, 0, 1);
    private static final int INK = 0xA0713851;
    private static final int SECOND_INK = 0xFF146822;

    @Test
    void closedCubesAndSlopedModels() {
        for (double shear : new double[]{0, 0.43, -0.83}) {
            Vec3[] corners = new Vec3[8];
            for (int index = 0; index < corners.length; index++) {
                int height = (index >> 1) & 1;
                corners[index] = new Vec3(index & 1, height, ((index >> 2) & 1) + shear * height);
                if (shear != 0) {
                    corners[index] = corners[index].yRot(0.54f).add(7, 3, -2);
                }
            }
            int[][] sides = {{0, 4, 6, 2}, {1, 3, 7, 5}, {0, 1, 5, 4}, {2, 6, 7, 3}, {0, 2, 3, 1}, {4, 5, 7, 6}};
            List<EntitySticker> stickers = new ArrayList<>();
            for (int[] side : sides) {
                var points = Arrays.stream(side).mapToObj(index -> corners[index]).toArray(Vec3[]::new);
                Vec3 normal = points[1].subtract(points[0]).cross(points[2].subtract(points[0])).normalize();
                stickers.add(sheet(normal, INK, points));
            }
            var mesh = verify(stickers);
            Vec3 center = corners[0].lerp(corners[7], 0.5);
            for (var face : mesh) {
                if (!face.back()) {
                    assertTrue(face.ring().getFirst().subtract(center).dot(face.normal()) > 0, "凸模型角帽必须面朝外侧");
                }
            }
        }
    }

    @Test
    void sharedEdgesSplitAtColourAndTiltedJunctions() {
        for (double span : new double[]{1, 0.9999999}) {
            var end = new Vec3(span, 1, 0);
            var middle = new Vec3(span / 2, Math.nextUp(0.5), 0);
            var normal = new Vec3(-1, span, 0).normalize();
            var inward = normal.scale(-1);
            var front = sheet(normal, INK, Vec3.ZERO, end, end.add(SOUTH), SOUTH);
            var left = sheet(SOUTH.scale(-1), INK, Vec3.ZERO, middle, middle.add(inward), inward);
            var right = sheet(SOUTH.scale(-1), SECOND_INK, middle, end, end.add(inward), middle.add(inward));
            verify(List.of(front, left));
            verify(List.of(front, left, right));
            var mesh = verify(List.of(left, right));
            double rimArea = mesh.stream().filter(face -> !face.back() && Math.abs(face.normal().z) < 1e-8)
                .mapToDouble(face -> area(face.ring())).sum();
            double perimeter = 2 * (end.length() + inward.length());
            assertEquals(perimeter * StickerMesh.BIAS, rimArea, 1e-8, "共面颜色交界不应多出两条侧壁");
        }
    }

    @Test
    void transparentLayersRespectTheStickerPlane() {
        var paint = StickerRenderTypes.FRONT.type(TextureAtlas.LOCATION_BLOCKS, false, true);
        var glass = RenderTypes.lines();
        var liquid = RenderTypes.debugFilledBox();
        var shellFace = layer(glass, 0);
        var fluidFace = layer(liquid, 1);
        var views = List.of(new StickerLayers.View(SOUTH.scale(-1), true), new StickerLayers.View(SOUTH.scale(-4), false));
        for (var view : views) {
            List<RenderType> order = new ArrayList<>();
            StickerLayers.sort(List.of(fluidFace, shellFace, layer(paint, -0.1)), view,
                group -> group.forEach(polygon -> order.add(polygon.type())));
            assertEquals(List.of(liquid, glass, paint), order, "近侧颜料应在流体和壳面之后绘制");
            order.clear();
            StickerLayers.sort(List.of(fluidFace, shellFace, layer(paint, 0.5)), view,
                group -> group.forEach(polygon -> order.add(polygon.type())));
            assertEquals(List.of(liquid, paint, glass), order, "前方的透明壳面应盖住凹陷处的贴纸");
        }
        var front = StickerRenderTypes.FRONT.type(TextureAtlas.LOCATION_BLOCKS, true, false).nonOitPipeline;
        var back = StickerRenderTypes.BACK.type(TextureAtlas.LOCATION_BLOCKS, true, false).nonOitPipeline;
        assertTrue(front.isCull() && back.isCull(), "不透明底材和颜料必须分别剔除背面");
        var frontDepth = Objects.requireNonNull(front.getDepthStencilState());
        var backDepth = Objects.requireNonNull(back.getDepthStencilState());
        assertTrue(frontDepth.depthBiasConstant() > backDepth.depthBiasConstant() && backDepth.depthBiasConstant() > 0,
            "同一深度采样值下，正面、背面和宿主必须可区分");
    }

    @Test
    void stickerOitStagesShareCoverageAndKeepOpaqueDepth() {
        for (var side : StickerRenderTypes.values()) {
            var translucent = side.type(TextureAtlas.LOCATION_BLOCKS, false, true);
            var ordinary = translucent.nonOitPipeline;
            var opaqueDepth = Objects.requireNonNull(side.type(TextureAtlas.LOCATION_BLOCKS,
                true, false).nonOitPipeline.getDepthStencilState());
            assertTrue(opaqueDepth.writeDepth());
            for (var stage : OitStage.values()) {
                var pipeline = Objects.requireNonNull(translucent.state.pipelineProvider.apply(stage));
                var depth = Objects.requireNonNull(pipeline.getDepthStencilState());
                assertFalse(depth.writeDepth(), "透明贴纸不得阻挡后方玻璃和流体");
                assertEquals(opaqueDepth.depthBiasConstant(), depth.depthBiasConstant());
                assertEquals(ordinary.getShaderDefines().values().get("ALPHA_CUTOUT"),
                    pipeline.getShaderDefines().values().get("ALPHA_CUTOUT"));
                var reference = RenderPipelines.entity(new RenderPipelines.EntityParameters(
                    EntityRenderPipelineVariant.TRANSLUCENT_CULL, stage));
                assertEquals(reference.getColorTargetStates(), pipeline.getColorTargetStates());
                assertEquals(reference.getShaderDefines().flags(), pipeline.getShaderDefines().flags());
                assertTrue(pipeline.getBindGroupLayouts().containsAll(reference.getBindGroupLayouts()));
            }
        }
    }

    @Test
    void worldShellOrderSurvivesMaterialBatchingWithoutOit() {
        var shell = ClearPlasticRenderTypes.molded(TextureAtlas.LOCATION_BLOCKS);
        var water = RenderTypes.translucentMovingBlock();
        var geometry = new PlasticRenderGeometry();
        for (RenderType type : List.of(shell, water, shell)) {
            geometry.getBuffer(type).addVertex(0, 0, 0);
        }
        var classic = new SubmitNodeStorage();
        geometry.submitWorldLayers(new PoseStack(), classic, new CameraRenderState());
        assertEquals(List.of(shell, water, shell), submittedTypes(classic), "普通混合不能跨液面合并前后两段壳体");

        var oit = new SubmitNodeStorage();
        oit.setUseImprovedTransparency(true);
        geometry.submitWorldLayers(new PoseStack(), oit, new CameraRenderState());
        var phase = oit.order(0).oitTranslucent;
        var merged = new ArrayList<RenderType>();
        phase.sortInto((node, ordered) -> merged.add(((CustomFeatureRenderer.Submit) node).renderType()));
        assertEquals(2, Collections.frequency(merged, shell));
        assertEquals(1, Collections.frequency(merged, water));
    }

    @Test
    void cachedGhostKeepsBothStickerFacesWhenTheCameraMoves() {
        if (!RenderSystem.isOnRenderThread()) {
            RenderSystem.initRenderThread();
        }
        var front = StickerRenderTypes.FRONT.type(TextureAtlas.LOCATION_BLOCKS, false, true);
        var back = StickerRenderTypes.BACK.type(TextureAtlas.LOCATION_BLOCKS, false, true);
        var geometry = new PlasticRenderGeometry();
        for (var type : List.of(front, back)) {
            for (var position : List.of(Vec3.ZERO, EAST, EAST.add(UP), UP)) {
                geometry.getBuffer(type).addVertex(position.toVector3f()).setColor(INK).setNormal(0, 0, type == front ? 1 : -1);
            }
        }
        for (int z : new int[]{-2, 2, -2}) {
            var pose = new PoseStack();
            pose.translate(0, 0, z);
            var storage = new SubmitNodeStorage();
            geometry.submit(pose, storage, new CameraRenderState());
            assertEquals(List.of(z < 0 ? front : back), submittedTypes(storage));
        }
    }

    @Test
    void clippedSpecialGlintInterpolatesItsTextureCoordinates() {
        var type = RenderTypes.itemTranslucentGlintSpecial(TextureAtlas.LOCATION_BLOCKS);
        var a = new StickerLayers.Vertex(Vec3.ZERO, INK, 0, 0, 0, 0, UP, 0.25f, 0.5f);
        var b = new StickerLayers.Vertex(EAST, INK, 1, 0, 0, 0, UP, 0.75f, 1);
        var mid = a.between(b, 0.5);
        var polygon = new StickerLayers.Polygon(type, List.of(mid, b, a, a));
        try (var memory = new ByteBufferBuilder(4096)) {
            var vertices = new BufferBuilder(memory, type.primitiveTopology(), type.format());
            polygon.emit(new PoseStack().last(), vertices, new Vector3f(), new Vector3f());
            try (var mesh = vertices.buildOrThrow()) {
                var data = mesh.vertexBuffer().order(ByteOrder.nativeOrder());
                int uv = Objects.requireNonNull(type.format().getElement(DefaultVertexFormat.UV3_SEMANTIC_NAME)).offset();
                assertEquals(0.5f, data.getFloat(uv));
                assertEquals(0.75f, data.getFloat(uv + Float.BYTES));
            }
        }
    }

    private static List<RenderType> submittedTypes(SubmitNodeStorage storage) {
        var types = new ArrayList<RenderType>();
        storage.drainPhases(phase -> phase.sortInto((node, ordered) -> types.add(((CustomFeatureRenderer.Submit) node).renderType())));
        return types;
    }

    private static StickerLayers.Polygon layer(RenderType type, double depth) {
        List<StickerLayers.Vertex> ring = new ArrayList<>();
        for (Vec3 point : List.of(Vec3.ZERO, UP, UP.add(EAST), EAST)) {
            ring.add(new StickerLayers.Vertex(point.add(0, 0, depth), INK, 0, 0, 0, 0, SOUTH.scale(-1)));
        }
        return new StickerLayers.Polygon(type, ring);
    }

    @Test
    void cameraReversalPreservesIntersectingLayersInSeparateScreenRegions() {
        var paint = StickerRenderTypes.FRONT.type(TextureAtlas.LOCATION_BLOCKS, false, true);
        var glass = RenderTypes.debugFilledBox();
        var polygons = new ArrayList<StickerLayers.Polygon>();
        for (int index = 0; index < 20; index++) {
            var sloped = new ArrayList<StickerLayers.Vertex>();
            var flat = new ArrayList<StickerLayers.Vertex>();
            for (var corner : List.of(Vec3.ZERO, UP, UP.add(EAST), EAST)) {
                var point = corner.add(3 * (index % 5), 3 * (index / 5), 0);
                flat.add(new StickerLayers.Vertex(point, INK, (float) corner.x, (float) corner.y, 0, 0, SOUTH));
                sloped.add(new StickerLayers.Vertex(point.add(0, 0, 2 * corner.x - 1), SECOND_INK,
                    (float) corner.x, (float) corner.y, 0, 0, new Vec3(-2, 0, 1).normalize()));
            }
            polygons.add(new StickerLayers.Polygon(paint, flat));
            polygons.add(new StickerLayers.Polygon(glass, sloped));
        }
        for (int sign : new int[]{-1, 1}) {
            var sorted = new ArrayList<StickerLayers.Polygon>();
            StickerLayers.sort(polygons, new StickerLayers.View(SOUTH.scale(sign), true), sorted::addAll);
            var orders = new HashMap<Integer, List<Double>>();
            for (var polygon : sorted) {
                Vec3 center = polygon.vertices().stream().map(StickerLayers.Vertex::position).reduce(Vec3.ZERO, Vec3::add)
                    .scale(1d / polygon.vertices().size());
                int index = (int) (center.x / 3) + 5 * (int) (center.y / 3);
                orders.computeIfAbsent(index, ignored -> new ArrayList<>()).add(center.z * sign);
                if (polygon.type() == glass) {
                    assertTrue(polygon.vertices().stream().anyMatch(vertex -> vertex.position().z == 0 && vertex.u() == 0.5f));
                }
            }
            assertEquals(20, orders.size());
            for (var depths : orders.values()) {
                assertEquals(3, depths.size());
                assertTrue(depths.getFirst() < 0 && depths.get(1) == 0 && depths.getLast() > 0);
            }
        }
    }

    @Test
    void recessedCornersAndThinFaces() {
        var front = sheet(UP, INK, Vec3.ZERO, EAST, EAST.add(SOUTH), SOUTH);
        var back = sheet(UP.scale(-1), INK, Vec3.ZERO, EAST, EAST.add(SOUTH), SOUTH);
        verify(List.of(front));
        verify(List.of(back));
        var wall = sheet(SOUTH, SECOND_INK, Vec3.ZERO, EAST, EAST.add(UP), UP);
        var endWall = sheet(EAST, INK, Vec3.ZERO, SOUTH, UP.add(SOUTH), UP);
        verify(List.of(front, wall, endWall));
        for (double tilt : new double[]{0, 0.3, -0.41, 3}) {
            Vec3 up = new Vec3(0, 1, tilt);
            Vec3 normal = new Vec3(0, -tilt, 1).normalize();
            var side = sheet(normal, SECOND_INK, Vec3.ZERO, EAST, EAST.add(up), up);
            verify(List.of(front, side));
        }
    }

    @Test
    void everyNoisePixelReachesTheFrontAndTheRim() {
        var top = StickerSamples.noise(3, false).get(Direction.UP.ordinal());
        assertEquals(256, top.patches().size());
        var mesh = verify(List.of(top));
        var fronts = mesh.stream().filter(face -> face.normal().dot(UP) > 0.99).toList();
        for (int v = 0; v < 16; v++) {
            for (int u = 0; u < 16; u++) {
                Vec3 sample = top.plane().point((u + 0.5) / 16, (v + 0.5) / 16).add(UP.scale(StickerMesh.BIAS));
                var face = fronts.stream().filter(candidate -> covers(candidate, sample)).findFirst().orElseThrow();
                assertEquals(StickerSamples.noiseColor(3, Direction.UP, v * 16 + u, false), sampleInk(face, sample));
            }
        }
        for (var side : List.of(Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST)) {
            Vec3 normal = Vec3.atLowerCornerOf(side.getUnitVec3i());
            var rim = mesh.stream().filter(face -> face.normal().dot(normal) > 0.99).toList();
            for (int i = 0; i < 16; i++) {
                double t = (i + 0.5) / 16;
                double x = side == Direction.WEST ? 0 : side == Direction.EAST ? 1 : t;
                double z = side == Direction.NORTH ? 0 : side == Direction.SOUTH ? 1 : t;
                Vec3 sample = new Vec3(x, 1 + StickerMesh.BIAS / 2, z);
                var face = rim.stream().filter(candidate -> covers(candidate, sample)).findFirst().orElseThrow();
                int pixel = Math.min(15, (int) (16 * z)) * 16 + Math.min(15, (int) (16 * x));
                assertEquals(StickerSamples.noiseColor(3, Direction.UP, pixel, false), sampleInk(face, sample), side.getName());
            }
        }
    }

    @Test
    void fullSizeNoiseCubeKeepsItsFaceEdgeAndCornerPixels() {
        int size = ImprintPattern.SIZE;
        double side = size / 16d;
        Vec3 center = new Vec3(side / 2, side / 2, side / 2);
        var model = StickerSurface.of(PlasticEntityGeometry.of(Shapes.box(0, 0, 0, side, side, side)));
        var sheets = new ArrayList<EntitySticker>();
        for (var direction : Direction.values()) {
            Vec3 normal = Vec3.atLowerCornerOf(direction.getUnitVec3i());
            Vec3 faceCenter = center.add(normal.scale(side / 2));
            var plane = new EntitySticker.Plane(normal, normal.dot(faceCenter));
            int[] pixels = new int[size * size];
            for (int i = 0; i < pixels.length; i++) {
                pixels[i] = StickerSamples.noiseColor(7, direction, i, false);
            }
            var pattern = new ImprintPattern(size, size, pixels);
            var patches = model.paint(plane, plane.project(faceCenter), pattern);
            assertEquals(size * size, patches.size());
            sheets.add(new EntitySticker(UUID.randomUUID(), PlasticMaterial.UNIVERSAL, DyeColor.WHITE, plane, patches));
        }
        var mesh = verify(sheets);
        var outside = mesh.stream().filter(face -> !face.back()).toList();
        assertEquals(6 + 12 + 8, outside.size(), "满贴立方体的六面、十二棱和八角各提交一个图元");
        assertEquals(8, outside.stream().filter(face -> face.ring().size() == 3).count());
        for (var direction : Direction.values()) {
            var plane = sheets.get(direction.ordinal()).plane();
            var face = facing(outside, plane.normal());
            assertEquals(4, face.ring().size());
            assertEquals(size, face.paint().image().width());
            assertEquals(size, face.paint().image().height());
            var origin = plane.project(center.add(plane.normal().scale(side / 2)));
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    Vec3 point = plane.point(origin.u() - side / 2 + (x + 0.5) / 16, origin.v() - side / 2 + (y + 0.5) / 16);
                    assertEquals(StickerSamples.noiseColor(7, direction, y * size + x, false), sampleInk(face, point));
                }
            }
        }

        var bevel = facing(outside, UP.add(SOUTH));
        assertEquals(4, bevel.ring().size());
        for (int i = 0; i < size; i++) {
            var base = new Vec3((i + 0.5) / 16, side, side);
            Vec3 upper = base.add(UP.scale(0.75 * StickerMesh.BIAS)).add(SOUTH.scale(0.25 * StickerMesh.BIAS));
            Vec3 lower = base.add(UP.scale(0.25 * StickerMesh.BIAS)).add(SOUTH.scale(0.75 * StickerMesh.BIAS));
            assertEquals(StickerSamples.noiseColor(7, Direction.UP, (size - 1) * size + i, false), sampleInk(bevel, upper));
            assertEquals(StickerSamples.noiseColor(7, Direction.SOUTH, i, false), sampleInk(bevel, lower));
        }
        var corner = facing(outside, EAST.add(UP).add(SOUTH));
        Vec3 base = new Vec3(side, side, side);
        int[] indices = {0, size * size - 1, size - 1};
        var directions = List.of(Direction.EAST, Direction.UP, Direction.SOUTH);
        for (int i = 0; i < directions.size(); i++) {
            var direction = directions.get(i);
            Vec3 normal = Vec3.atLowerCornerOf(direction.getUnitVec3i());
            Vec3 point = base.add(EAST.add(UP).add(SOUTH).scale(0.1 * StickerMesh.BIAS)).add(normal.scale(0.7 * StickerMesh.BIAS));
            assertEquals(StickerSamples.noiseColor(7, direction, indices[i], false), sampleInk(corner, point), direction.getName());
        }
    }

    private static StickerMesh.Face facing(List<StickerMesh.Face> mesh, Vec3 normal) {
        var matches = mesh.stream().filter(face -> face.normal().dot(normal.normalize()) > 1 - 1e-9).toList();
        assertEquals(1, matches.size());
        return matches.getFirst();
    }

    @Test
    void freePlacementPreservesPixelPhaseAndExactOuterEdges() {
        double left = 11d / 64;
        double top = -3d / 64;
        var plane = new EntitySticker.Plane(UP, 1);
        var first = new ArrayList<EntitySticker.Patch>();
        var second = new ArrayList<EntitySticker.Patch>();
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int color = StickerSamples.noiseColor(23, Direction.UP, y * 16 + x, false);
                (x < 8 ? first : second).add(rectangle(color, left + x / 16d, top + y / 16d,
                    left + (x + 1) / 16d, top + (y + 1) / 16d));
            }
        }
        var layers = new ArrayList<>(List.of(patches(plane, first), patches(plane, second)));
        var original = verify(layers);
        var aligned = facing(original, UP);
        assertEquals(16, aligned.paint().image().width());
        assertEquals(16, aligned.paint().image().height());
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                assertEquals(StickerSamples.noiseColor(23, Direction.UP, y * 16 + x, false),
                    sampleInk(aligned, plane.point(left + (x + 0.5) / 16, top + (y + 0.5) / 16)));
            }
        }
        for (int scale : new int[]{32, 64, 128}) {
            double edge = left + 0.25 + 1d / scale;
            layers.add(patches(plane, List.of(rectangle(SECOND_INK, edge, top + 0.25, edge + 0.5, top + 0.75))));
            var face = facing(verify(layers), UP);
            assertEquals(scale, face.paint().image().width());
            assertEquals(scale, face.paint().image().height());
            assertEquals(edge, colorTransition(List.of(face), edge, top + 0.5), 1e-8);
            layers.removeLast();
        }
        for (int i = 0; i < 29; i++) {
            double phase = (i + 1) / 1001d;
            layers.add(patches(plane, List.of(rectangle(0xFF000000 | i, left + phase, top + 0.125,
                left + 0.75 + phase, top + 0.875))));
        }
        var overlapped = verify(layers);
        assertEquals(original.size(), overlapped.size(), "相同的覆盖外缘与底材不应随异相重叠层数增加图元");
        double edge = left + 0.25 + 0.013;
        double outer = left + 1 + 0.013;
        layers.add(patches(plane, List.of(rectangle(SECOND_INK, edge, top + 0.25, outer, top + 0.75))));
        var fronts = verify(layers).stream().filter(face -> face.normal().dot(UP) > 0.99).toList();
        assertEquals(outer, fronts.stream().flatMap(face -> face.ring().stream()).mapToDouble(point -> point.x).max().orElseThrow(), 1e-10);
        assertEquals(128, fronts.getFirst().paint().image().height());
        assertEquals(edge, colorTransition(fronts, edge, top + 0.5), 0.5 / 128 + 1e-8);
    }

    private static EntitySticker patches(EntitySticker.Plane plane, List<EntitySticker.Patch> patches) {
        return new EntitySticker(UUID.randomUUID(), PlasticMaterial.UNIVERSAL, DyeColor.WHITE, plane, patches);
    }

    private static double colorTransition(List<StickerMesh.Face> fronts, double edge, double v) {
        var plane = fronts.getFirst().paint().plane();
        double left = edge - 1d / 32;
        double right = edge + 1d / 32;
        assertNotEquals(SECOND_INK, frontInk(fronts, plane.point(left, v)));
        assertEquals(SECOND_INK, frontInk(fronts, plane.point(right, v)));
        for (int i = 0; i < 30; i++) {
            double mid = (left + right) / 2;
            if (frontInk(fronts, plane.point(mid, v)) == SECOND_INK) {
                right = mid;
            } else {
                left = mid;
            }
        }
        return (left + right) / 2;
    }

    private static int frontInk(List<StickerMesh.Face> fronts, Vec3 point) {
        return sampleInk(fronts.stream().filter(face -> covers(face, point)).findFirst().orElseThrow(), point);
    }

    @Test
    void overpaintAndHolesPreserveTheVisibleMaterial() {
        var plane = new EntitySticker.Plane(UP, 0);
        var base = new EntitySticker(UUID.randomUUID(), PlasticMaterial.CLEAR, DyeColor.BLACK, plane,
            List.of(rectangle(INK, 0, 0, 1, 1)));
        var top = new EntitySticker(UUID.randomUUID(), PlasticMaterial.ENGINEERING, DyeColor.BLUE, plane,
            List.of(rectangle(SECOND_INK, 0.25, 0.25, 0.75, 0.75), rectangle(0, 0, 0, 0.25, 0.25)));
        var mesh = verify(List.of(base, top));
        for (double coordinate : new double[]{0.125, 0.375}) {
            var position = plane.point(coordinate, coordinate);
            var front = mesh.stream().filter(face -> !face.back() && face.normal().dot(UP) > 0.99 && covers(face, position))
                .findFirst().orElseThrow();
            assertEquals(coordinate < 0.25 ? INK : SECOND_INK, sampleInk(front, position));
            var back = mesh.stream().filter(face -> face.back() && covers(face, position)).findFirst().orElseThrow();
            assertEquals(coordinate < 0.25 ? PlasticMaterial.CLEAR : PlasticMaterial.ENGINEERING, back.paint().material());
            assertEquals(coordinate < 0.25 ? DyeColor.BLACK : DyeColor.BLUE, back.paint().color());
        }
        var island = new EntitySticker(UUID.randomUUID(), PlasticMaterial.UNIVERSAL, DyeColor.RED, plane,
            List.of(rectangle(INK, 0, 0, 1, 0.25), rectangle(INK, 0, 0.75, 1, 1),
                rectangle(INK, 0, 0.25, 0.25, 0.75), rectangle(INK, 0.75, 0.25, 1, 0.75)));
        var hole = plane.point(0.5, 0.5);
        assertFalse(verify(List.of(island)).stream().anyMatch(face -> Math.abs(face.normal().dot(UP)) > 0.99 && covers(face, hole)));
    }

    private static EntitySticker.Patch rectangle(int ink, double x, double y, double endX, double endY) {
        return new EntitySticker.Patch(ink, List.of(new EntitySticker.Point(x, y), new EntitySticker.Point(endX, y),
            new EntitySticker.Point(endX, endY), new EntitySticker.Point(x, endY)));
    }

    private static boolean covers(StickerMesh.Face face, Vec3 point) {
        var ring = face.ring();
        for (int i = 0; i < ring.size(); i++) {
            Vec3 p = ring.get(i);
            Vec3 edge = ring.get((i + 1) % ring.size()).subtract(p);
            if (edge.cross(point.subtract(p)).dot(face.normal()) < -1e-10) {
                return false;
            }
        }
        return true;
    }

    private static int sampleInk(StickerMesh.Face face, Vec3 position) {
        var image = face.paint().image();
        Vec3 origin = face.ring().getFirst();
        Vec3 sample = position.subtract(origin);
        var originUv = face.uv(origin);
        for (int i = 1; i + 1 < face.ring().size(); i++) {
            Vec3 p = face.ring().get(i);
            Vec3 q = face.ring().get(i + 1);
            Vec3 a = p.subtract(origin);
            Vec3 b = q.subtract(origin);
            double area = a.cross(b).dot(face.normal());
            double s = sample.cross(b).dot(face.normal()) / area;
            double t = a.cross(sample).dot(face.normal()) / area;
            if (s < -1e-8 || t < -1e-8 || s + t > 1 + 1e-8) {
                continue;
            }
            var uvP = face.uv(p);
            var uvQ = face.uv(q);
            double u = originUv.u() * (1 - s - t) + uvP.u() * s + uvQ.u() * t;
            double v = originUv.v() * (1 - s - t) + uvP.v() * s + uvQ.v() * t;
            return image.argb(Math.clamp((int) Math.floor(u * image.width()), 0, image.width() - 1),
                Math.clamp((int) Math.floor(v * image.height()), 0, image.height() - 1));
        }
        throw new AssertionError("采样点位于待绘制图元之外");
    }

    private static EntitySticker sheet(Vec3 normal, int ink, Vec3... corners) {
        var plane = new EntitySticker.Plane(normal, normal.dot(corners[0]));
        var ring = new ArrayList<>(Arrays.stream(corners).map(plane::project).toList());
        if (corners[1].subtract(corners[0]).cross(corners[2].subtract(corners[0])).dot(normal) > 0) {
            Collections.reverse(ring);
        }
        var patch = new EntitySticker.Patch(ink, ring);
        return new EntitySticker(UUID.randomUUID(), PlasticMaterial.CLEAR, DyeColor.BLACK, plane, List.of(patch));
    }

    private static List<StickerMesh.Face> verify(List<EntitySticker> stickers) {
        var mesh = StickerMesh.bake(stickers);
        assertFalse(mesh.isEmpty());
        Map<Edge, Integer> directed = new HashMap<>();
        int fronts = 0;
        for (var face : mesh) {
            var ring = face.ring();
            assertTrue(ring.size() == 3 || ring.size() == 4);
            for (int index = 0; index < ring.size(); index++) {
                Vec3 start = ring.get(index);
                Vec3 end = ring.get((index + 1) % ring.size());
                Vec3 next = ring.get((index + 2) % ring.size());
                assertTrue(end.subtract(start).cross(next.subtract(start)).dot(face.normal()) > 0, "出现退化或翻转的面");
                directed.merge(new Edge(vertex(start), vertex(end)), 1, Integer::sum);
            }
            var plane = face.paint().plane();
            if (!face.back() && face.normal().distanceToSqr(plane.normal()) < 1e-16) {
                fronts++;
                for (Vec3 point : ring) {
                    assertTrue(point.dot(plane.normal()) - plane.depth() >= 1d / 512 - 1e-10, "颜料平面过近");
                }
            }
        }
        assertTrue(fronts > 0);
        directed.forEach((edge, count) -> {
            assertEquals(1, count.intValue(), () -> "重复边 " + edge);
            assertEquals(1, directed.getOrDefault(new Edge(edge.end, edge.start), 0).intValue(), () -> "未封闭的边 " + edge);
        });
        return mesh;
    }

    private static double area(List<Vec3> ring) {
        double result = 0;
        Vec3 start = ring.getFirst();
        for (int index = 1; index + 1 < ring.size(); index++) {
            result += ring.get(index).subtract(start).cross(ring.get(index + 1).subtract(start)).length() / 2;
        }
        return result;
    }

    // 以实际提交的单精度顶点核对公共边，包括倒角与角帽的绕序。
    private static Vec3 vertex(Vec3 point) {
        return new Vec3((float) point.x + 0f, (float) point.y + 0f, (float) point.z + 0f);
    }

    private record Edge(Vec3 start, Vec3 end) {
    }
}
