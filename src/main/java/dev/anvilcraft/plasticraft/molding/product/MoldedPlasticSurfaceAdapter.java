package dev.anvilcraft.plasticraft.molding.product;

import dev.anvilcraft.plasticraft.api.texture.PlasticSurface;
import dev.anvilcraft.plasticraft.api.texture.PlasticTextureGenerator;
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
            if (Math.abs(u.dot(v)) <= EPSILON * Math.sqrt(u.lengthSquared() * v.lengthSquared())
                && quad.fourth().subtract(quad.first()).subtract(v).lengthSquared() <= EPSILON * EPSILON) {
                surfaces.add(new PlasticSurface(id,
                    List.of(point(quad.first()), point(quad.second()), point(quad.third()), point(quad.fourth())),
                    point(quad.normal()), pixels(Math.sqrt(u.lengthSquared())), pixels(Math.sqrt(v.lengthSquared())),
                    quad.doubleSided(), 0, 0));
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
        MoldingVec3 right = axis.scale(1 / Math.sqrt(axis.lengthSquared()));
        MoldingVec3 down = face.normal().cross(right);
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

    public record AdaptedSurfaces(List<PlasticSurface> surfaces, PlasticTextureLayout textureLayout) {
        public AdaptedSurfaces {
            surfaces = List.copyOf(surfaces);
        }
    }
}
