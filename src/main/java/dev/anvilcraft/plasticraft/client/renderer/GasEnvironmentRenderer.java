package dev.anvilcraft.plasticraft.client.renderer;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.anvilcraft.plasticraft.AnvilcraftPlasticraft;
import dev.anvilcraft.plasticraft.network.GasEnvironmentPacket;
import dev.anvilcraft.plasticraft.recipe.GasEnvironment;
import dev.anvilcraft.plasticraft.recipe.GasEnvironment.Volume;
import dev.dubhe.anvilcraft.integration.iris.IrisState;
import it.unimi.dsi.fastutil.HashCommon;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.EntityRenderPipelineVariant;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** 按相机视角绘制合并后的气体外沿，雾带与内部轻雾共享出口的渐变进度。 */
@EventBusSubscriber(modid = AnvilcraftPlasticraft.MOD_ID, value = Dist.CLIENT)
public final class GasEnvironmentRenderer {
    private static final Map<Level, GasEnvironmentRenderer> LEVELS = new WeakHashMap<>();
    private static final ContextKey<Frame> FRAME = new ContextKey<>(AnvilcraftPlasticraft.of("gas_environment"));
    private static final EntityRenderPipelineVariant EMISSIVE = EntityRenderPipelineVariant.TRANSLUCENT_EMISSIVE;
    // 原版实体的透明度裁剪会截断雾边。保留深度测试，让实体与方块遮挡背面的气体。
    private static final EntityRenderPipelineVariant FOG = new EntityRenderPipelineVariant(
        "anvilcraftplasticraft_vapor", EMISSIVE.nonOitColorTargetState(), EMISSIVE.nonOitDepthStencilState(),
        EMISSIVE.lighting(), true, true, false, false, false, true, false, false, false
    );
    private static final RenderType TYPE = RenderType.create("anvilcraftplasticraft:vapor",
        RenderSetup.builder(GasEnvironmentRenderer::pipeline)
            .withTexture("Sampler0", AnvilcraftPlasticraft.of("textures/environment/vapor.png"))
            .useOverlay().sortOnUpload().createRenderSetup());

    private final Map<Source, Volume> outlets = new HashMap<>();
    private final GasCloud.Scene clouds = new GasCloud.Scene();
    private boolean dirty;

    private GasEnvironmentRenderer() {
    }

    private static RenderPipeline pipeline(@Nullable OitStage stage) {
        return RenderPipelines.entity(new RenderPipelines.EntityParameters(FOG, stage));
    }

    @SubscribeEvent
    public static void register(RegisterRenderPipelinesEvent event) {
        event.registerDynamicPipelines((registrar, context) -> registrar.registerOit(GasEnvironmentRenderer::pipeline));
    }

    private record Source(BlockPos pos, GasEnvironment gas) {
    }

    private record Frame(List<GasCloud> clouds, double time) {
    }

    public static void update(Level level, GasEnvironmentPacket packet) {
        var scene = LEVELS.computeIfAbsent(level, ignored -> new GasEnvironmentRenderer());
        var key = new Source(packet.source(), packet.gas());
        var volume = new Volume(packet.center(), packet.gas(), packet.rate());
        if (volume.radius() == 0) {
            scene.dirty |= scene.outlets.remove(key) != null;
        } else {
            scene.dirty |= !volume.equals(scene.outlets.put(key, volume));
        }
    }

    @SubscribeEvent
    public static void unload(ChunkEvent.Unload event) {
        if (event.getLevel() instanceof ClientLevel level) {
            var scene = LEVELS.get(level);
            if (scene != null) {
                long chunk = event.getChunk().getPos().pack();
                scene.dirty |= scene.outlets.keySet().removeIf(source -> ChunkPos.pack(source.pos) == chunk);
            }
        }
    }

    @SubscribeEvent
    public static void extract(ExtractLevelRenderStateEvent event) {
        var level = event.getLevel();
        var scene = LEVELS.get(level);
        if (scene == null || IrisState.isRenderingShadows()) {
            return;
        }
        double now = (double) level.getGameTime() + event.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        if (scene.dirty) {
            scene.clouds.update(scene.outlets.values(), now);
            scene.dirty = false;
        }
        var visible = scene.clouds.sample(now);
        if (scene.clouds.isEmpty()) {
            LEVELS.remove(level);
            return;
        }
        visible.removeIf(cloud -> cloud.boxes().stream().noneMatch(box -> event.getFrustum().isVisible(box.inflate(1.5))));
        if (!visible.isEmpty()) {
            event.getRenderState().setRenderData(FRAME, new Frame(visible, now / 20));
        }
    }

    @SubscribeEvent
    public static void submit(SubmitCustomGeometryEvent event) {
        var state = event.getLevelRenderState();
        var frame = state.getRenderData(FRAME);
        if (frame == null) {
            return;
        }
        var camera = state.cameraRenderState;
        var right = new Vec3(new Vector3f(1, 0, 0).rotate(camera.orientation)).normalize();
        var up = new Vec3(new Vector3f(0, 1, 0).rotate(camera.orientation)).normalize();
        var view = new GasOutline(camera.pos, right, up);
        event.getSubmitNodeCollector().submitCustomGeometry(event.getPoseStack(), TYPE, (pose, out) -> {
            for (var region : frame.clouds) {
                draw(pose, out, view, region, frame.time);
            }
        });
    }

    static void draw(PoseStack.Pose pose, VertexConsumer out, GasOutline view, GasCloud region, double time) {
        int rgb = switch (region.gas()) {
            case WATER -> 0xC6E9FF;
            case OIL -> 0xFFAF58;
            case EXPERIENCE -> 0xA8FF65;
        };
        double distance = Double.POSITIVE_INFINITY;
        var envelope = region.boxes().getFirst();
        for (var box : region.boxes()) {
            distance = Math.min(distance, box.distanceToSqr(view.eye()));
            envelope = envelope.minmax(box);
        }
        double opacity = region.opacity() * Mth.smoothstep((float) Math.min(1, Math.sqrt(distance)));
        double range = Math.max(1, envelope.getCenter().distanceTo(view.eye()));
        for (var ring : view.rings(region.boxes())) {
            var curve = GasOutline.round(ring);
            var previous = rim(view, curve, curve.size() - 1, time, opacity, range);
            for (int i = 0; i < curve.size(); i++) {
                var next = rim(view, curve, i, time, opacity, range);
                band(pose, out, previous, next, rgb, false);
                band(pose, out, previous, next, rgb, true);
                previous = next;
            }
        }
        for (var box : region.boxes()) {
            haze(pose, out, view, box, rgb, region.opacity(), time);
        }
    }

    private record Rim(Vec3 pos, Vec3 normal, double wave, double opacity, double core, double halo) {
    }

    private static Rim rim(GasOutline view, List<Vec3> curve, int i, double time, double opacity, double range) {
        var point = curve.get(i);
        var prev = curve.get(Math.floorMod(i - 1, curve.size()));
        var next = curve.get((i + 1) % curve.size());
        var pos = view.position(point);
        var normal = view.right().scale(prev.y - next.y).add(view.up().scale(next.x - prev.x)).normalize();
        // 视线越过侧面时轮廓会从前棱换到后棱。用气团中心到相机的距离稳定线宽和纹理相位。
        double scale = pos.length() / range;
        var world = pos.scale(1 / scale).add(view.eye());
        normal = normal.scale(scale);
        double wave = Math.sin(world.x * 1.55 + world.y * 1.27 + world.z * 1.61 - time * 1.7);
        double core = (world.x + world.y - world.z) / 8 - time * 0.08;
        double halo = (world.z + world.y - world.x) / 8 + time * 0.04;
        double fade = Math.clamp((1 / point.z - 0.05) / 0.25, 0, 1);
        return new Rim(pos, normal, wave, opacity * fade, core, halo);
    }

    private static void band(PoseStack.Pose pose, VertexConsumer out, Rim a, Rim b, int rgb, boolean halo) {
        int alpha = halo ? 82 : 160;
        int start = (int) Math.round(alpha * a.opacity);
        int end = (int) Math.round(alpha * b.opacity);
        if (start == 0 && end == 0) {
            return;
        }
        Vec3 sa = a.normal.scale(halo ? 0.48 - a.wave * 0.07 : 0.23 + a.wave * 0.025);
        Vec3 sb = b.normal.scale(halo ? 0.48 - b.wave * 0.07 : 0.23 + b.wave * 0.025);
        double u = halo ? a.halo : a.core;
        double delta = (halo ? b.halo : b.core) - u;
        float u0 = (float) (u - Math.floor(u * 2) * 0.5 + 0.25);
        float u1 = (float) (u0 + delta - Math.rint(delta * 2) * 0.5);
        vertex(pose, out, a.pos.subtract(sa), start << 24 | rgb, u0, 0);
        vertex(pose, out, b.pos.subtract(sb), end << 24 | rgb, u1, 0);
        vertex(pose, out, b.pos.add(sb), end << 24 | rgb, u1, 0.5f);
        vertex(pose, out, a.pos.add(sa), start << 24 | rgb, u0, 0.5f);
    }

    private static void haze(PoseStack.Pose pose, VertexConsumer out, GasOutline view, AABB box, int rgb, double opacity, double time) {
        for (int x = Mth.floor(box.minX) & ~1; x < box.maxX; x += 2) {
            for (int y = Mth.floor(box.minY) & ~1; y < box.maxY; y += 2) {
                for (int z = Mth.floor(box.minZ) & ~1; z < box.maxZ; z += 2) {
                    int seed = Long.hashCode(HashCommon.murmurHash3(BlockPos.asLong(x, y, z)));
                    if ((seed & 1) == 0) {
                        continue;
                    }
                    var center = new Vec3(x + (seed >> 1 & 127) / 64d, y + (seed >> 8 & 127) / 64d, z + (seed >> 15 & 127) / 64d);
                    if (!box.contains(center)) {
                        continue;
                    }
                    var pos = center.subtract(view.eye());
                    double phase = time * 0.7 + (seed >> 22 & 255);
                    var drift = pos.add(Math.cos(phase) * 0.19, Math.sin(phase) * 0.31, Math.sin(phase * 0.5) * 0.21);
                    double inset = Math.min(Math.min(center.x - box.minX, box.maxX - center.x),
                        Math.min(Math.min(center.y - box.minY, box.maxY - center.y), Math.min(center.z - box.minZ, box.maxZ - center.z)));
                    double fade = Math.min(Math.min(1, inset * 2), pos.lengthSqr() / 4);
                    int alpha = (int) ((19 + 9 * Math.cos(phase)) * opacity * fade);
                    if (alpha > 0) {
                        int color = alpha << 24 | rgb;
                        vertex(pose, out, drift.subtract(view.right()).subtract(view.up()), color, 0, 0.5f);
                        vertex(pose, out, drift.add(view.right()).subtract(view.up()), color, 0.5f, 0.5f);
                        vertex(pose, out, drift.add(view.right()).add(view.up()), color, 0.5f, 1);
                        vertex(pose, out, drift.subtract(view.right()).add(view.up()), color, 0, 1);
                    }
                }
            }
        }
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer out, Vec3 pos, int color, float u, float v) {
        out.addVertex(pose, (float) pos.x, (float) pos.y, (float) pos.z)
            .setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(0, 1, 0);
    }
}
