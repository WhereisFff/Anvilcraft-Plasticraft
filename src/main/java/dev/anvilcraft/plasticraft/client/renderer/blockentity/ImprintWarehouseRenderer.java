package dev.anvilcraft.plasticraft.client.renderer.blockentity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.block.PlasticMoldingChamberBlock;
import dev.anvilcraft.plasticraft.block.PlasticMoldingChamberStructure;
import dev.anvilcraft.plasticraft.block.entity.PlasticMoldingChamberBlockEntity;
import dev.anvilcraft.plasticraft.client.renderer.PlasticBlockModel;
import dev.anvilcraft.plasticraft.client.renderer.PlasticRenderGeometry;
import dev.anvilcraft.plasticraft.molding.imprint.ImprintCycle;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.client.event.ModelEvent;

import java.util.ArrayList;
import java.util.List;

/** 压印舱在同一局部坐标系内移动龙门、滚筒和印头，按滚筒接触线显示已完成的像素行。 */
public final class ImprintWarehouseRenderer {
    private static final PlasticBlockModel FRAME = model("imprint_warehouse");
    private static final PlasticBlockModel GANTRY = model("imprint_warehouse_gantry");
    private static final PlasticBlockModel RAM = model("imprint_warehouse_ram");
    private static final PlasticBlockModel ROLLER = model("imprint_warehouse_roller");
    private static final PlasticBlockModel HEAD = model("imprint_warehouse_head");
    private static final PlasticBlockModel BEAM = model("imprint_warehouse_beam");
    private static final Identifier INK_TEXTURE = AnvilcraftPlasticraft.of("textures/block/imprint_pixel.png");
    // 固定纹理偏移后，该管线只用环境光照调节画布颜色，保留每个像素的透明度。
    private static final RenderType INK = RenderTypes.breezeWind(INK_TEXTURE, 0, 0);
    private static final RenderType GLOW = RenderTypes.beaconBeam(INK_TEXTURE, true);

    private static final float UNIT = 1f / 16;
    private static final float CENTER = 8;
    private static final float SHEET_NEAR = -10;
    private static final float SHEET_FAR = SHEET_NEAR + ImprintCycle.SHEET_SIZE;
    private static final float SHEET_Y = -11.90f;
    private static final float AXLE_Y = -8.9f;
    private static final float RADIUS = 2.6f;
    private static final double ROLLER_CORNER_RADIUS = 1.835 * Math.sqrt(2);
    private static final float HOME_Z = 23;

    private ImprintWarehouseRenderer() {
    }

    private static PlasticBlockModel model(String path) {
        return new PlasticBlockModel(AnvilcraftPlasticraft.of("block/" + path));
    }

    public static void registerModels(ModelEvent.RegisterStandalone event) {
        for (var model : List.of(FRAME, GANTRY, RAM, ROLLER, HEAD, BEAM)) {
            model.register(event);
        }
    }

    static void render(PlasticMoldingChamberBlockEntity chamber, float partialTick, PoseStack pose,
                       PlasticRenderGeometry geometry, int light) {
        var level = chamber.getLevel();
        if (level == null) {
            return;
        }
        var front = chamber.getBlockState().getValue(PlasticMoldingChamberBlock.FACING);
        var origin = PlasticMoldingChamberRenderer.PRINTER_MODEL_ORIGIN;
        var offset = PlasticMoldingChamberStructure.worldAlignedProjectionOffset(
            front, origin.x(), origin.y(), origin.z()
        );
        var cycle = chamber.imprintCycle();
        var motion = new Motion(cycle == null ? 0 : cycle.scaledTick(level.getGameTime(), partialTick));

        pose.pushPose();
        pose.translate(offset.x, offset.y, offset.z);
        pose.mulPose(MachineModelTransforms.facing(front));
        part(FRAME, pose, geometry, RenderTypes.entityCutoutCull(TextureAtlas.LOCATION_BLOCKS), light);
        machinery(motion, pose, geometry, light);
        if (cycle != null && motion.scan > 0) {
            sheet(cycle, motion, pose, geometry, light);
        }
        pose.popPose();
    }

    private static void machinery(Motion motion, PoseStack pose, PlasticRenderGeometry geometry, int light) {
        float feedZ = Mth.lerp(motion.feed, HOME_Z, motion.scanEdge());
        float z = Mth.lerp(motion.retract, feedZ, HOME_Z);
        var solid = RenderTypes.entityCutoutCull(TextureAtlas.LOCATION_BLOCKS);
        pose.pushPose();
        pose.translate(0, 0, (z - CENTER) * UNIT);
        part(GANTRY, pose, geometry, solid, light);
        pose.pushPose();
        pose.translate(15 * Math.sin(8 * Math.PI * motion.scan) * UNIT, 0, 0);
        part(HEAD, pose, geometry, solid, light);
        pose.popPose();
        if (motion.scanning) {
            part(BEAM, pose, geometry, RenderTypes.entityTranslucentCull(TextureAtlas.LOCATION_BLOCKS), LightCoordsUtil.FULL_BRIGHT);
        }
        float scanAngle = ImprintCycle.SHEET_SIZE / RADIUS;
        // 回程时把轴角调回最近的整圈，让滚筒纹理平滑衔接空闲状态。
        float angle = scanAngle * motion.scan - (float) Math.IEEEremainder(scanAngle, 2 * Math.PI) * motion.retract;
        // 两根方柱错开 45°，最靠近正下方的顶点决定滚筒与纸面接触时的轴高。
        double cornerAngle = Math.IEEEremainder(angle, Math.PI / 4);
        double contactOffset = SHEET_Y - AXLE_Y + ROLLER_CORNER_RADIUS * Math.cos(cornerAngle);
        pose.translate(0, (contactOffset + 3.5f * (1 - motion.feed + motion.retract)) * UNIT, 0);
        part(RAM, pose, geometry, solid, light);
        pose.translate(0, AXLE_Y * UNIT, CENTER * UNIT);
        pose.rotate(Axis.XP.rotation(angle));
        pose.translate(0, -AXLE_Y * UNIT, -CENTER * UNIT);
        part(ROLLER, pose, geometry, solid, light);
        pose.popPose();
    }

    private static void part(PlasticBlockModel model, PoseStack pose, PlasticRenderGeometry geometry,
                             RenderType layer, int light) {
        List<BlockStateModelPart> parts = new ArrayList<>();
        model.baked().collectParts(RandomSource.create(42), parts);
        geometry.nested(pose, (parent, collector, camera) -> collector.submitBlockModel(
            parent, layer, parts, BlockModelRenderState.EMPTY_TINTS, light, OverlayTexture.NO_OVERLAY, 0
        ));
    }

    private static void sheet(ImprintCycle cycle, Motion motion, PoseStack pose, PlasticRenderGeometry geometry, int light) {
        float flash = motion.flash;
        float whiten = ImprintCycle.smoothstep(flash, 0, 0.52f);
        float alpha = 1 - ImprintCycle.smoothstep(flash, 0.38f, 0.96f);
        int fullBright = LightCoordsUtil.FULL_BRIGHT;
        int inkLight = LightCoordsUtil.smoothPack(
            Math.round(Mth.lerp(whiten, LightCoordsUtil.smoothBlock(light), LightCoordsUtil.smoothBlock(fullBright))),
            Math.round(Mth.lerp(whiten, LightCoordsUtil.smoothSky(light), LightCoordsUtil.smoothSky(fullBright)))
        );
        pose.pushPose();
        pose.scale(UNIT, UNIT, UNIT);
        pose.translate(0, SHEET_Y, 0);
        geometry.nested(pose, (parent, collector, camera) -> {
            if (alpha > 0) {
                collector.submitCustomGeometry(parent, INK, (sheetPose, out) ->
                    drawRows(cycle, motion.scanEdge(), whiten, alpha, inkLight, sheetPose, out));
            }
            if (flash > 0 && flash < 1) {
                float glow = (float) Math.sin(Math.PI * Math.pow(flash, 0.72));
                float height = Mth.lerp(flash, 6, 15);
                // 底面辉光先于墨迹混合，竖向光幕最后叠加，避免半透明像素遮断辉光。
                collector.order(-1).submitCustomGeometry(parent, GLOW, (sheetPose, out) ->
                    floorGlow(cycle, sheetPose, out, ARGB.color(0.42f * glow, 0xB84DFF)));
                collector.order(1).submitCustomGeometry(parent, GLOW, (sheetPose, out) ->
                    outlineGlow(cycle, sheetPose, out, height, ARGB.color(0.50f * glow, 0xAE3CFF)));
            }
        });
        pose.popPose();
    }

    private static float canvasEdge(int coordinate) {
        return SHEET_FAR - coordinate * ImprintCycle.PLATEN_PIXEL;
    }

    private static void drawRows(ImprintCycle cycle, float scanEdge, float whiten, float alpha, int light,
                                 PoseStack.Pose pose, VertexConsumer out) {
        var pattern = cycle.cropped();
        // 面向机器俯视时，画布左上角位于模型的 +X、+Z 角。滚筒从最后一行进入画布。
        for (int y = pattern.height() - 1; y >= 0; y--) {
            float far = canvasEdge(cycle.originY() + y);
            float near = far - ImprintCycle.PLATEN_PIXEL;
            if (near >= scanEdge) {
                break;
            }
            far = Math.min(far, scanEdge);
            for (int x = 0; x < pattern.width();) {
                int start = x++;
                int color = pattern.argb(start, y);
                while (x < pattern.width() && pattern.argb(x, y) == color) {
                    x++;
                }
                int opacity = Math.round(ARGB.alpha(color) * alpha);
                if (opacity > 0) {
                    int ink = ARGB.color(opacity, ARGB.srgbLerp(whiten, color, 0xFFFFFFFF));
                    float left = canvasEdge(cycle.originX() + start);
                    float right = canvasEdge(cycle.originX() + x);
                    vertex(out, pose, right, 0, near, ink, light);
                    vertex(out, pose, right, 0, far, ink, light);
                    vertex(out, pose, left, 0, far, ink, light);
                    vertex(out, pose, left, 0, near, ink, light);
                }
            }
        }
    }

    private static void floorGlow(ImprintCycle cycle, PoseStack.Pose pose, VertexConsumer out, int color) {
        var pattern = cycle.cropped();
        int light = LightCoordsUtil.FULL_BRIGHT;
        for (int y = 0; y < pattern.height(); y++) {
            float far = canvasEdge(cycle.originY() + y);
            float near = far - ImprintCycle.PLATEN_PIXEL;
            for (int x = 0; x < pattern.width();) {
                int start = x++;
                if (pattern.argb(start, y) == 0) {
                    continue;
                }
                while (x < pattern.width() && pattern.argb(x, y) != 0) {
                    x++;
                }
                float left = canvasEdge(cycle.originX() + start);
                float right = canvasEdge(cycle.originX() + x);
                vertex(out, pose, right, -0.04f, near, color, light);
                vertex(out, pose, right, -0.04f, far, color, light);
                vertex(out, pose, left, -0.04f, far, color, light);
                vertex(out, pose, left, -0.04f, near, color, light);
            }
        }
    }

    private static void outlineGlow(ImprintCycle cycle, PoseStack.Pose pose, VertexConsumer out, float height, int color) {
        var pattern = cycle.cropped();
        for (int y = 0; y < pattern.height(); y++) {
            float far = canvasEdge(cycle.originY() + y);
            float near = far - ImprintCycle.PLATEN_PIXEL;
            for (int x = 0; x < pattern.width(); x++) {
                if (pattern.argb(x, y) == 0) {
                    continue;
                }
                float left = canvasEdge(cycle.originX() + x);
                float right = left - ImprintCycle.PLATEN_PIXEL;
                if (y == 0 || pattern.argb(x, y - 1) == 0) {
                    curtain(out, pose, left, far, right, far, height, color);
                }
                if (y + 1 == pattern.height() || pattern.argb(x, y + 1) == 0) {
                    curtain(out, pose, right, near, left, near, height, color);
                }
                if (x == 0 || pattern.argb(x - 1, y) == 0) {
                    curtain(out, pose, left, near, left, far, height, color);
                }
                if (x + 1 == pattern.width() || pattern.argb(x + 1, y) == 0) {
                    curtain(out, pose, right, far, right, near, height, color);
                }
            }
        }
    }

    private static void curtain(VertexConsumer out, PoseStack.Pose pose, float x1, float z1,
                                float x2, float z2, float height, int color) {
        int clear = ARGB.color(0, color);
        int light = LightCoordsUtil.FULL_BRIGHT;
        vertex(out, pose, x1, 0, z1, color, light);
        vertex(out, pose, x2, 0, z2, color, light);
        vertex(out, pose, x2, height, z2, clear, light);
        vertex(out, pose, x1, height, z1, clear, light);
        vertex(out, pose, x1, height, z1, clear, light);
        vertex(out, pose, x2, height, z2, clear, light);
        vertex(out, pose, x2, 0, z2, color, light);
        vertex(out, pose, x1, 0, z1, color, light);
    }

    private static void vertex(VertexConsumer out, PoseStack.Pose pose, float x, float y, float z, int color, int light) {
        out.addVertex(pose, x, y, z).setColor(color).setUv(0.5f, 0.5f).setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(light).setNormal(pose, 0, 1, 0);
    }

    private record Motion(float feed, float scan, float retract, float flash, boolean scanning) {
        private Motion(float tick) {
            this(ImprintCycle.smoothstep(tick, 0, ImprintCycle.FEED_END), ImprintCycle.scanProgress(tick),
                ImprintCycle.smoothstep(tick, ImprintCycle.SCAN_END, ImprintCycle.LIFT_END),
                Math.clamp((tick - ImprintCycle.LIFT_END) / (ImprintCycle.DURATION - ImprintCycle.LIFT_END), 0, 1),
                ImprintCycle.scanning(tick));
        }

        private float scanEdge() {
            return Mth.lerp(this.scan, SHEET_NEAR, SHEET_FAR);
        }
    }
}
