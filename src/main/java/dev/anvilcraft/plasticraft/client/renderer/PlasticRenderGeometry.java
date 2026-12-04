package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.anvilcraft.plasticraft.entity.collision.PlasticConvexShape;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.util.ARGB;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import java.lang.ref.Reference;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.Consumer;

/** 在提取阶段完成凸面裁剪和材质选择，提交阶段只读取顶点及嵌套模型的渲染状态。 */
public final class PlasticRenderGeometry implements MultiBufferSource {
    private final List<Part> parts = new ArrayList<>();
    private @Nullable Batch batch;
    private @Nullable List<EntityStickerRenderer.Prepared> appearances;
    private boolean pendingStickerSort;
    private @Nullable List<Cube> cubes;

    public void trackCubes() {
        cubes = new ArrayList<>();
    }

    public int beginCube() {
        if (cubes == null) {
            return -1;
        }
        batch = null;
        return parts.size();
    }

    public void endCube(int first, PoseStack pose) {
        endConvex(first, pose, null);
    }

    public void endConvex(int first, PoseStack pose, @Nullable PlasticConvexShape shape) {
        if (first >= 0 && cubes != null && parts.size() > first) {
            cubes.add(new Cube(first, parts.size(), pose.last().copy(), shape));
            batch = null;
        }
    }

    private record Cube(int first, int end, PoseStack.Pose local, @Nullable PlasticConvexShape shape) {
    }

    void retain(EntityStickerRenderer.Prepared appearance) {
        if (appearances == null) {
            appearances = new ArrayList<>();
        }
        appearances.add(appearance);
    }

    void sticker(EntityStickerRenderer.Prepared appearance, EntityStickerRenderer.Batch mesh,
                 PoseStack.Pose local, RenderType type, int light, int overlay) {
        this.batch = null;
        this.parts.add(new Sticker(appearance, mesh, local, type, light, overlay));
        pendingStickerSort |= StickerRenderTypes.isDeferred(type);
    }

    private final class Sticker implements Part {
        private final EntityStickerRenderer.Prepared appearance;
        private final EntityStickerRenderer.Batch mesh;
        private @Nullable Vector3f eye;
        private final PoseStack.Pose local;
        private final RenderType type;
        private final int light;
        private final int overlay;

        private Sticker(EntityStickerRenderer.Prepared appearance, EntityStickerRenderer.Batch mesh,
                        PoseStack.Pose local, RenderType type, int light, int overlay) {
            this.appearance = appearance;
            this.mesh = mesh;
            this.local = local;
            this.type = type;
            this.light = light;
            this.overlay = overlay;
        }

        @Override
        public void submit(PoseStack parent, SubmitNodeCollector collector, CameraRenderState camera) {
            parent.pushPose();
            parent.mulPose(local.pose());
            collector.submitCustomGeometry(parent, type, this::emit);
            parent.popPose();
        }

        private void emit(PoseStack.Pose pose, VertexConsumer vertices) {
            mesh.emit(pose, vertices, light, overlay, eye);
            Reference.reachabilityFence(appearances);
        }

        private void draw(PoseStack parent, MultiBufferSource buffers) {
            parent.pushPose();
            parent.mulPose(local.pose());
            emit(parent.last(), buffers.getBuffer(type));
            parent.popPose();
        }
    }

    @Override
    public VertexConsumer getBuffer(RenderType type) {
        return this.getBuffer(type, 0);
    }

    /** 把同一材质的不同绘制顺序分开保存，提交时才能在玻璃之前完成舱内表面。 */
    public VertexConsumer getBuffer(RenderType type, int order) {
        if (this.batch == null || this.batch.type != type || this.batch.order != order) {
            this.batch = new Batch(type, order);
            this.parts.add(this.batch);
            pendingStickerSort |= StickerRenderTypes.isDeferred(type);
        }
        return this.batch;
    }

    public void submit(PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        sortStickerLayers(pose);
        for (Part part : this.parts) {
            part.submit(pose, collector, camera);
        }
    }

    void sortStickerLayers() {
        sortWorldStickers(new Matrix4f());
    }

    void sortStickerLayers(@Nullable PoseStack itemPose) {
        if (!pendingStickerSort) {
            return;
        }
        var view = new StickerLayers.View(Vec3.ZERO, false);
        if (itemPose != null) {
            // 物品顶点尚未乘显示变换。图集沿正 Z 正交观察，手持和掉落实体从相机原点透视观察。
            var inverse = new Matrix4f(itemPose.last().pose()).invert();
            boolean ortho = RenderSystem.getProjectionType() == ProjectionType.ORTHOGRAPHIC;
            var camera = ortho ? inverse.transformDirection(new Vector3f(0, 0, 1)) : inverse.transformPosition(new Vector3f());
            view = new StickerLayers.View(new Vec3(camera), ortho);
        }
        sortStickerLayers(view, itemPose != null);
    }

    void sortStickerLayers(StickerLayers.View view, boolean local) {
        pendingStickerSort = false;
        var layers = new SortedLayers();
        var original = List.copyOf(this.parts);
        this.batch = null;
        this.parts.clear();
        List<StickerLayers.Polygon> polygons = new ArrayList<>();
        for (Part part : original) {
            if (part instanceof Sticker sticker) {
                sticker.mesh.polygons(sticker.local, sticker.type, sticker.light, sticker.overlay, view, polygons);
            } else if (part instanceof Batch mesh && mesh.type.mode() == VertexFormat.Mode.QUADS) {
                // GUI 的固定方块缓冲区留到帧末刷批，会越过贴面。切到相同图集的独立玻璃批次。
                RenderType type = local && mesh.type == Sheets.translucentBlockItemSheet()
                    ? ClearPlasticRenderTypes.molded(TextureAtlas.LOCATION_BLOCKS) : mesh.type;
                mesh.collectPolygons(polygons, view, type);
            } else {
                StickerLayers.sort(polygons, view, layers);
                polygons.clear();
                layers.current = null;
                this.parts.add(part);
            }
        }
        StickerLayers.sort(polygons, view, layers);
    }

    void sortWorldStickers(Matrix4fc viewRotation) {
        if (pendingStickerSort && !sortCubes(viewRotation)) {
            sortStickerLayers(new StickerLayers.View(Vec3.ZERO, false), false);
        }
    }

    private boolean sortCubes(Matrix4fc viewRotation) {
        var hosts = cubes;
        if (hosts == null || hosts.isEmpty()) {
            return false;
        }
        var unit = new AABB(0, 0, 0, 1, 1, 1);
        var boxes = new ArrayList<StickerCubeOrder>(hosts.size());
        var eyes = new ArrayList<Vector3f>(hosts.size());
        int next = 0;
        for (var cube : hosts) {
            if (cube.first != next) {
                return false;
            }
            AABB bounds = cube.shape == null ? unit : cube.shape.bounds();
            var inverse = new Matrix4f(cube.local.pose()).invert();
            for (int index = cube.first; index < cube.end; index++) {
                var part = parts.get(index);
                if (part instanceof Sticker sticker) {
                    var outer = sticker.appearance.bounds(cube.shape);
                    if (outer == null) {
                        return false;
                    }
                    bounds = outer;
                } else if (!(part instanceof Batch mesh && mesh.insideHost(inverse, cube.shape))) {
                    return false;
                }
            }
            eyes.add(inverse.transformPosition(new Vector3f()));
            boxes.add(new StickerCubeOrder(bounds, cube.local.pose(), viewRotation));
            next = cube.end;
        }
        if (next != parts.size()) {
            return false;
        }
        var layers = StickerCubeOrder.layers(boxes);
        if (layers == null) {
            return false;
        }
        final var original = List.copyOf(parts);
        parts.clear();
        batch = null;
        pendingStickerSort = false;
        for (var layer : layers) {
            List<Deque<Run>> sequences = new ArrayList<>(layer.size());
            for (var group : layer) {
                var runs = new ArrayDeque<Run>();
                if (group.size() > 1) {
                    var anchor = hosts.get(group.getFirst()).local;
                    var inverse = new PoseStack();
                    inverse.mulPose(new Matrix4f(anchor.pose()).invert());
                    var sources = new ArrayList<StickerIntersections.Source>();
                    for (int member : group) {
                        var cube = hosts.get(member);
                        for (int index = cube.first; index < cube.end; index++) {
                            var part = original.get(index);
                            if (part instanceof Sticker sticker) {
                                var relative = member == group.getFirst() ? new Matrix4f()
                                    : new Matrix4f(inverse.last().pose()).mul(sticker.local.pose());
                                sources.add(new StickerIntersections.Ink(sticker.mesh, relative, sticker.type, sticker.light,
                                    sticker.overlay, sticker.mesh.visibleFaces(eyes.get(member))));
                            } else if (part instanceof Batch mesh) {
                                sources.add(new StickerIntersections.Shell(mesh.toLocal(inverse.last())));
                            }
                        }
                    }
                    for (var mesh : StickerIntersections.cut(sources)) {
                        runs.add(new Run(mesh.type, new PlacedBatch(mesh, anchor)));
                    }
                } else {
                    int member = group.getFirst();
                    var cube = hosts.get(member);
                    var shells = new ArrayList<Run>();
                    var inks = new ArrayList<Run>();
                    for (int index = cube.first; index < cube.end; index++) {
                        Part part = original.get(index);
                        if (part instanceof Sticker sticker) {
                            sticker.eye = eyes.get(member);
                            (sticker.mesh.back() ? runs : inks).add(new Run(sticker.type, sticker));
                        } else if (part instanceof Batch mesh) {
                            shells.add(new Run(mesh.type, mesh));
                        }
                    }
                    runs.addAll(shells);
                    runs.addAll(inks);
                }
                sequences.add(runs);
            }
            StickerLayers.merge(sequences, Run::type, run -> parts.add(new CubeBatch(run.getFirst().type,
                run.stream().map(Run::part).toList(), parts.size() + 1)));
        }
        return true;
    }

    private record Run(RenderType type, Part part) {
    }

    private final class PlacedBatch implements Part {
        private final Batch batch;
        private final PoseStack.Pose local;

        private PlacedBatch(Batch batch, PoseStack.Pose local) {
            this.batch = batch;
            this.local = local;
        }

        @Override
        public void submit(PoseStack parent, SubmitNodeCollector collector, CameraRenderState camera) {
            parent.pushPose();
            parent.mulPose(local.pose());
            collector.submitCustomGeometry(parent, batch.type, this::emit);
            parent.popPose();
        }

        private void emit(PoseStack.Pose pose, VertexConsumer out) {
            batch.emit(pose, out);
            Reference.reachabilityFence(appearances);
        }
    }

    private record CubeBatch(RenderType type, List<Part> meshes, int order) implements Part {
        @Override
        public void submit(PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
            collector.order(order).submitCustomGeometry(pose, type, this::emit);
        }

        private void emit(PoseStack.Pose parent, VertexConsumer out) {
            var pose = new PoseStack();
            for (var mesh : meshes) {
                if (mesh instanceof Sticker sticker) {
                    pose.last().set(parent);
                    pose.mulPose(sticker.local.pose());
                    sticker.emit(pose.last(), out);
                } else if (mesh instanceof PlacedBatch cut) {
                    pose.last().set(parent);
                    pose.mulPose(cut.local.pose());
                    cut.emit(pose.last(), out);
                } else if (mesh instanceof Batch shell) {
                    shell.emit(parent, out);
                }
            }
        }
    }

    private final class SortedLayers implements Consumer<List<StickerLayers.Polygon>> {
        private int order;
        private @Nullable SortedBatch current;

        @Override
        public void accept(List<StickerLayers.Polygon> layer) {
            for (var polygon : layer) {
                if (current == null || current.type != polygon.type()) {
                    current = new SortedBatch(polygon.type(), ++order);
                    parts.add(current);
                }
                current.polygons.add(polygon);
            }
        }
    }

    private final class SortedBatch implements Part {
        private final RenderType type;
        private final int order;
        private final List<StickerLayers.Polygon> polygons = new ArrayList<>();

        private SortedBatch(RenderType type, int order) {
            this.type = type;
            this.order = order;
        }

        @Override
        public void submit(PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
            collector.order(order).submitCustomGeometry(pose, type, this::emit);
        }

        private void emit(PoseStack.Pose pose, VertexConsumer out) {
            var position = new Vector3f();
            var normal = new Vector3f();
            for (var polygon : polygons) {
                polygon.emit(pose, out, position, normal);
            }
            Reference.reachabilityFence(appearances);
        }
    }

    void groupOpaqueMaterials() {
        if (appearances == null) {
            return;
        }
        // 此通道仅收集会写入深度的流体和贴纸，跨实体的同一材质可以在一次绘制中提交。
        var groups = new LinkedHashMap<RenderType, List<Part>>();
        for (var part : parts) {
            RenderType type;
            if (part instanceof Batch mesh) {
                type = mesh.type;
            } else if (part instanceof Sticker sticker) {
                type = sticker.type;
            } else {
                return;
            }
            groups.computeIfAbsent(type, ignored -> new ArrayList<>()).add(part);
        }
        parts.clear();
        groups.values().forEach(parts::addAll);
        batch = null;
    }

    public void draw(PoseStack pose, MultiBufferSource.BufferSource buffers, CameraRenderState camera) {
        Minecraft minecraft = Minecraft.getInstance();
        FeatureRenderDispatcher features = null;
        try {
            for (Part part : this.parts) {
                if (part instanceof Batch batch) {
                    batch.emit(pose.last(), buffers.getBuffer(batch.type));
                } else if (part instanceof Sticker sticker) {
                    sticker.draw(pose, buffers);
                } else if (part instanceof CubeBatch group) {
                    group.emit(pose.last(), buffers.getBuffer(group.type));
                    buffers.endBatch(group.type);
                } else if (part instanceof SortedBatch sorted) {
                    sorted.emit(pose.last(), buffers.getBuffer(sorted.type));
                    buffers.endBatch(sorted.type);
                } else {
                    if (features == null) {
                        var renderBuffers = minecraft.renderBuffers();
                        features = new FeatureRenderDispatcher(new SubmitNodeStorage(), minecraft.getModelManager(),
                            buffers, minecraft.getAtlasManager(), renderBuffers.outlineBufferSource(),
                            renderBuffers.crumblingBufferSource(), minecraft.font, minecraft.gameRenderer.getGameRenderState());
                    }
                    buffers.endBatch();
                    part.submit(pose, features.getSubmitNodeStorage(), camera);
                    features.renderAllFeatures();
                    buffers.endBatch();
                }
            }
        } finally {
            if (features != null) {
                features.close();
            }
        }
    }

    public void nested(PoseStack pose, Part part) {
        Matrix4f transform = new Matrix4f(pose.last().pose());
        this.batch = null;
        this.parts.add((parent, collector, camera) -> {
            parent.pushPose();
            parent.mulPose(transform);
            part.submit(parent, collector, camera);
            parent.popPose();
        });
    }

    public static void item(ItemStack stack, ItemDisplayContext context, int light, int overlay,
                            PoseStack pose, MultiBufferSource buffers, Level level, int seed) {
        ItemStackRenderState state = new ItemStackRenderState();
        Minecraft.getInstance().getItemModelResolver().updateForTopItem(state, stack, context, level, null, seed);
        ((PlasticRenderGeometry) buffers).nested(pose, (parent, collector, camera) -> state.submit(parent, collector, light, overlay, 0));
    }

    @FunctionalInterface
    public interface Part {
        void submit(PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera);
    }

    public static final class EntityState extends EntityRenderState {
        public int packedLightOverride = -1;
        public final PlasticRenderGeometry geometry = new PlasticRenderGeometry();
    }

    public static final class BlockState extends BlockEntityRenderState {
        public final PlasticRenderGeometry geometry = new PlasticRenderGeometry();
    }

    static final class Batch implements VertexConsumer, Part {
        private static final int STRIDE = 12;
        final RenderType type;
        private final int order;
        int[] vertices = new int[STRIDE * 16];
        private int size;

        Batch(RenderType type, int order) {
            this.type = type;
            this.order = order;
        }

        int vertexCount() {
            return size / STRIDE;
        }

        private Batch toLocal(PoseStack.Pose inverse) {
            var local = new Batch(type, order);
            local.vertices = Arrays.copyOf(vertices, size);
            local.size = size;
            var point = new Vector3f();
            var normal = new Vector3f();
            for (int index = 0; index < size; index += STRIDE) {
                inverse.pose().transformPosition(value(index), value(index + 1), value(index + 2), point);
                inverse.transformNormal(value(index + 8), value(index + 9), value(index + 10), normal);
                local.vertices[index] = Float.floatToIntBits(point.x);
                local.vertices[index + 1] = Float.floatToIntBits(point.y);
                local.vertices[index + 2] = Float.floatToIntBits(point.z);
                local.vertices[index + 8] = Float.floatToIntBits(normal.x);
                local.vertices[index + 9] = Float.floatToIntBits(normal.y);
                local.vertices[index + 10] = Float.floatToIntBits(normal.z);
            }
            return local;
        }

        @Override
        public void submit(PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
            collector.order(this.order).submitCustomGeometry(pose, this.type, this::emit);
        }

        private void emit(PoseStack.Pose pose, VertexConsumer out) {
            var position = new Vector3f();
            var normal = new Vector3f();
            for (int index = 0; index < this.size; index += STRIDE) {
                pose.pose().transformPosition(value(index), value(index + 1), value(index + 2), position);
                pose.transformNormal(value(index + 8), value(index + 9), value(index + 10), normal);
                if (type.mode() == VertexFormat.Mode.QUADS) {
                    out.addVertex(position.x, position.y, position.z, this.vertices[index + 3], value(index + 4), value(index + 5),
                        this.vertices[index + 6], this.vertices[index + 7], normal.x, normal.y, normal.z);
                } else {
                    out.addVertex(position.x, position.y, position.z).setColor(this.vertices[index + 3])
                        .setUv(value(index + 4), value(index + 5)).setOverlay(this.vertices[index + 6]).setLight(this.vertices[index + 7])
                        .setNormal(normal.x, normal.y, normal.z).setLineWidth(value(index + 11));
                }
            }
        }

        private boolean insideHost(Matrix4fc inverse, @Nullable PlasticConvexShape shape) {
            if (type.mode() != VertexFormat.Mode.QUADS) {
                return false;
            }
            var point = new Vector3f();
            var faces = shape == null ? List.<PlasticConvexShape.Face>of() : shape.faces();
            for (int index = 0; index < size; index += STRIDE) {
                inverse.transformPosition(value(index), value(index + 1), value(index + 2), point);
                if (shape == null) {
                    if (Math.min(point.x, Math.min(point.y, point.z)) < -1e-5f
                        || Math.max(point.x, Math.max(point.y, point.z)) > 1 + 1e-5f) {
                        return false;
                    }
                } else {
                    for (var face : faces) {
                        var normal = face.normal();
                        if (point.x * normal.x + point.y * normal.y + point.z * normal.z > face.planeOffset() + 1e-5) {
                            return false;
                        }
                    }
                }
            }
            return true;
        }

        void collectPolygons(List<StickerLayers.Polygon> polygons, StickerLayers.@Nullable View view, RenderType type) {
            for (int start = 0; start + STRIDE * 4 <= this.size; start += STRIDE * 4) {
                List<StickerLayers.Vertex> quad = new ArrayList<>(4);
                for (int corner = 0; corner < 4; corner++) {
                    int index = start + corner * STRIDE;
                    var point = new Vec3(value(index), value(index + 1), value(index + 2));
                    var normal = new Vec3(value(index + 8), value(index + 9), value(index + 10));
                    if (quad.isEmpty() || !quad.getLast().position().equals(point)) {
                        quad.add(new StickerLayers.Vertex(point, this.vertices[index + 3], value(index + 4), value(index + 5),
                            this.vertices[index + 6], this.vertices[index + 7], normal));
                    }
                }
                if (quad.size() >= 3 && (view == null || !StickerRenderTypes.isDeferred(this.type)
                    || view.inFront(quad.getFirst().normal(), quad.getFirst().position()))) {
                    polygons.add(new StickerLayers.Polygon(type, quad));
                }
            }
        }

        private float value(int index) {
            return Float.intBitsToFloat(this.vertices[index]);
        }

        private void put(int offset, float value) {
            this.vertices[this.size - STRIDE + offset] = Float.floatToRawIntBits(value);
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            if (this.size == this.vertices.length) {
                this.vertices = Arrays.copyOf(this.vertices, this.size * 2);
            }
            this.size += STRIDE;
            put(0, x);
            put(1, y);
            put(2, z);
            this.vertices[this.size - STRIDE + 6] = OverlayTexture.NO_OVERLAY;
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            return setColor(ARGB.color(a, r, g, b));
        }

        @Override
        public VertexConsumer setColor(int argb) {
            this.vertices[this.size - STRIDE + 3] = argb;
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            put(4, u);
            put(5, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            this.vertices[this.size - STRIDE + 6] = (u & 65535) | v << 16;
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            this.vertices[this.size - STRIDE + 7] = (u & 65535) | v << 16;
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            put(8, x);
            put(9, y);
            put(10, z);
            return this;
        }

        @Override
        public VertexConsumer setLineWidth(float width) {
            put(11, width);
            return this;
        }
    }
}
