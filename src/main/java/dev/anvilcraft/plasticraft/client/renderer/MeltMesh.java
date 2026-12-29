package dev.anvilcraft.plasticraft.client.renderer;

import it.unimi.dsi.fastutil.floats.FloatArrayList;

/** 在局部空间沿熔体界面裁切已有的顶点和 UV，保留原始外轮廓，不给颜色交界处添加内壁。 */
final class MeltMesh {
    private static final int STRIDE = 8;

    private MeltMesh() {
    }

    static float[] slice(float[] vertices, float bottom, float top) {
        if (vertices.length == 0) {
            return vertices;
        }
        var result = new FloatArrayList();
        float[] first = new float[6 * STRIDE];
        float[] second = new float[6 * STRIDE];
        for (int offset = 0; offset < vertices.length; offset += 4 * STRIDE) {
            float low = vertices[offset + 1];
            float high = low;
            for (int j = 1; j < 4; j++) {
                float y = vertices[offset + j * STRIDE + 1];
                low = Math.min(low, y);
                high = Math.max(high, y);
            }
            if (low > top || high < bottom || low == high && (low == bottom && vertices[offset + 4] > 0
                || high == top && vertices[offset + 4] <= 0)) {
                continue;
            }
            if (low >= bottom && high <= top) {
                result.addElements(result.size(), vertices, offset, 4 * STRIDE);
                continue;
            }
            if (high <= bottom || low >= top) {
                continue;
            }
            System.arraycopy(vertices, offset, first, 0, 4 * STRIDE);
            int count = clip(first, second, 4, bottom, true);
            count = clip(second, first, count, top, false);
            if (count == 4) {
                result.addElements(result.size(), first, 0, 4 * STRIDE);
            } else {
                for (int j = 1; j + 1 < count; j++) {
                    result.addElements(result.size(), first, 0, STRIDE);
                    result.addElements(result.size(), first, j * STRIDE, 2 * STRIDE);
                    result.addElements(result.size(), first, (j + 1) * STRIDE, STRIDE);
                }
            }
        }
        return result.toFloatArray();
    }

    private static int clip(float[] input, float[] output, int count, float height, boolean above) {
        int previous = (count - 1) * STRIDE;
        int written = 0;
        for (int current = 0; current < count * STRIDE; current += STRIDE) {
            float start = input[previous + 1];
            float end = input[current + 1];
            if (start < height && end > height || start > height && end < height) {
                float ratio = (height - start) / (end - start);
                for (int i = 0; i < STRIDE; i++) {
                    float value = input[previous + i];
                    output[written + i] = value + ratio * (input[current + i] - value);
                }
                output[written + 1] = height;
                written += STRIDE;
            }
            if (above ? end >= height : end <= height) {
                System.arraycopy(input, current, output, written, STRIDE);
                written += STRIDE;
            }
            previous = current;
        }
        return written / STRIDE;
    }
}
