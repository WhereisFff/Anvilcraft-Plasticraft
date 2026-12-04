package dev.anvilcraft.plasticraft.client.button;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MountedWorldModelBenchmarkTest {
    private static final int HOSTS = 64;

    @Test
    void submitsCachedWorldSurfaces() {
        var model = new MountedWorldModel();
        writeCube(new PoseStack().last(), model);
        var poses = new PoseStack.Pose[HOSTS];
        for (int i = 0; i < poses.length; i++) {
            var pose = new PoseStack();
            pose.translate(i % 8 - 4, i / 8 - 4, -16);
            pose.mulPose(Axis.YP.rotationDegrees(i * 7));
            pose.scale(0.625F, 0.5F, 0.75F);
            poses[i] = pose.last();
        }
        try (var storage = new ByteBufferBuilder(1 << 18); var reference = new ByteBufferBuilder(1 << 18)) {
            for (var format : new VertexFormat[]{DefaultVertexFormat.BLOCK, DefaultVertexFormat.NEW_ENTITY}) {
                var actual = new BufferBuilder(storage, VertexFormat.Mode.QUADS, format);
                var expected = new BufferBuilder(reference, VertexFormat.Mode.QUADS, format);
                for (var pose : poses) {
                    model.render(pose, actual);
                    writeCube(pose, expected);
                }
                try (var mesh = actual.buildOrThrow(); var original = expected.buildOrThrow()) {
                    int count = mesh.drawState().vertexCount();
                    assertEquals(HOSTS * 24, count);
                    var data = mesh.vertexBuffer();
                    var source = original.vertexBuffer();
                    int stride = format.getVertexSize();
                    for (int i = 0; i < count * stride; i++) {
                        if (i % stride != stride - 1) {
                            assertEquals(source.get(i), data.get(i));
                        }
                    }
                }
            }
            long warmUntil = System.nanoTime() + 500_000_000L;
            do {
                submit(model, poses, storage);
            } while (System.nanoTime() < warmUntil);
            long[] samples = new long[11];
            for (int i = 0; i < samples.length; i++) {
                long start = System.nanoTime();
                for (int repeat = 0; repeat < 64; repeat++) {
                    submit(model, poses, storage);
                }
                samples[i] = (System.nanoTime() - start) / 64;
            }
            Arrays.sort(samples);
            System.out.printf(Locale.ROOT, "mounted world hosts=%d vertices=%d cpu_us=%.3f%n",
                HOSTS, HOSTS * 24, samples[samples.length / 2] / 1000d);
        }
    }

    private static void submit(MountedWorldModel model, PoseStack.Pose[] poses, ByteBufferBuilder storage) {
        var output = new BufferBuilder(storage, VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
        for (var pose : poses) {
            model.render(pose, output);
        }
        try (var mesh = output.buildOrThrow()) {
            assertEquals(HOSTS * 24, mesh.drawState().vertexCount());
        }
    }

    private static void writeCube(PoseStack.Pose pose, VertexConsumer output) {
        for (var face : Direction.values()) {
            for (int corner = 0; corner < 4; corner++) {
                float u = corner >= 2 ? 1 : 0;
                float v = corner == 1 || corner == 2 ? 1 : 0;
                float side = face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0;
                float x = face.getAxis() == Direction.Axis.X ? side : u;
                float y = face.getAxis() == Direction.Axis.Y ? side : v;
                float z = face.getAxis() == Direction.Axis.Z ? side : face.getAxis() == Direction.Axis.X ? u : v;
                output.addVertex(pose, x, y, z).setColor(0xA93287B4 + corner * 11).setUv(u * 0.5F, v * 0.75F)
                    .setOverlay(0x00090003).setLight(0x00D00070).setNormal(pose, face.getStepX(), face.getStepY(), face.getStepZ());
            }
        }
    }
}
