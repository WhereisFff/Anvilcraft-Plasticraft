package dev.anvilcraft.plasticraft.api.texture;

import java.util.List;
import java.util.Objects;

/**
 * 任意塑料制品的一张外露表面。
 *
 * <p>顶点和法线都位于模型局部空间，物品、方块和实体可以共用同一份面内投影。</p>
 *
 * @param id                    表面在形状内的稳定 ID
 * @param vertices              按环绕顺序排列的至少三个局部顶点
 * @param normal                指向表面外侧的局部单位法线
 * @param pixelWidth            按稳定纹素密度展开后的宽度
 * @param pixelHeight           按稳定纹素密度展开后的高度
 * @param doubleSided           零厚度 cube 的表面是否需要双面渲染
 * @param grooveShade           凹槽造成的离散变暗级数
 * @param ambientOcclusionShade 邻近遮蔽造成的离散变暗级数
 * @param outline               按顶点顺序投影到单位矩形的凸裁切轮廓，完整矩形留空
 */
public record PlasticSurface(
    String id,
    List<Point> vertices,
    Point normal,
    int pixelWidth,
    int pixelHeight,
    boolean doubleSided,
    int grooveShade,
    int ambientOcclusionShade,
    List<Uv> outline
) {
    public PlasticSurface(
        String id,
        List<Point> vertices,
        Point normal,
        int pixelWidth,
        int pixelHeight,
        boolean doubleSided,
        int grooveShade,
        int ambientOcclusionShade
    ) {
        this(id, vertices, normal, pixelWidth, pixelHeight, doubleSided, grooveShade, ambientOcclusionShade, List.of());
    }

    public PlasticSurface {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Plastic surface id must not be blank");
        }
        vertices = List.copyOf(Objects.requireNonNull(vertices, "vertices"));
        if (vertices.size() < 3 || vertices.stream().distinct().count() != vertices.size()) {
            throw new IllegalArgumentException(
                "Plastic surface " + id + " must contain at least three distinct vertices"
            );
        }
        Objects.requireNonNull(normal, "normal");
        if (!normal.isUnitVector()) {
            throw new IllegalArgumentException("Plastic surface " + id + " must use a finite unit normal");
        }
        if (pixelWidth <= 0 || pixelHeight <= 0) {
            throw new IllegalArgumentException("Plastic surface " + id + " must have a positive texture size");
        }
        if (grooveShade < 0 || grooveShade > 15
            || ambientOcclusionShade < 0 || ambientOcclusionShade > 15) {
            throw new IllegalArgumentException("Plastic surface shade modifiers must be between 0 and 15");
        }
        outline = List.copyOf(outline);
        if (!outline.isEmpty()) {
            if (outline.size() != vertices.size() || outline.stream().distinct().count() != outline.size()) {
                throw new IllegalArgumentException("Plastic surface " + id + " requires one distinct UV per vertex");
            }
            if (winding(outline) == 0) {
                throw new IllegalArgumentException("Plastic surface " + id + " has a degenerate UV outline");
            }
        }
    }

    static double winding(List<Uv> outline) {
        double area = 0;
        var previous = outline.getLast();
        for (var point : outline) {
            area += previous.u() * point.v() - previous.v() * point.u();
            previous = point;
        }
        return area;
    }

    /** 裁切轮廓和网格使用同一组局部坐标，图集重排时无需重新投影。 */
    public record Uv(double u, double v) {
        public Uv {
            if (!Double.isFinite(u) || !Double.isFinite(v) || u < 0 || u > 1 || v < 0 || v > 1) {
                throw new IllegalArgumentException("Plastic surface UV must lie within the unit square");
            }
            u = u == 0 ? 0 : u;
            v = v == 0 ? 0 : v;
        }
    }

    /** 表面顶点和法线共用的双精度局部坐标，不丢失非网格旋转烘焙后的方向。 */
    public record Point(double x, double y, double z) {
        private static final double UNIT_EPSILON = 1.0E-6D;

        public Point {
            if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
                throw new IllegalArgumentException("Plastic surface coordinates must be finite");
            }
            // 规范化正负零，避免几何等价输入得到不同记录值和形状哈希。
            x = x == 0.0D ? 0.0D : x;
            y = y == 0.0D ? 0.0D : y;
            z = z == 0.0D ? 0.0D : z;
        }

        private boolean isUnitVector() {
            double lengthSquared = this.x * this.x + this.y * this.y + this.z * this.z;
            return Math.abs(lengthSquared - 1.0D) <= UNIT_EPSILON;
        }
    }
}
