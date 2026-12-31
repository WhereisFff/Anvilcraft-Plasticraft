package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/** 以可见贴纸为分割平面，先混合其后方的壳体及内容物，再绘制前方几何。 */
final class StickerLayers {
    private static final double EPSILON = 1e-5;

    private StickerLayers() {
    }

    record View(Vec3 camera, boolean orthographic) {
        boolean inFront(Vec3 normal, Vec3 point) {
            return normal.dot(camera) > (orthographic ? 0 : normal.dot(point));
        }
    }

    record Vertex(Vec3 position, int color, float u, float v, int overlay, int light, Vec3 normal, float glintU, float glintV) {
        Vertex(Vec3 position, int color, float u, float v, int overlay, int light, Vec3 normal) {
            this(position, color, u, v, overlay, light, normal, 0, 0);
        }

        Vertex between(Vertex other, double fraction) {
            float progress = (float) fraction;
            return new Vertex(position.lerp(other.position, fraction), ARGB.srgbLerp(progress, color, other.color),
                Mth.lerp(progress, u, other.u), Mth.lerp(progress, v, other.v), overlay, light, normal.lerp(other.normal, fraction),
                Mth.lerp(progress, glintU, other.glintU), Mth.lerp(progress, glintV, other.glintV));
        }

        void emit(PoseStack.Pose pose, VertexConsumer out, Vector3f point, Vector3f direction, boolean glint) {
            pose.pose().transformPosition((float) position.x, (float) position.y, (float) position.z, point);
            pose.transformNormal((float) normal.x, (float) normal.y, (float) normal.z, direction);
            out.addVertex(point.x, point.y, point.z, color, u, v, overlay, light, direction.x, direction.y, direction.z);
            if (glint) {
                out.setUv3(glintU, glintV);
            }
        }
    }

    record Polygon(RenderType type, List<Vertex> vertices) {
        void emit(PoseStack.Pose pose, VertexConsumer out, Vector3f point, Vector3f direction) {
            boolean glint = type.format().contains(DefaultVertexFormat.UV3_SEMANTIC_NAME);
            if (vertices.size() == 4) {
                for (var vertex : vertices) {
                    vertex.emit(pose, out, point, direction, glint);
                }
                return;
            }
            for (int index = 1; index + 1 < vertices.size(); index++) {
                vertices.getFirst().emit(pose, out, point, direction, glint);
                vertices.get(index).emit(pose, out, point, direction, glint);
                vertices.get(index + 1).emit(pose, out, point, direction, glint);
                vertices.get(index + 1).emit(pose, out, point, direction, glint);
            }
        }

        void split(Vec3 normal, double depth, List<Polygon> behind, List<Polygon> coplanar, List<Polygon> ahead) {
            double low = Double.POSITIVE_INFINITY;
            double high = Double.NEGATIVE_INFINITY;
            for (var vertex : vertices) {
                double distance = vertex.position.dot(normal) - depth;
                low = Math.min(low, distance);
                high = Math.max(high, distance);
            }
            if (high <= EPSILON) {
                (low < -EPSILON ? behind : coplanar).add(this);
            } else if (low >= -EPSILON) {
                ahead.add(this);
            } else {
                var back = new ArrayList<Vertex>();
                var front = new ArrayList<Vertex>();
                var previous = vertices.getLast();
                double before = previous.position.dot(normal) - depth;
                for (var current : vertices) {
                    double after = current.position.dot(normal) - depth;
                    if (before * after < 0) {
                        Vertex edge = previous.between(current, before / (before - after));
                        back.add(edge);
                        front.add(edge);
                    }
                    if (after <= 0) {
                        back.add(current);
                    }
                    if (after >= 0) {
                        front.add(current);
                    }
                    previous = current;
                    before = after;
                }
                behind.add(new Polygon(type, back));
                ahead.add(new Polygon(type, front));
            }
        }
    }

    private record Layer(List<Polygon> polygons, boolean sorted) {
    }

    private record Plane(Vec3 normal, double depth) {
    }

    private static @Nullable Polygon divider(List<Polygon> polygons) {
        var planes = new LinkedHashMap<Plane, Polygon>();
        for (var polygon : polygons) {
            if (StickerRenderTypes.isDeferred(polygon.type)) {
                var first = polygon.vertices.getFirst();
                planes.putIfAbsent(new Plane(first.normal, first.normal.dot(first.position)), polygon);
            }
        }
        if (planes.isEmpty()) {
            return null;
        }
        if (planes.size() == 1) {
            return planes.firstEntry().getValue();
        }
        var choices = new ArrayList<>(planes.values());
        var axis = choices.getFirst().vertices.getFirst().normal;
        choices.sort(Comparator.comparingDouble(polygon -> polygon.vertices.getFirst().position.dot(axis)));
        return choices.get(choices.size() / 2);
    }

    private record Projected(Polygon polygon, double minX, double maxX, double minY, double maxY) {
        static Projected of(Polygon polygon, View view, Vec3 axis, Vec3 right, Vec3 up) {
            double minX = Double.POSITIVE_INFINITY;
            double maxX = Double.NEGATIVE_INFINITY;
            double minY = Double.POSITIVE_INFINITY;
            double maxY = Double.NEGATIVE_INFINITY;
            for (var vertex : polygon.vertices) {
                Vec3 point = vertex.position;
                double depth = view.orthographic ? 1 : axis.dot(point) - axis.dot(view.camera);
                if (depth <= EPSILON) {
                    // 跨过投影中心的面可能占据整个视野，须保留和所有屏幕区间的排序关系。
                    return new Projected(polygon, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY,
                        Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY);
                }
                double x = (point.dot(right) - (view.orthographic ? 0 : view.camera.dot(right))) / depth;
                double y = (point.dot(up) - (view.orthographic ? 0 : view.camera.dot(up))) / depth;
                minX = Math.min(minX, x);
                maxX = Math.max(maxX, x);
                minY = Math.min(minY, y);
                maxY = Math.max(maxY, y);
            }
            return new Projected(polygon, minX, maxX, minY, maxY);
        }
    }

    private static List<List<Projected>> strips(List<Projected> polygons, boolean horizontal) {
        polygons.sort(horizontal ? Comparator.comparingDouble(Projected::minX) : Comparator.comparingDouble(Projected::minY));
        List<List<Projected>> groups = new ArrayList<>();
        double end = Double.NEGATIVE_INFINITY;
        for (var polygon : polygons) {
            double low = horizontal ? polygon.minX : polygon.minY;
            double high = horizontal ? polygon.maxX : polygon.maxY;
            if (groups.isEmpty() || low > end + EPSILON) {
                groups.add(new ArrayList<>());
                end = high;
            } else {
                end = Math.max(end, high);
            }
            groups.getLast().add(polygon);
        }
        return groups;
    }

    static void sort(List<Polygon> polygons, View view, Consumer<List<Polygon>> output) {
        if (polygons.size() < 32) {
            sortPlanes(polygons, view, output);
            return;
        }
        // 投影只用于证明两组图元在屏幕上分离。透视投影的辅助轴可以独立于相机旋转。
        Vec3 axis;
        if (view.orthographic) {
            axis = view.camera.scale(-1);
        } else {
            double x = 0;
            double y = 0;
            double z = 0;
            for (var polygon : polygons) {
                var point = polygon.vertices.getFirst().position;
                x += point.x - view.camera.x;
                y += point.y - view.camera.y;
                z += point.z - view.camera.z;
            }
            axis = new Vec3(x, y, z);
        }
        if (axis.lengthSqr() <= EPSILON * EPSILON) {
            sortPlanes(polygons, view, output);
            return;
        }
        axis = axis.normalize();
        Vec3 right = (Math.abs(axis.y) < 0.9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0)).cross(axis).normalize();
        Vec3 up = axis.cross(right);
        var projected = new ArrayList<Projected>(polygons.size());
        var originalOrder = new IdentityHashMap<Polygon, Integer>();
        for (var polygon : polygons) {
            originalOrder.put(polygon, originalOrder.size());
            projected.add(Projected.of(polygon, view, axis, right, up));
        }
        List<Deque<Polygon>> ordered = new ArrayList<>();
        Deque<List<Projected>> groups = new ArrayDeque<>();
        groups.add(projected);
        while (!groups.isEmpty()) {
            var group = groups.removeFirst();
            var separated = strips(group, true);
            if (separated.size() == 1) {
                separated = strips(group, false);
            }
            if (separated.size() > 1) {
                groups.addAll(separated);
            } else if (group.size() == polygons.size()) {
                sortPlanes(polygons, view, output);
                return;
            } else {
                var sequence = new ArrayDeque<Polygon>();
                var local = group.stream().map(Projected::polygon).sorted(Comparator.comparingInt(originalOrder::get)).toList();
                sortPlanes(local, view, sequence::addAll);
                ordered.add(sequence);
            }
        }
        merge(ordered, Polygon::type, output);
    }

    static <T> void merge(List<Deque<T>> ordered, Function<T, RenderType> material, Consumer<List<T>> output) {
        // 不相交的屏幕区间可以交替提交。每个区间只取队首相同材质，保留其内部混色顺序。
        ordered.removeIf(Deque::isEmpty);
        while (!ordered.isEmpty()) {
            var type = material.apply(ordered.getFirst().getFirst());
            var run = new ArrayList<T>();
            var iterator = ordered.iterator();
            while (iterator.hasNext()) {
                var sequence = iterator.next();
                while (!sequence.isEmpty() && material.apply(sequence.getFirst()) == type) {
                    run.add(sequence.removeFirst());
                }
                if (sequence.isEmpty()) {
                    iterator.remove();
                }
            }
            output.accept(run);
        }
    }

    private static void partition(List<Polygon> polygons, Polygon divider, Vec3 normal, double depth,
                                  List<Polygon> behind, List<Polygon> coplanar, List<Polygon> ahead) {
        for (var polygon : polygons) {
            if (polygon == divider) {
                coplanar.add(polygon);
            } else {
                polygon.split(normal, depth, behind, coplanar, ahead);
            }
        }
        if (coplanar.size() > 1) {
            // 透过壳体看到的基材位于壳外，贴合时仍应在壳之前混色，绘制入口的提交顺序各异。
            coplanar.sort(Comparator.comparingInt(polygon -> StickerRenderTypes.coplanarOrder(polygon.type)));
        }
    }

    static void sortPlanes(List<Polygon> polygons, @Nullable View view, Consumer<List<Polygon>> output) {
        Deque<Layer> layers = new ArrayDeque<>();
        layers.push(new Layer(polygons, false));
        while (!layers.isEmpty()) {
            var layer = layers.pop();
            if (layer.polygons.isEmpty()) {
                continue;
            }
            Polygon divider = layer.sorted ? null : divider(layer.polygons);
            if (divider == null) {
                output.accept(layer.polygons);
                continue;
            }
            var first = divider.vertices.getFirst();
            Vec3 normal = first.normal.normalize();
            double depth = normal.dot(first.position);
            List<Polygon> behind = new ArrayList<>();
            List<Polygon> coplanar = new ArrayList<>();
            List<Polygon> ahead = new ArrayList<>();
            partition(layer.polygons, divider, normal, depth, behind, coplanar, ahead);
            boolean front = view == null || view.inFront(normal, first.position);
            layers.push(new Layer(front ? ahead : behind, false));
            layers.push(new Layer(coplanar, true));
            layers.push(new Layer(front ? behind : ahead, false));
        }
    }
}
