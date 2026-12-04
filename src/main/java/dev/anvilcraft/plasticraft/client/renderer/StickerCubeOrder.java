package dev.anvilcraft.plasticraft.client.renderer;

import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** 用屏幕区间及有向包围盒分离轴确定凸宿主之间的前后关系，互穿宿主保留精确的面排序。 */
final class StickerCubeOrder {
    private static final int INTERSECT = 2;
    private static final float EPSILON = 1e-5f;
    private final Vector3f center;
    private final Vector3f[] axes;
    private float left = Float.POSITIVE_INFINITY;
    private float right = Float.NEGATIVE_INFINITY;
    private float bottom = Float.POSITIVE_INFINITY;
    private float top = Float.NEGATIVE_INFINITY;
    private float near = Float.POSITIVE_INFINITY;
    private float far = Float.NEGATIVE_INFINITY;

    StickerCubeOrder(AABB bounds, Matrix4fc local, Matrix4fc view) {
        center = local.transformPosition(bounds.getCenter().toVector3f(), new Vector3f());
        axes = new Vector3f[]{
            local.transformDirection((float) bounds.getXsize() / 2, 0, 0, new Vector3f()),
            local.transformDirection(0, (float) bounds.getYsize() / 2, 0, new Vector3f()),
            local.transformDirection(0, 0, (float) bounds.getZsize() / 2, new Vector3f())
        };
        Matrix4f projection = new Matrix4f(view).mul(local);
        var point = new Vector3f();
        for (int corner = 0; corner < 8; corner++) {
            projection.transformPosition((float) ((corner & 1) == 0 ? bounds.minX : bounds.maxX),
                (float) ((corner & 2) == 0 ? bounds.minY : bounds.maxY), (float) ((corner & 4) == 0 ? bounds.minZ : bounds.maxZ), point);
            near = Math.min(near, -point.z);
            far = Math.max(far, -point.z);
            if (point.z < -EPSILON) {
                left = Math.min(left, point.x / -point.z);
                right = Math.max(right, point.x / -point.z);
                bottom = Math.min(bottom, point.y / -point.z);
                top = Math.max(top, point.y / -point.z);
            }
        }
        if (near <= EPSILON) {
            left = bottom = Float.NEGATIVE_INFINITY;
            right = top = Float.POSITIVE_INFINITY;
        }
    }

    private int compare(StickerCubeOrder other) {
        if (right < other.left - EPSILON || other.right < left - EPSILON || top < other.bottom - EPSILON || other.top < bottom - EPSILON) {
            return 0;
        }
        if (near > other.far + EPSILON) {
            return 1;
        }
        if (other.near > far + EPSILON) {
            return -1;
        }
        var axis = new Vector3f();
        for (int index = 0; index < 3; index++) {
            int next = (index + 1) % 3;
            int side = separated(other, axes[index].cross(axes[next], axis));
            if (side != INTERSECT) {
                return side;
            }
            side = separated(other, other.axes[index].cross(other.axes[next], axis));
            if (side != INTERSECT) {
                return side;
            }
            for (var direction : other.axes) {
                side = separated(other, axes[index].cross(direction, axis));
                if (side != INTERSECT) {
                    return side;
                }
            }
        }
        return INTERSECT;
    }

    private int separated(StickerCubeOrder other, Vector3f axis) {
        float limit = EPSILON * axis.length();
        float lowCenter = center.dot(axis);
        float highCenter = other.center.dot(axis);
        float lowRadius = radius(axis);
        float highRadius = other.radius(axis);
        if (lowCenter + lowRadius < highCenter - highRadius - limit) {
            return highCenter - highRadius <= 0 ? 1 : lowCenter + lowRadius >= 0 ? -1 : 0;
        }
        if (highCenter + highRadius < lowCenter - lowRadius - limit) {
            return lowCenter - lowRadius <= 0 ? -1 : highCenter + highRadius >= 0 ? 1 : 0;
        }
        return INTERSECT;
    }

    private float radius(Vector3f axis) {
        return Math.abs(axes[0].dot(axis)) + Math.abs(axes[1].dot(axis)) + Math.abs(axes[2].dot(axis));
    }

    private record Edge(int far, int near) {
    }

    private static int representative(int[] parents, int index) {
        while (index != parents[index]) {
            parents[index] = parents[parents[index]];
            index = parents[index];
        }
        return index;
    }

    static @Nullable List<List<List<Integer>>> layers(List<StickerCubeOrder> cubes) {
        int size = cubes.size();
        int[] parents = new int[size];
        Integer[] sweep = new Integer[size];
        Arrays.setAll(parents, index -> index);
        Arrays.setAll(sweep, index -> index);
        Arrays.sort(sweep, (first, second) -> Float.compare(cubes.get(first).left, cubes.get(second).left));
        var edges = new ArrayList<Edge>();
        boolean intersecting = false;
        for (int i = 0; i < size; i++) {
            int first = sweep[i];
            var cube = cubes.get(first);
            for (int j = i + 1; j < size; j++) {
                int second = sweep[j];
                var other = cubes.get(second);
                if (other.left > cube.right + EPSILON) {
                    break;
                }
                int relation = cube.compare(other);
                if (relation == INTERSECT) {
                    intersecting = true;
                    parents[representative(parents, second)] = representative(parents, first);
                } else if (relation != 0) {
                    edges.add(relation > 0 ? new Edge(first, second) : new Edge(second, first));
                }
            }
        }
        if (!intersecting && edges.isEmpty() && size > 0) {
            List<List<Integer>> layer = new ArrayList<>(size);
            for (int index = 0; index < size; index++) {
                layer.add(List.of(index));
            }
            return List.of(layer);
        }
        List<List<Integer>> groups = new ArrayList<>(size);
        List<List<Integer>> nearer = new ArrayList<>(size);
        for (int index = 0; index < size; index++) {
            groups.add(new ArrayList<>());
            nearer.add(new ArrayList<>());
        }
        for (int index = 0; index < size; index++) {
            groups.get(representative(parents, index)).add(index);
        }
        int[] incoming = new int[size];
        for (var edge : edges) {
            int far = parents[edge.far];
            int near = parents[edge.near];
            if (far != near) {
                nearer.get(far).add(near);
                incoming[near]++;
            }
        }
        var ready = new ArrayList<Integer>();
        for (int index = 0; index < size; index++) {
            if (!groups.get(index).isEmpty() && incoming[index] == 0) {
                ready.add(index);
            }
        }
        List<List<List<Integer>>> result = new ArrayList<>();
        int emitted = 0;
        while (!ready.isEmpty()) {
            List<List<Integer>> layer = new ArrayList<>();
            var next = new ArrayList<Integer>();
            for (int far : ready) {
                var group = groups.get(far);
                layer.add(group);
                emitted += group.size();
                for (int near : nearer.get(far)) {
                    if (--incoming[near] == 0) {
                        next.add(near);
                    }
                }
            }
            result.add(layer);
            ready = next;
        }
        return emitted == size ? result : null;
    }
}
