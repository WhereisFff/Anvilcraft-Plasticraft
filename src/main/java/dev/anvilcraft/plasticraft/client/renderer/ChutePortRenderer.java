package dev.anvilcraft.plasticraft.client.renderer;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.entity.chute.ChuteLayout;
import dev.anvilcraft.plasticraft.entity.collision.PlasticConvexShape;
import dev.anvilcraft.plasticraft.molding.bake.ChutePort;
import dev.anvilcraft.plasticraft.molding.product.ChuteMode;
import dev.anvilcraft.plasticraft.molding.product.MoldedPlasticData;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** 磁化溜槽的箭头贴合管身，切换管口方向时只改变箭头的纹理坐标。 */
public final class ChutePortRenderer {
    private static final ResourceLocation TEXTURE = AnvilcraftPlasticraft.of("textures/entity/chute_ports.png");
    private static final Cache<MoldedPlasticData, Markings> CACHE = CacheBuilder.newBuilder().weakKeys().build();
    private static final double PIXEL = 1 / 16d;
    private static final double LIFT = PIXEL / 64;
    private static final double EPSILON = 1e-7;

    private ChutePortRenderer() {
    }

    public static List<ChuteMode> itemModes(MoldedPlasticData data, List<ChuteMode> saved) {
        return saved.size() == data.chutePorts().size() ? saved : markings(data).defaults;
    }

    public static void render(
        MoldedPlasticData data, List<ChuteMode> modes, PoseStack pose, MultiBufferSource buffers, int light
    ) {
        if (modes.size() != data.chutePorts().size()) {
            return;
        }
        var arrows = markings(data).arrows;
        if (arrows.isEmpty()) {
            return;
        }
        var type = !ClearPlasticRenderTypes.isDeferredPassActive()
            ? RenderType.entityTranslucentCull(TEXTURE) : ClearPlasticRenderTypes.molded(TEXTURE);
        var out = buffers.getBuffer(type);
        for (var arrow : arrows) {
            var mode = modes.get(arrow.index);
            float top = mode == ChuteMode.OVERFLOW ? 2 / 3f : 1 / 3f;
            float bottom = switch (mode) {
                case INPUT -> 0;
                case OUTPUT -> 2 / 3f;
                case OVERFLOW -> 1;
            };
            arrow.vertex(out, pose.last(), arrow.a, 0, top, light);
            arrow.vertex(out, pose.last(), arrow.b, 1, top, light);
            arrow.vertex(out, pose.last(), arrow.c, 1, bottom, light);
            arrow.vertex(out, pose.last(), arrow.d, 0, bottom, light);
        }
    }

    private static Markings markings(MoldedPlasticData data) {
        return CACHE.asMap().computeIfAbsent(data, model -> {
            var ports = model.chutePorts();
            var arrows = new ArrayList<Arrow>();
            var geometry = model.geometry();
            var faces = new ArrayList<PlasticConvexShape.Face>();
            for (var wall : geometry.convexShapes()) {
                faces.addAll(wall.faces());
            }
            for (var sheet : geometry.sheetFaces()) {
                faces.add(sheet);
                faces.add(new PlasticConvexShape.Face(sheet.vertices().reversed(), sheet.normal().scale(-1)));
            }
            for (int index = 0; index < ports.size(); index++) {
                var port = ports.get(index);
                // 凹形开口分成若干矩形，只有最大的截面用于定位，避免同一支管重复绘制。
                var section = port.sections().stream()
                    .max(Comparator.comparingDouble(s -> s.u().cross(s.v()).lengthSqr())).orElseThrow();
                var outward = port.normal();
                double depth = depth(model, port);
                Vec3 axis = section.center().subtract(outward.scale(depth));
                for (var radius : List.of(section.u(), section.v())) {
                    for (int sign : List.of(-1, 1)) {
                        Vec3 normal = radius.scale(sign / radius.length());
                        var arrow = project(faces, index, axis, normal, outward, depth);
                        if (arrow == null || !nearestPort(ports, port, arrow.center())) {
                            continue;
                        }
                        double shift = shaftShift(model, arrow, outward);
                        if (Math.abs(shift) > EPSILON) {
                            arrow = project(faces, index, axis.add(outward.scale(shift)), normal, outward, depth - shift);
                        }
                        if (arrow != null) {
                            arrows.add(arrow);
                        }
                    }
                }
            }
            // 图集每格都是六像素见方。同一模型按最窄处等比缩放，所有支管共用像素尺寸。
            double size = arrows.stream().mapToDouble(Arrow::size).min().orElse(0);
            arrows.replaceAll(arrow -> arrow.resize(size));
            return new Markings(List.copyOf(arrows), ChuteLayout.resolve(ports, new Vec3(0, -1, 0), true, List.of()).modes());
        });
    }

    // 管沿会遮住一段管身，从外壁中点向两端测量可见长度。
    private static double shaftShift(MoldedPlasticData model, Arrow arrow, Vec3 outward) {
        var ports = model.chutePorts();
        if (ports.size() != 2 || ports.getFirst().normal().dot(ports.getLast().normal()) > -1 + EPSILON) {
            return 0;
        }
        var middle = ports.getFirst().center().lerp(ports.getLast().center(), 0.5);
        Vec3 side = middle.add(arrow.normal.scale(arrow.center().subtract(middle).dot(arrow.normal)));
        double half = ports.get(arrow.index).center().subtract(middle).dot(outward);
        var walls = model.geometry().convexShapes();
        return (clearance(walls, side, outward, half) - clearance(walls, side, outward.scale(-1), half)) / 2;
    }

    private static double clearance(List<PlasticConvexShape> walls, Vec3 start, Vec3 direction, double length) {
        Vec3 end = start.add(direction.scale(length));
        for (var wall : walls) {
            var hit = wall.clip(start, end);
            if (hit.isPresent()) {
                length = Math.min(length, start.distanceTo(hit.get()));
            }
        }
        return length;
    }

    // 并排管口共用一个管腔时，端壁只显示离它最近的支路。
    private static boolean nearestPort(List<ChutePort> ports, ChutePort port, Vec3 center) {
        double distance = center.distanceToSqr(port.center());
        Vec3 outward = port.normal();
        for (var other : ports) {
            if (other != port && other.normal().dot(outward) > 1 - EPSILON && center.distanceToSqr(other.center()) < distance) {
                return false;
            }
        }
        return true;
    }

    // 直管两端的箭头在中点拼成一组。分叉管按最近的横向支路或对面管口限定各自的长度。
    private static double depth(MoldedPlasticData model, ChutePort port) {
        var ports = model.chutePorts();
        Vec3 outward = port.normal();
        Vec3 origin = port.center();
        double length = Double.POSITIVE_INFINITY;
        for (var other : ports) {
            if (other == port || other.normal().dot(outward) > 1 - EPSILON) {
                continue;
            }
            double distance = origin.subtract(other.center()).dot(outward);
            if (distance > EPSILON) {
                if (other.normal().dot(outward) < -1 + EPSILON) {
                    length = Math.min(length, distance / 2);
                } else {
                    var section = other.sections().getFirst();
                    double radius = Math.abs(section.u().dot(outward)) + Math.abs(section.v().dot(outward));
                    length = Math.min(length, Math.max(distance / 2, distance - radius));
                }
            }
        }
        if (!Double.isFinite(length)) {
            length = Math.abs(origin.subtract(model.surfaceBounds().getCenter()).dot(outward));
        }
        return ports.size() == 2 ? length - Math.min(3 * PIXEL, length / 2) : length / 2;
    }

    private static @Nullable Arrow project(
        List<PlasticConvexShape.Face> faces, int index, Vec3 axis, Vec3 normal, Vec3 outward, double depth
    ) {
        Vec3 across = normal.cross(outward);
        double nearest = Double.POSITIVE_INFINITY;
        Arrow result = null;
        for (var face : faces) {
            if (face.normal().dot(normal) < 1 - EPSILON) {
                continue;
            }
            double distance = -face.signedDistance(axis);
            if (distance < -EPSILON || distance >= nearest) {
                continue;
            }
            Vec3 center = axis.add(normal.scale(distance));
            double limit = Math.min(3 * PIXEL, depth);
            double width = fit(face, center, across, outward, limit);
            // 拼缝上的中心同时落在两块管壁的边界，向其中一块的内部移开，避免箭头缩成零宽。
            if (width >= -EPSILON && width <= LIFT) {
                Vec3 offset = Vec3.ZERO;
                for (var vertex : face.vertices()) {
                    offset = offset.add(vertex.subtract(center));
                }
                double step = Math.min(offset.length() / face.vertices().size(), Math.min(PIXEL, depth / 3));
                center = center.add(offset.normalize().scale(step));
                width = fit(face, center, across, outward, limit);
            }
            if (width > LIFT) {
                nearest = distance;
                var corner = center.add(normal.scale(LIFT)).subtract(across.scale(width)).add(outward.scale(width));
                result = new Arrow(index, corner, across.scale(2 * width), outward.scale(-2 * width), normal);
            }
        }
        return result;
    }

    // 每条边的内半平面都要容纳整个箭头，斜切面和窄管按相同比例缩小。
    private static double fit(PlasticConvexShape.Face face, Vec3 center, Vec3 across, Vec3 outward, double width) {
        var previous = face.vertices().getLast();
        for (var point : face.vertices()) {
            Vec3 inward = face.normal().cross(point.subtract(previous));
            double span = Math.abs(inward.dot(across)) + Math.abs(inward.dot(outward));
            if (span > EPSILON) {
                width = Math.min(width, center.subtract(previous).dot(inward) / span);
            }
            previous = point;
        }
        return width;
    }

    private record Markings(List<Arrow> arrows, List<ChuteMode> defaults) {
    }

    private record Arrow(int index, Vec3 a, Vec3 b, Vec3 c, Vec3 d, Vec3 normal) {
        private Arrow(int index, Vec3 start, Vec3 u, Vec3 v, Vec3 normal) {
            this(index, start, start.add(u), start.add(u).add(v), start.add(v), normal);
        }

        private Vec3 center() {
            return this.a.lerp(this.c, 0.5);
        }

        private double size() {
            return this.a.distanceTo(this.b);
        }

        private Arrow resize(double size) {
            if (this.size() <= size + EPSILON) {
                return this;
            }
            double scale = size / this.size();
            return new Arrow(this.index, this.center().lerp(this.a, scale),
                this.b.subtract(this.a).scale(scale), this.d.subtract(this.a).scale(scale), this.normal);
        }

        private void vertex(VertexConsumer out, PoseStack.Pose pose, Vec3 point, float u, float v, int light) {
            out.addVertex(pose, (float) point.x, (float) point.y, (float) point.z)
                .setColor(0xFFFFFFFF).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                .setNormal(pose, (float) this.normal.x, (float) this.normal.y, (float) this.normal.z);
        }
    }
}
