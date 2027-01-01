package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker.Patch;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker.Plane;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker.Point;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPlacement.Frame;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPlacement.Preview;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPlacement.Print;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintTile;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** 有效预览只显示实际覆盖的裁片，放不下时用红色显示完整轮廓。 */
record ImprintGhost(PoseStack.Pose pose, VertexConsumer buffer, Vec3 right, Vec3 down) {
    private static final double BIAS = StickerMesh.BIAS * 2;

    record Placed(PlasticRenderGeometry mesh, Matrix4f transform) {
    }

    /** 固定中心滚动时只更新整张贴纸的变换，缺格或受遮挡时改用已经旋转的裁片。 */
    record Blocks(Frame frame, Print print, Preview preview, PlasticRenderGeometry mesh, Matrix4f rotation) {
        static Blocks build(@Nullable Blocks previous, Frame frame, Print print, Preview preview) {
            boolean whole = preview.pieces().isEmpty();
            PlasticRenderGeometry mesh;
            if (previous != null && previous.frame.equals(frame) && previous.print.pattern().equals(print.pattern())
                && (whole || previous.print.angle() == print.angle()) && previous.preview.equals(preview)) {
                mesh = previous.mesh;
            } else {
                mesh = new PlasticRenderGeometry();
                blocks(new PoseStack().last(), mesh.getBuffer(RenderTypes.debugQuads()), frame, print, preview);
            }
            var rotation = new Matrix4f();
            if (whole && print.angle() != 0) {
                var face = frame.face();
                var center = ImprintTile.point(face, frame.x() + print.pattern().width() / 2d,
                    frame.y() + print.pattern().height() / 2d, frame.depth()).toVector3f();
                rotation.translate(center).rotate((float) -Math.toRadians(print.angle()), face.getStepX(), face.getStepY(), face.getStepZ())
                    .translate(-center.x, -center.y, -center.z);
            }
            return new Blocks(frame, print, preview, mesh, rotation);
        }

        Placed at(Vec3 camera) {
            var offset = Vec3.atLowerCornerOf(this.frame.pos()).subtract(camera);
            return new Placed(this.mesh, new Matrix4f(this.rotation).translateLocal((float) offset.x, (float) offset.y, (float) offset.z));
        }
    }

    static void blocks(PoseStack.Pose pose, VertexConsumer buffer, Frame frame, Print print, Preview preview) {
        double depth = frame.depth() + BIAS;
        Vec3 start = ImprintTile.point(frame.face(), 0, 0, depth);
        var ghost = new ImprintGhost(pose, buffer,
            ImprintTile.point(frame.face(), ImprintTile.SIZE, 0, depth).subtract(start),
            ImprintTile.point(frame.face(), 0, ImprintTile.SIZE, depth).subtract(start));
        if (preview.pieces().isEmpty()) {
            ghost.areas(ImprintTile.point(frame.face(), frame.x(), frame.y(), depth), ImprintTile.rectangles(print.pattern()),
                preview.valid());
            return;
        }
        preview.pieces().forEach((pos, areas) ->
            ghost.areas(start.add(Vec3.atLowerCornerOf(pos.subtract(frame.pos()))), areas, true));
    }

    static void entity(PoseStack.Pose pose, VertexConsumer buffer, Plane plane, Point center, Print print, List<Patch> patches) {
        var oriented = plane.oriented(print.angle());
        var ghost = new ImprintGhost(pose, buffer, oriented.right(), oriented.down());
        Vec3 origin = plane.normal().scale(plane.depth() + BIAS);
        if (patches.isEmpty()) {
            var pattern = print.pattern();
            var point = oriented.project(plane.point(center.u(), center.v()));
            var corner = oriented.point(point.u() - pattern.width() / 32d, point.v() - pattern.height() / 32d);
            ghost.areas(corner.add(plane.normal().scale(BIAS)), ImprintTile.rectangles(pattern), false);
            return;
        }
        for (var patch : patches) {
            var vertices = patch.vertices();
            int color = tint(patch.color(), true);
            // 裁片在向下的 V 轴上按正面积排列，反向提交以朝向玩家，三角形补齐为退化四边形。
            for (int i = 0; i < 4; i++) {
                Point point = vertices.get(i == 0 ? 0 : Math.max(1, vertices.size() - i));
                ghost.vertex(origin, point.u(), point.v(), color);
            }
        }
    }

    private void areas(Vec3 origin, List<ImprintTile.Area> areas, boolean valid) {
        for (var area : areas) {
            int color = tint(area.color(), valid);
            if (!area.polygon().isEmpty()) {
                area.forEachQuad((a, b, c, d) -> {
                    this.vertex(origin, a.u() / ImprintTile.SIZE, a.v() / ImprintTile.SIZE, color);
                    this.vertex(origin, b.u() / ImprintTile.SIZE, b.v() / ImprintTile.SIZE, color);
                    this.vertex(origin, c.u() / ImprintTile.SIZE, c.v() / ImprintTile.SIZE, color);
                    this.vertex(origin, d.u() / ImprintTile.SIZE, d.v() / ImprintTile.SIZE, color);
                });
                continue;
            }
            vertex(origin, area.x() / ImprintTile.SIZE, area.y() / ImprintTile.SIZE, color);
            vertex(origin, area.x() / ImprintTile.SIZE, area.endY() / ImprintTile.SIZE, color);
            vertex(origin, area.endX() / ImprintTile.SIZE, area.endY() / ImprintTile.SIZE, color);
            vertex(origin, area.endX() / ImprintTile.SIZE, area.y() / ImprintTile.SIZE, color);
        }
    }

    private static int tint(int color, boolean valid) {
        return ((color >>> 24) + 1) / 2 << 24 | (valid ? color & 0xFFFFFF : 0xFF544B);
    }

    private void vertex(Vec3 origin, double u, double v, int color) {
        buffer.addVertex(pose, (float) (origin.x + right.x * u + down.x * v),
            (float) (origin.y + right.y * u + down.y * v), (float) (origin.z + right.z * u + down.z * v)).setColor(color);
    }
}
