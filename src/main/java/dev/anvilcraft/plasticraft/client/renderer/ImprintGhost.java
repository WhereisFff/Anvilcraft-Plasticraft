package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker.Patch;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker.Plane;
import dev.anvilcraft.plasticraft.molding.imprint.EntitySticker.Point;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPattern;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintPlacement.Frame;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintTile;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** 有效预览只显示实际覆盖的裁片，放不下时用红色显示完整轮廓。 */
record ImprintGhost(PoseStack.Pose pose, VertexConsumer buffer, Vec3 right, Vec3 down) {
    private static final double BIAS = StickerMesh.BIAS * 2;

    static void blocks(PoseStack.Pose pose, VertexConsumer buffer, Frame frame, ImprintPattern pattern, List<ImprintTile> tiles) {
        double depth = frame.depth() + BIAS;
        Vec3 start = ImprintTile.point(frame.face(), 0, 0, depth);
        var ghost = new ImprintGhost(pose, buffer,
            ImprintTile.point(frame.face(), ImprintTile.SIZE, 0, depth).subtract(start),
            ImprintTile.point(frame.face(), 0, ImprintTile.SIZE, depth).subtract(start));
        if (tiles.isEmpty()) {
            ghost.areas(ImprintTile.point(frame.face(), frame.x(), frame.y(), depth), ImprintTile.rectangles(pattern), false);
            return;
        }
        for (var tile : tiles) {
            // 跨越格界的墙纸在背面格内另有碰撞副本，正面只混合一次。
            if (tile.depth() <= 1) {
                ghost.areas(start.add(Vec3.atLowerCornerOf(tile.pos().subtract(frame.pos()))), tile.areas(), true);
            }
        }
    }

    static void entity(PoseStack.Pose pose, VertexConsumer buffer, Plane plane, Point center, ImprintPattern pattern, List<Patch> patches) {
        var ghost = new ImprintGhost(pose, buffer, plane.right(), plane.down());
        Vec3 origin = plane.normal().scale(plane.depth() + BIAS);
        if (patches.isEmpty()) {
            var corner = plane.point(center.u() - pattern.width() / 32d, center.v() - pattern.height() / 32d);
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
