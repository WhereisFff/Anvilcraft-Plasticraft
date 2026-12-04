package dev.anvilcraft.plasticraft.client.renderer;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.anvilcraft.plasticraft.block.UniversalPlasticShape;
import dev.anvilcraft.plasticraft.entity.collision.PlasticConvexShape;
import dev.anvilcraft.plasticraft.entity.collision.PlasticEntityGeometry;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import java.awt.geom.Area;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Function;

/** 缓存宿主局部坐标、法线和图集纹理坐标，实体、黏合方块和物品共用同一份顶点。 */
public final class EntityStickerRenderer {
    private static final StickerAppearance<Prepared> MESHES = new StickerAppearance<>(EntityStickerRenderer::bake);

    private static final Cache<PlasticEntityGeometry, StickerAppearance<Prepared>> THIN_MESHES =
        CacheBuilder.newBuilder().weakKeys().build();

    private EntityStickerRenderer() {
    }

    /** 可透视宿主在世界中先写不透明部分的深度，物品则与壳面一起按显示姿态排序。 */
    public enum Pass {
        OPAQUE_HOST, THIN_HOST, OPAQUE_DEPTH, TRANSLUCENT_SHELL, GLASS_ITEM
    }

    public static void render(List<EntitySticker> stickers, PoseStack pose, MultiBufferSource buffers,
                              int light, int overlay, Pass pass) {
        if (!stickers.isEmpty()) {
            MESHES.get(stickers).render(pose, buffers, light, overlay, pass);
        }
    }

    public static void renderOpaque(List<EntitySticker> stickers, PlasticEntityGeometry shape, PoseStack pose, MultiBufferSource buffers,
                                    int light, int overlay) {
        if (stickers.isEmpty()) {
            return;
        }
        opaqueMeshes(shape).get(stickers).render(pose, buffers, light, overlay,
            shape.sheetFaces().isEmpty() ? Pass.OPAQUE_HOST : Pass.THIN_HOST);
    }

    private static StickerAppearance<Prepared> opaqueMeshes(@Nullable PlasticEntityGeometry shape) {
        if (shape == null || shape.sheetFaces().isEmpty()) {
            return MESHES;
        }
        return THIN_MESHES.asMap().computeIfAbsent(shape, key -> {
            var faces = key.sheetFaces();
            return new StickerAppearance<>(list -> bake(list, StickerAtlas.INSTANCE, EntityStickerRenderer::substrate, faces));
        });
    }

    public static Surface surface(List<EntitySticker> sheets, @Nullable PlasticEntityGeometry shape, boolean transparent) {
        if (transparent) {
            return new Surface(MESHES.get(sheets), Pass.GLASS_ITEM);
        }
        var pass = shape == null || shape.sheetFaces().isEmpty() ? Pass.OPAQUE_HOST : Pass.THIN_HOST;
        return new Surface(opaqueMeshes(shape).get(sheets), pass);
    }

    /** 世界中的透明塑料先写不透明纹素的深度，再随壳面绘制半透明纹素。 */
    public static final class Surface {
        private final Prepared mesh;
        private final Pass pass;

        Surface(Prepared mesh, Pass pass) {
            this.mesh = mesh;
            this.pass = pass;
        }

        public @Nullable AABB bounds() {
            return this.mesh.meshBounds;
        }

        public void renderDepth(PoseStack pose, MultiBufferSource depth, int light, int overlay) {
            if (pass == Pass.GLASS_ITEM) {
                mesh.render(pose, depth, light, overlay, Pass.OPAQUE_DEPTH);
            }
        }

        public void renderShell(PoseStack pose, MultiBufferSource shell, int light, int overlay, boolean world) {
            mesh.render(pose, shell, light, overlay, world && pass == Pass.GLASS_ITEM ? Pass.TRANSLUCENT_SHELL : pass);
        }

        public void render(PoseStack pose, MultiBufferSource shell, @Nullable MultiBufferSource depth, int light, int overlay) {
            if (depth != null) {
                renderDepth(pose, depth, light, overlay);
            }
            renderShell(pose, shell, light, overlay, depth != null);
        }
    }

    static void cleanUp() {
        StickerIntersections.cleanUp();
        MESHES.cleanUp();
        THIN_MESHES.cleanUp();
        THIN_MESHES.asMap().values().forEach(StickerAppearance::cleanUp);
    }

    static void clear() {
        StickerAppearance.clearContents();
        StickerIntersections.clear();
        THIN_MESHES.invalidateAll();
        MESHES.clear();
        StickerRenderTypes.clear();
    }

    private static Prepared bake(List<EntitySticker> stickers) {
        return bake(stickers, StickerAtlas.INSTANCE, EntityStickerRenderer::substrate);
    }

    static Prepared bake(List<EntitySticker> stickers, StickerAtlas atlas, Function<Back, Texture> substrate) {
        return bake(stickers, atlas, substrate, null);
    }

    static Prepared bake(List<EntitySticker> stickers, StickerAtlas atlas, Function<Back, Texture> substrate,
                         @Nullable List<PlasticConvexShape.Face> thinFaces) {
        var faces = StickerMesh.fromTiles(StickerAppearance.tiles(stickers));
        if (thinFaces != null) {
            faces = thinBacks(faces, thinFaces);
        }
        var inks = new IdentityHashMap<StickerRaster, Texture>();
        var backs = new HashMap<Back, Texture>();
        return prepare(faces, face -> {
            if (face.back()) {
                var back = new Back(face.paint().substrate(), nearest(face.normal()));
                return backs.computeIfAbsent(back, substrate);
            }
            return inks.computeIfAbsent(face.paint().image(), image -> {
                var region = atlas.region(image);
                return new Texture(region.texture(), region.mapU(0), region.mapV(0), region.mapU(1), region.mapV(1), region);
            });
        });
    }

    private static List<StickerMesh.Face> thinBacks(List<StickerMesh.Face> faces, List<PlasticConvexShape.Face> sheets) {
        var masks = new HashMap<EntitySticker.Plane, Area>();
        var visible = new ArrayList<StickerMesh.Face>(faces.size());
        for (var face : faces) {
            if (!face.back()) {
                visible.add(face);
                continue;
            }
            var plane = face.paint().plane();
            Area mask = masks.computeIfAbsent(plane, key -> {
                var union = new Area();
                for (var sheet : sheets) {
                    Vec3 normal = sheet.normal().dot(key.normal()) < 0 ? sheet.normal().scale(-1) : sheet.normal();
                    if (key.normal().distanceToSqr(normal) < 1e-16
                        && Math.abs(key.normal().dot(sheet.vertices().getFirst()) - key.depth()) < 1e-8) {
                        union.add(new Area(StickerOutline.path(sheet.vertices().stream().map(key::project).toList())));
                    }
                }
                return union;
            });
            if (mask.isEmpty()) {
                continue;
            }
            var contour = new Area(StickerOutline.path(face.ring().stream().map(plane::project).toList()));
            if (mask.contains(contour.getBounds2D())) {
                visible.add(face);
                continue;
            }
            contour.intersect(mask);
            for (var polygon : StickerOutline.polygons(contour)) {
                var ring = polygon.reversed().stream().map(point -> plane.point(point.u(), point.v())).toList();
                if (ring.size() <= 4) {
                    visible.add(face.withRing(ring));
                } else {
                    for (int index = 1; index + 1 < ring.size(); index++) {
                        visible.add(face.withRing(List.of(ring.getFirst(), ring.get(index), ring.get(index + 1))));
                    }
                }
            }
        }
        return visible;
    }

    private static Direction nearest(Vec3 normal) {
        return Direction.getNearest(normal.x, normal.y, normal.z);
    }

    record Back(StickerRaster.Substrate substrate, Direction direction) {
    }

    private static Texture substrate(Back back) {
        var atlas = Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS);
        var sprite = atlas.apply(back.substrate.material().sprite(back.substrate.color()));
        var area = UniversalPlasticShape.uv(back.direction);
        var layout = UniversalPlasticShape.TEXTURE_LAYOUT;
        return new Texture(TextureAtlas.LOCATION_BLOCKS,
            sprite.getU((float) area.x() / layout.atlasWidth()), sprite.getV((float) area.y() / layout.atlasHeight()),
            sprite.getU((float) (area.x() + area.width()) / layout.atlasWidth()),
            sprite.getV((float) (area.y() + area.height()) / layout.atlasHeight()), null);
    }

    record Texture(ResourceLocation texture, float u0, float v0, float u1, float v1, StickerAtlas.@Nullable Region region) {
    }

    private record Material(ResourceLocation page, boolean back, boolean solid, boolean opaqueTexels) {
    }

    private static Prepared prepare(List<StickerMesh.Face> faces, Function<StickerMesh.Face, Texture> textures) {
        AABB bounds = null;
        var batches = new LinkedHashMap<Material, FloatArrayList>();
        Set<StickerAtlas.Region> regions = new HashSet<>();
        for (var face : faces) {
            Texture texture = textures.apply(face);
            if (texture.region != null) {
                regions.add(texture.region);
            }
            boolean opaqueTexels = face.back() ? face.solid() : face.paint().image().hasOpaque();
            var key = new Material(texture.texture, face.back(), face.solid(), opaqueTexels);
            var data = batches.computeIfAbsent(key, ignored -> new FloatArrayList());
            var normal = face.normal();
            data.add((float) normal.x);
            data.add((float) normal.y);
            data.add((float) normal.z);
            var ring = face.ring();
            for (int index = 0; index < 4; index++) {
                Vec3 point = ring.get(Math.min(index, ring.size() - 1));
                bounds = bounds == null ? new AABB(point, point) : bounds.minmax(new AABB(point, point));
                var uv = face.uv(point);
                data.add((float) point.x);
                data.add((float) point.y);
                data.add((float) point.z);
                data.add((float) (texture.u0 + uv.u() * (texture.u1 - texture.u0)));
                data.add((float) (texture.v0 + uv.v() * (texture.v1 - texture.v0)));
            }
        }
        List<Batch> packed = new ArrayList<>(batches.size());
        batches.forEach((material, data) -> packed.add(new Batch(material, data.toFloatArray())));
        return new Prepared(List.copyOf(packed), List.copyOf(regions), Exterior.of(faces), bounds);
    }

    private static final class Exterior {
        private final List<EntitySticker.Plane> inks;
        private final Set<EntitySticker.Plane> backs;
        private final AABB bounds;
        private final @Nullable AABB cube;
        private final WeakHashMap<PlasticConvexShape, Optional<AABB>> shapes = new WeakHashMap<>();

        private Exterior(List<EntitySticker.Plane> inks, Set<EntitySticker.Plane> backs, AABB bounds) {
            this.inks = inks;
            this.backs = backs;
            this.bounds = bounds;
            boolean unit = inks.stream().allMatch(plane -> {
                Vec3 normal = plane.normal();
                return Math.max(0, normal.x) + Math.max(0, normal.y) + Math.max(0, normal.z) <= plane.depth() + 1e-8;
            }) && backs.stream().allMatch(plane -> {
                var axis = nearest(plane.normal());
                return plane.normal().distanceToSqr(Vec3.atLowerCornerOf(axis.getNormal())) <= 1e-16
                    && Math.abs(plane.depth() - Math.max(0, axis.getStepX() + axis.getStepY() + axis.getStepZ())) <= 1e-8;
            });
            cube = unit ? bounds.minmax(new AABB(0, 0, 0, 1, 1, 1)) : null;
        }

        private static @Nullable Exterior of(List<StickerMesh.Face> faces) {
            // 复杂裁面直接使用通用排序，限制首次烘焙的支撑平面检查成本。
            if (faces.isEmpty() || faces.size() > 256) {
                return null;
            }
            var points = new HashSet<Vec3>();
            var inks = new HashSet<EntitySticker.Plane>();
            var backs = new HashSet<EntitySticker.Plane>();
            var first = faces.getFirst().ring().getFirst();
            var bounds = new AABB(first, first);
            for (var face : faces) {
                if (face.back()) {
                    backs.add(face.paint().plane());
                } else {
                    inks.add(new EntitySticker.Plane(face.normal(), face.normal().dot(face.ring().getFirst())));
                }
                for (Vec3 point : face.ring()) {
                    if (points.add(point)) {
                        bounds = bounds.minmax(new AABB(point, point));
                    }
                }
            }
            for (var plane : inks) {
                if (points.stream().anyMatch(point -> plane.normal().dot(point) > plane.depth() + 1e-8)) {
                    return null;
                }
            }
            return new Exterior(List.copyOf(inks), backs, bounds);
        }

        private Optional<AABB> molded(PlasticConvexShape shape) {
            for (var plane : backs) {
                if (shape.faces().stream().noneMatch(face -> face.normal().distanceToSqr(plane.normal()) <= 1e-16
                    && Math.abs(face.planeOffset() - plane.depth()) <= 1e-8)) {
                    return Optional.empty();
                }
            }
            for (var plane : inks) {
                if (shape.vertices().stream().anyMatch(point -> plane.normal().dot(point) > plane.depth() + 1e-8)) {
                    return Optional.empty();
                }
            }
            return Optional.of(bounds.minmax(shape.bounds()));
        }
    }

    record Prepared(List<Batch> batches, List<StickerAtlas.Region> regions, @Nullable Exterior exterior, @Nullable AABB meshBounds) {
        @Nullable AABB bounds(@Nullable PlasticConvexShape shape) {
            if (exterior == null) {
                return null;
            }
            return shape == null ? exterior.cube : exterior.shapes.computeIfAbsent(shape, exterior::molded).orElse(null);
        }

        void render(PoseStack pose, MultiBufferSource buffers, int light, int overlay, Pass pass) {
            PoseStack.Pose local = null;
            for (Batch batch : batches) {
                var material = batch.material;
                if ((pass == Pass.OPAQUE_HOST && material.back) || (pass == Pass.OPAQUE_DEPTH && !material.opaqueTexels)
                    || (pass == Pass.TRANSLUCENT_SHELL && material.solid)) {
                    continue;
                }
                var side = material.back ? StickerRenderTypes.BACK : StickerRenderTypes.FRONT;
                RenderType type = side.type(material.page, pass == Pass.OPAQUE_DEPTH || material.solid,
                    pass == Pass.GLASS_ITEM || pass == Pass.TRANSLUCENT_SHELL);
                if (buffers instanceof StickerGeometry geometry) {
                    if (local == null) {
                        local = pose.last().copy();
                        geometry.retain(this);
                    }
                    geometry.sticker(this, batch, local, type, light, overlay);
                } else {
                    batch.emit(pose.last(), buffers.getBuffer(type), light, overlay);
                }
            }
        }
    }

    record Batch(Material material, float[] data) {
        private static final int QUAD = 3 + 4 * 5;

        int vertexCount() {
            return data.length / QUAD * 4;
        }

        boolean back() {
            return material.back;
        }

        private boolean visible(Vector3f eye, int start) {
            return (eye.x - data[start + 3]) * data[start] + (eye.y - data[start + 4]) * data[start + 1]
                + (eye.z - data[start + 5]) * data[start + 2] > 0;
        }

        BitSet visibleFaces(Vector3f eye) {
            var visible = new BitSet(data.length / QUAD);
            for (int start = 0; start < data.length; start += QUAD) {
                if (visible(eye, start)) {
                    visible.set(start / QUAD);
                }
            }
            return visible;
        }

        void emit(PoseStack.Pose pose, VertexConsumer output, int light, int overlay) {
            emit(pose, output, light, overlay, null);
        }

        void emit(PoseStack.Pose pose, VertexConsumer output, int light, int overlay, @Nullable Vector3f eye) {
            var position = new Vector3f();
            var normal = new Vector3f();
            for (int start = 0; start < data.length; start += QUAD) {
                if (eye != null && !visible(eye, start)) {
                    continue;
                }
                pose.transformNormal(data[start], data[start + 1], data[start + 2], normal);
                for (int index = start + 3; index < start + QUAD; index += 5) {
                    pose.pose().transformPosition(data[index], data[index + 1], data[index + 2], position);
                    output.addVertex(position.x, position.y, position.z, -1, data[index + 3], data[index + 4],
                        overlay, light, normal.x, normal.y, normal.z);
                }
            }
        }

        void polygons(PoseStack.Pose pose, RenderType type, int light, int overlay,
                      StickerLayers.View view, List<StickerLayers.Polygon> output) {
            polygons(pose, type, light, overlay, view, null, output);
        }

        void polygons(PoseStack.Pose pose, RenderType type, int light, int overlay, StickerLayers.@Nullable View view,
                      @Nullable BitSet visible, List<StickerLayers.Polygon> output) {
            var position = new Vector3f();
            var normal = new Vector3f();
            for (int start = 0; start < data.length; start += QUAD) {
                if (visible != null && !visible.get(start / QUAD)) {
                    continue;
                }
                var direction = new Vec3(pose.transformNormal(data[start], data[start + 1], data[start + 2], normal));
                pose.pose().transformPosition(data[start + 3], data[start + 4], data[start + 5], position);
                var first = new Vec3(position);
                if (view != null && !view.inFront(direction, first)) {
                    continue;
                }
                List<StickerLayers.Vertex> vertices = new ArrayList<>(4);
                vertices.add(new StickerLayers.Vertex(first, -1, data[start + 6], data[start + 7], overlay, light, direction));
                for (int index = start + 8; index < start + QUAD; index += 5) {
                    if (data[index] == data[index - 5] && data[index + 1] == data[index - 4] && data[index + 2] == data[index - 3]) {
                        continue;
                    }
                    var point = new Vec3(pose.pose().transformPosition(data[index], data[index + 1], data[index + 2], position));
                    vertices.add(new StickerLayers.Vertex(point, -1, data[index + 3], data[index + 4], overlay, light, direction));
                }
                output.add(new StickerLayers.Polygon(type, vertices));
            }
        }
    }
}
