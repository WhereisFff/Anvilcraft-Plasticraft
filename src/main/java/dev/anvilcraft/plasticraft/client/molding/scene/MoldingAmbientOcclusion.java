package dev.anvilcraft.plasticraft.client.molding.scene;

import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** 在实际模型面上采样局部半球遮蔽，避免旋转和零厚度模型受体素轮廓限制。 */
final class MoldingAmbientOcclusion {
    private static final int SAMPLES = 12;
    private static final double RADIUS = 6;
    private static final double SURFACE_OFFSET = 0.02;
    private static final Vector3d KEY_LIGHT = new Vector3d(-0.4, 0.85, -0.35).normalize();
    private static final Vector3d[] HEMISPHERE = hemisphere();
    private static final Comparator<Vector3d> VERTEX_ORDER = Comparator.comparingDouble((Vector3d vertex) -> vertex.x)
        .thenComparingDouble(vertex -> vertex.y).thenComparingDouble(vertex -> vertex.z);
    private final Node root;
    private final int maxSteps;
    // 每次构建场景独立持有一组采样向量，同一面所有细分顶点共享法线和采样方向。
    private final Vector3d sampledNormal = new Vector3d(Double.NaN);
    private final Vector3d tangent = new Vector3d();
    private final Vector3d bitangent = new Vector3d();
    private final Vector3d origin = new Vector3d();
    private final Vector3d[] directions = new Vector3d[SAMPLES];
    private double illumination;

    MoldingAmbientOcclusion(List<List<Vector3d>> faces) {
        for (int sample = 0; sample < SAMPLES; sample++) {
            this.directions[sample] = new Vector3d();
        }
        List<Face> occluders = new ArrayList<>(faces.size());
        Set<List<Vector3d>> unique = HashSet.newHashSet(faces.size());
        for (List<Vector3d> face : faces) {
            List<Vector3d> key = new ArrayList<>(face);
            key.sort(VERTEX_ORDER);
            if (!unique.add(key)) {
                continue;
            }
            if (face.size() == 4 && new Vector3d(face.get(0)).add(face.get(2)).sub(face.get(1)).sub(face.get(3)).lengthSquared() < 1e-12) {
                addFace(occluders, face);
            } else {
                for (int i = 2; i < face.size(); i++) {
                    addFace(occluders, List.of(face.getFirst(), face.get(i - 1), face.get(i)));
                }
            }
        }
        this.root = new Node(occluders);
        this.maxSteps = Math.clamp((int) Math.sqrt(4096d / Math.max(1, faces.size())), 1, 8);
    }

    private static void addFace(List<Face> occluders, List<Vector3d> vertices) {
        var face = new Face(vertices);
        if (face.determinant > 1e-12) {
            occluders.add(face);
        }
    }

    int subdivisions(double length) {
        return Math.clamp((int) Math.ceil(length / 4), 1, this.maxSteps);
    }

    int color(int color, Vector3d point, Vector3d normal) {
        if (!this.sampledNormal.equals(normal)) {
            this.prepareDirections(normal);
        }
        double brightness = this.illumination * this.visibility(point);
        int red = (int) Math.round(((color >> 16) & 255) * brightness);
        int green = (int) Math.round(((color >> 8) & 255) * brightness);
        int blue = (int) Math.round((color & 255) * brightness);
        return color & 0xFF000000 | red << 16 | green << 8 | blue;
    }

    private static Vector3d[] hemisphere() {
        Vector3d[] samples = new Vector3d[SAMPLES];
        for (int index = 0; index < SAMPLES; index++) {
            double radius = Math.sqrt((index + 0.5) / SAMPLES);
            double angle = index * Math.PI * (3 - Math.sqrt(5));
            samples[index] = new Vector3d(radius * Math.cos(angle), radius * Math.sin(angle), Math.sqrt(1 - radius * radius));
        }
        return samples;
    }

    private void prepareDirections(Vector3d normal) {
        this.sampledNormal.set(normal);
        // 有方向差异的环境光保留背光面的形状，主光仍按连续法线产生明暗。
        double ambient = 0.46 + 0.12 * normal.y + 0.08 * normal.x + 0.025 * normal.z;
        this.illumination = Math.clamp(ambient + 0.36 * Math.max(0, normal.dot(KEY_LIGHT)), 0, 1);
        if (Math.abs(normal.y) < 0.9) {
            this.tangent.set(0, 1, 0);
        } else {
            this.tangent.set(1, 0, 0);
        }
        this.tangent.cross(normal).normalize();
        this.bitangent.set(normal).cross(this.tangent);
        for (int index = 0; index < SAMPLES; index++) {
            Vector3d sample = HEMISPHERE[index];
            this.directions[index].set(normal).mul(sample.z).fma(sample.x, this.tangent).fma(sample.y, this.bitangent);
        }
    }

    private double visibility(Vector3d point) {
        this.origin.set(point).fma(SURFACE_OFFSET, this.sampledNormal);
        double occlusion = 0;
        for (Vector3d direction : this.directions) {
            double distance = this.root.intersection(this.origin, direction, RADIUS);
            if (distance < RADIUS) {
                double attenuation = 1 - distance / RADIUS;
                occlusion += attenuation * attenuation;
            }
        }
        return 1 - 0.65 * occlusion / SAMPLES;
    }

    private static final class Face {
        private final Vector3d origin;
        private final Vector3d u;
        private final Vector3d v;
        private final Vector3d normal;
        private final Vector3d min = new Vector3d(Double.POSITIVE_INFINITY);
        private final Vector3d max = new Vector3d(Double.NEGATIVE_INFINITY);
        private final double uu;
        private final double uv;
        private final double vv;
        private final double determinant;
        private final boolean triangle;

        private Face(List<Vector3d> vertices) {
            this.origin = new Vector3d(vertices.get(0));
            this.u = new Vector3d(vertices.get(1)).sub(this.origin);
            this.v = new Vector3d(vertices.getLast()).sub(this.origin);
            this.triangle = vertices.size() == 3;
            this.normal = new Vector3d(this.u).cross(this.v);
            this.uu = this.u.lengthSquared();
            this.uv = this.u.dot(this.v);
            this.vv = this.v.lengthSquared();
            this.determinant = this.uu * this.vv - this.uv * this.uv;
            for (Vector3d vertex : vertices) {
                this.min.min(vertex);
                this.max.max(vertex);
            }
        }

        private double intersection(Vector3d rayOrigin, Vector3d direction, double limit) {
            double denominator = this.normal.dot(direction);
            if (Math.abs(denominator) < 1e-10) {
                return limit;
            }
            double dx = this.origin.x - rayOrigin.x;
            double dy = this.origin.y - rayOrigin.y;
            double dz = this.origin.z - rayOrigin.z;
            double distance = (dx * this.normal.x + dy * this.normal.y + dz * this.normal.z) / denominator;
            if (distance <= SURFACE_OFFSET * 0.1 || distance >= limit) {
                return limit;
            }
            dx = direction.x * distance - dx;
            dy = direction.y * distance - dy;
            dz = direction.z * distance - dz;
            double du = dx * this.u.x + dy * this.u.y + dz * this.u.z;
            double dv = dx * this.v.x + dy * this.v.y + dz * this.v.z;
            double u = (du * this.vv - dv * this.uv) / this.determinant;
            double v = (dv * this.uu - du * this.uv) / this.determinant;
            return u >= -1e-6 && u <= 1 + 1e-6 && v >= -1e-6 && v <= 1 + 1e-6
                && (!this.triangle || u + v <= 1 + 1e-6) ? distance : limit;
        }
    }

    private static final class Node {
        private final Vector3d min = new Vector3d(Double.POSITIVE_INFINITY);
        private final Vector3d max = new Vector3d(Double.NEGATIVE_INFINITY);
        private static final Face[] NO_FACES = new Face[0];
        private static final Node[] NO_CHILDREN = new Node[0];
        private final Face[] faces;
        private final Node[] children;

        private Node(List<Face> faces) {
            for (Face face : faces) {
                this.min.min(face.min);
                this.max.max(face.max);
            }
            if (faces.size() <= 8) {
                this.faces = faces.toArray(Face[]::new);
                this.children = NO_CHILDREN;
            } else {
                Vector3d size = new Vector3d(this.max).sub(this.min);
                int axis = size.x >= size.y && size.x >= size.z ? 0 : size.y >= size.z ? 1 : 2;
                faces.sort(Comparator.comparingDouble(face -> face.min.get(axis) + face.max.get(axis)));
                int middle = faces.size() / 2;
                this.faces = NO_FACES;
                this.children = new Node[]{new Node(faces.subList(0, middle)), new Node(faces.subList(middle, faces.size()))};
            }
        }

        private double intersection(Vector3d origin, Vector3d direction, double limit) {
            double near = 0;
            double far = limit;
            for (int axis = 0; axis < 3; axis++) {
                double component = direction.get(axis);
                double position = origin.get(axis);
                if (Math.abs(component) < 1e-10) {
                    if (position < this.min.get(axis) || position > this.max.get(axis)) {
                        return limit;
                    }
                } else {
                    double first = (this.min.get(axis) - position) / component;
                    double second = (this.max.get(axis) - position) / component;
                    near = Math.max(near, Math.min(first, second));
                    far = Math.min(far, Math.max(first, second));
                    if (near > far) {
                        return limit;
                    }
                }
            }
            if (near >= limit) {
                return limit;
            }
            double closest = limit;
            for (Face face : this.faces) {
                closest = face.intersection(origin, direction, closest);
            }
            for (Node child : this.children) {
                closest = child.intersection(origin, direction, closest);
            }
            return closest;
        }
    }
}
