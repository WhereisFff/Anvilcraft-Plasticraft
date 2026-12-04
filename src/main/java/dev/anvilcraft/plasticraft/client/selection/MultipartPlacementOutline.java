package dev.anvilcraft.plasticraft.client.selection;

import com.google.common.cache.CacheBuilder;
import com.google.common.cache.CacheLoader;
import com.google.common.cache.LoadingCache;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.anvilcraft.lib.v2.cube.client.SelectionPart;
import dev.anvilcraft.lib.v2.cube.geometry.ConvexShape;
import dev.anvilcraft.lib.v2.cube.geometry.OutlineBuilder;
import dev.anvilcraft.lib.v2.cube.geometry.PackedOutline;
import dev.anvilcraft.lib.v2.cube.geometry.SelectionGeometry;
import it.unimi.dsi.fastutil.doubles.DoubleOpenHashSet;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Matrix4d;
import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

import static dev.anvilcraft.plasticraft.client.selection.PlasticSelectionGeometry.GEOMETRY_SCALE;

/** 同一格里的模型部件共用一份几何和首次绘制的轮廓。 */
public record MultipartPlacementOutline(SelectionPart part, PackedOutline initial) {
    private static final int CACHE_BYTES = 2 * 1024 * 1024;
    private static final LoadingCache<List<SelectionPart>, MultipartPlacementOutline> CACHE = CacheBuilder.newBuilder()
        .concurrencyLevel(1)
        .maximumWeight(CACHE_BYTES)
        .weigher((List<SelectionPart> key, MultipartPlacementOutline value) -> (int) Math.clamp(
            key.stream().mapToLong(part -> part.geometry().estimatedBytes()).sum()
                + value.part.geometry().estimatedBytes() + value.initial.estimatedBytes(), CACHE_BYTES / 16L, Integer.MAX_VALUE))
        .build(CacheLoader.from(MultipartPlacementOutline::merge));

    public static @Nullable MultipartPlacementOutline getIfSupported(List<SelectionPart> parts) {
        if (parts.isEmpty()) {
            return null;
        }
        if (parts.size() <= SelectionGeometry.MAX_SHAPES) {
            MultipartPlacementOutline cached = CACHE.getIfPresent(parts);
            if (cached != null) {
                return cached;
            }
        }
        long bytes = 0;
        int count = 0;
        for (SelectionPart part : parts) {
            count += part.geometry().shapes().size();
            bytes += part.geometry().estimatedBytes();
            if (count > SelectionGeometry.MAX_SHAPES || bytes > CACHE_BYTES) {
                return null;
            }
        }
        return CACHE.getUnchecked(List.copyOf(parts));
    }

    public static void clear() {
        CACHE.invalidateAll();
    }

    private static MultipartPlacementOutline merge(List<SelectionPart> parts) {
        List<ConvexShape> shapes = new ArrayList<>();
        for (SelectionPart part : parts) {
            PoseStack pose = new PoseStack();
            part.apply(pose);
            Matrix4d transform = new Matrix4d().scaling(GEOMETRY_SCALE).mul(new Matrix4d(pose.last().pose()));
            for (ConvexShape shape : part.geometry().shapes()) {
                shapes.add(shape.transform(transform));
            }
        }
        SelectionGeometry geometry = new SelectionGeometry(shapes, GEOMETRY_SCALE);
        return new MultipartPlacementOutline(new SelectionPart(geometry, new Matrix4f().scaling(1 / GEOMETRY_SCALE)),
            initialOutline(geometry));
    }

    private static PackedOutline initialOutline(SelectionGeometry geometry) {
        List<ConvexShape> shapes = geometry.shapes();
        var xs = new DoubleOpenHashSet();
        var ys = new DoubleOpenHashSet();
        var zs = new DoubleOpenHashSet();
        for (ConvexShape shape : shapes) {
            AABB box = shape.bounds();
            if (shape.vertices().size() != 8) {
                return edges(Shapes.create(geometry.bounds()));
            }
            for (Vec3 vertex : shape.vertices()) {
                if (!atBound(vertex.x, box.minX, box.maxX) || !atBound(vertex.y, box.minY, box.maxY)
                    || !atBound(vertex.z, box.minZ, box.maxZ)) {
                    return edges(Shapes.create(geometry.bounds()));
                }
            }
            if (shapes.size() <= 8) {
                continue;
            }
            xs.add(box.minX);
            xs.add(box.maxX);
            ys.add(box.minY);
            ys.add(box.maxY);
            zs.add(box.minZ);
            zs.add(box.maxZ);
            if ((long) (xs.size() - 1) * (ys.size() - 1) * (zs.size() - 1) > 4096) {
                return edges(Shapes.create(geometry.bounds()));
            }
        }
        VoxelShape union = Shapes.empty();
        for (ConvexShape shape : shapes) {
            union = Shapes.joinUnoptimized(union, Shapes.create(shape.bounds()), BooleanOp.OR);
        }
        return edges(union);
    }

    private static PackedOutline edges(VoxelShape shape) {
        List<OutlineBuilder.Segment> edges = new ArrayList<>();
        shape.forAllEdges((x0, y0, z0, x1, y1, z1) ->
            edges.add(new OutlineBuilder.Segment(new Vec3(x0, y0, z0), new Vec3(x1, y1, z1))));
        return PackedOutline.of(edges);
    }

    private static boolean atBound(double coordinate, double min, double max) {
        return Math.abs(coordinate - min) < 1e-7 || Math.abs(coordinate - max) < 1e-7;
    }
}
