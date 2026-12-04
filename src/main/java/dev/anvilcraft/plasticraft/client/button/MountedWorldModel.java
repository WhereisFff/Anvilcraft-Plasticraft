package dev.anvilcraft.plasticraft.client.button;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Vector3f;

import java.util.Arrays;

/** 保留安装物局部顶点，镜头移动时可直接沿用同一游戏刻的光照和群系着色。 */
final class MountedWorldModel implements VertexConsumer {
    private static final int STRIDE = 11;
    private int[] vertices = new int[0];
    private int size;

    void reset() {
        this.size = 0;
    }

    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
        int next = this.size + STRIDE;
        if (next > this.vertices.length) {
            this.vertices = Arrays.copyOf(this.vertices, Math.max(next, Math.max(STRIDE * 16, this.vertices.length * 2)));
        }
        this.vertices[this.size] = Float.floatToRawIntBits(x);
        this.vertices[this.size + 1] = Float.floatToRawIntBits(y);
        this.vertices[this.size + 2] = Float.floatToRawIntBits(z);
        this.vertices[this.size + 3] = -1;
        this.vertices[this.size + 6] = 0;
        this.size = next;
        return this;
    }

    @Override
    public VertexConsumer setColor(int red, int green, int blue, int alpha) {
        this.vertices[this.size - STRIDE + 3] = alpha << 24 | red << 16 | green << 8 | blue;
        return this;
    }

    @Override
    public VertexConsumer setUv(float u, float v) {
        this.vertices[this.size - STRIDE + 4] = Float.floatToRawIntBits(u);
        this.vertices[this.size - STRIDE + 5] = Float.floatToRawIntBits(v);
        return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v) {
        this.vertices[this.size - STRIDE + 6] = v << 16 | u;
        return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v) {
        this.vertices[this.size - STRIDE + 7] = v << 16 | u;
        return this;
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z) {
        this.vertices[this.size - 3] = Float.floatToRawIntBits(x);
        this.vertices[this.size - 2] = Float.floatToRawIntBits(y);
        this.vertices[this.size - 1] = Float.floatToRawIntBits(z);
        return this;
    }

    void render(PoseStack.Pose pose, VertexConsumer output) {
        if (output.getClass() == BufferBuilder.class) {
            var position = new Vector3f();
            var normal = new Vector3f();
            for (int i = 0; i < this.size; i += STRIDE) {
                pose.pose().transformPosition(this.value(i), this.value(i + 1), this.value(i + 2), position);
                pose.transformNormal(this.value(i + 8), this.value(i + 9), this.value(i + 10), normal);
                output.addVertex(position.x, position.y, position.z, this.vertices[i + 3], this.value(i + 4), this.value(i + 5),
                    this.vertices[i + 6], this.vertices[i + 7], normal.x, normal.y, normal.z);
            }
            return;
        }
        for (int i = 0; i < this.size; i += STRIDE) {
            output.addVertex(pose, this.value(i), this.value(i + 1), this.value(i + 2)).setColor(this.vertices[i + 3])
                .setUv(this.value(i + 4), this.value(i + 5)).setOverlay(this.vertices[i + 6]).setLight(this.vertices[i + 7])
                .setNormal(pose, this.value(i + 8), this.value(i + 9), this.value(i + 10));
        }
    }

    private float value(int index) {
        return Float.intBitsToFloat(this.vertices[index]);
    }
}
