package dev.anvilcraft.plasticraft.molding.product;

import dev.anvilcraft.plasticraft.api.texture.PlasticSurface;
import dev.anvilcraft.plasticraft.api.texture.PlasticTextureGenerator;
import dev.anvilcraft.plasticraft.api.texture.PlasticTextureInput;
import dev.anvilcraft.plasticraft.api.texture.PlasticTextureLayout;
import dev.anvilcraft.plasticraft.molding.bake.MoldingConvexFace;
import dev.anvilcraft.plasticraft.molding.bake.MoldingQuad;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;

import java.util.ArrayList;
import java.util.List;

/** 把制造网格表面转换为公共程序化贴图 API 的输入。 */
public final class MoldedPlasticSurfaceAdapter {
    public static final int MAX_SURFACES = 16_384;
    private static final double EPSILON = 1e-7;

    private MoldedPlasticSurfaceAdapter() {
    }

    public static List<PlasticSurface> adapt(List<MoldingQuad> quads) {
        return adaptWithLayout(quads).surfaces();
    }

    public static AdaptedSurfaces adaptWithLayout(List<MoldingQuad> quads) {
        if (quads.isEmpty() || quads.size() > MAX_SURFACES) {
            throw new IllegalArgumentException("Invalid manufactured surface count: " + quads.size());
        }
        List<PlasticSurface> surfaces = new ArrayList<>(quads.size());
        for (int index = 0; index < quads.size();) {
            MoldingQuad quad = quads.get(index);
            String id = "surface_" + index;
            MoldingVec3 u = quad.second().subtract(quad.first());
            MoldingVec3 v = quad.third().subtract(quad.second());
            double width = Math.sqrt(u.lengthSquared());
            double height = Math.sqrt(v.lengthSquared());
            if (Math.abs(u.dot(v)) <= EPSILON * width * height
                && quad.fourth().subtract(quad.first()).subtract(v).lengthSquared() <= EPSILON * EPSILON) {
                int right = rightEdge(u.scale(1 / width), v.scale(1 / height), quad.normal());
                var ring = List.of(point(quad.first()), point(quad.second()), point(quad.third()), point(quad.fourth()));
                // 原版从左上角沿左边向下绕行，向右的边从左下角开始。
                var corners = List.of(ring.get((right + 3) % 4), ring.get(right), ring.get((right + 1) % 4), ring.get((right + 2) % 4));
                boolean swap = right % 2 != 0;
                surfaces.add(new PlasticSurface(id, corners, point(quad.normal()),
                    pixels(swap ? height : width), pixels(swap ? width : height), quad.doubleSided(), 0, 0));
                index++;
                continue;
            }
            List<MoldingVec3> polygon = new ArrayList<>(List.of(quad.first(), quad.second(), quad.third()));
            index++;
            if (isTriangle(quad)) {
                // 烘焙器按同一顶点依次展开裁切多边形。只拼回这种连续三角扇，独立部件保留各自边框。
                while (index < quads.size() && polygon.size() < MoldingConvexFace.MAX_VERTICES) {
                    MoldingQuad next = quads.get(index);
                    if (next.doubleSided() != quad.doubleSided() || !next.normal().equals(quad.normal())
                        || !next.first().equals(quad.first()) || !next.second().equals(polygon.getLast())
                        || polygon.contains(next.third()) || !isTriangle(next)) {
                        break;
                    }
                    polygon.add(next.third());
                    index++;
                }
                // 四边形在烘焙时始终直接输出。只有两个三角形时，共边的两片必然属于不同表面。
                if (polygon.size() == 4) {
                    polygon.removeLast();
                    index--;
                }
            } else {
                polygon.add(quad.fourth());
            }
            surfaces.add(project(id, polygon, quad));
        }
        List<PlasticSurface> result = List.copyOf(surfaces);
        return new AdaptedSurfaces(result, PlasticTextureGenerator.layout(result));
    }

    private static boolean isTriangle(MoldingQuad quad) {
        return quad.fourth().equals(quad.first().add(quad.third()).scale(0.5));
    }

    private static int rightEdge(MoldingVec3 u, MoldingVec3 v, MoldingVec3 normal) {
        // 以模型局部的右方为准，整件制品翻转、旋转或切换为物品时纹理跟随模型。
        MoldingVec3 right = Math.abs(normal.y()) > 1 - EPSILON
            ? new MoldingVec3(1, 0, 0) : new MoldingVec3(normal.z(), 0, -normal.x());
        double alongU = u.dot(right);
        double alongV = v.dot(right);
        double difference = Math.abs(alongU) - Math.abs(alongV);
        if (Math.abs(difference) <= EPSILON) {
            // 两边同为 45° 时选择朝右上方的边，避免起始顶点变化使整张图旋转。
            var up = normal.cross(right);
            difference = Math.signum(alongU) * u.dot(up) - Math.signum(alongV) * v.dot(up);
        }
        if (difference > 0) {
            return alongU >= 0 ? 0 : 2;
        }
        return alongV >= 0 ? 1 : 3;
    }

    private static PlasticSurface project(String id, List<MoldingVec3> polygon, MoldingQuad face) {
        // 水平裁切可能只留下极短的第一条边。沿最长边建立正交基，避免梯形两端拉伸比例不同。
        MoldingVec3 axis = MoldingVec3.ZERO;
        MoldingVec3 previous = polygon.getLast();
        for (MoldingVec3 vertex : polygon) {
            MoldingVec3 edge = vertex.subtract(previous);
            if (edge.lengthSquared() > axis.lengthSquared()) {
                axis = edge;
            }
            previous = vertex;
        }
        MoldingVec3 tangent = axis.scale(1 / Math.sqrt(axis.lengthSquared()));
        MoldingVec3 bitangent = face.normal().cross(tangent);
        MoldingVec3 right = switch (rightEdge(tangent, bitangent, face.normal())) {
            case 0 -> tangent;
            case 1 -> bitangent;
            case 2 -> tangent.scale(-1);
            default -> bitangent.scale(-1);
        };
        MoldingVec3 down = right.cross(face.normal());
        double minU = Double.POSITIVE_INFINITY;
        double minV = Double.POSITIVE_INFINITY;
        double maxU = Double.NEGATIVE_INFINITY;
        double maxV = Double.NEGATIVE_INFINITY;
        for (MoldingVec3 vertex : polygon) {
            double u = vertex.dot(right);
            double v = vertex.dot(down);
            minU = Math.min(minU, u);
            minV = Math.min(minV, v);
            maxU = Math.max(maxU, u);
            maxV = Math.max(maxV, v);
        }
        double width = maxU - minU;
        double height = maxV - minV;
        List<PlasticSurface.Point> vertices = new ArrayList<>(polygon.size());
        List<PlasticSurface.Uv> outline = new ArrayList<>(polygon.size());
        for (MoldingVec3 vertex : polygon) {
            vertices.add(point(vertex));
            outline.add(new PlasticSurface.Uv((vertex.dot(right) - minU) / width, (vertex.dot(down) - minV) / height));
        }
        return new PlasticSurface(id, vertices, point(face.normal()), pixels(width), pixels(height), face.doubleSided(), 0, 0, outline);
    }

    private static int pixels(double length) {
        // 与烘焙器的顶点容差一致，旋转后的整数边长不应多占一列纹素。
        return Math.max(1, (int) Math.ceil(length - EPSILON));
    }

    private static PlasticSurface.Point point(MoldingVec3 value) {
        return new PlasticSurface.Point(value.x(), value.y(), value.z());
    }

    /** 让制品和附属部件共用一份不可变的表面、图集布局与缓存标识。 */
    public record AdaptedSurfaces(List<PlasticSurface> surfaces, PlasticTextureLayout textureLayout, String shapeHash) {
        public AdaptedSurfaces(List<PlasticSurface> surfaces, PlasticTextureLayout textureLayout) {
            this(surfaces, textureLayout, PlasticTextureInput.computeShapeHash(surfaces));
        }

        public AdaptedSurfaces {
            surfaces = List.copyOf(surfaces);
        }
    }
}
