package dev.anvilcraft.plasticraft.client.renderer;

import dev.anvilcraft.plasticraft.molding.model.MoldingModelBounds;
import it.unimi.dsi.fastutil.floats.FloatArrayList;

/** 在局部空间沿熔体界面裁切已有的顶点和 UV，保留原始外轮廓，不给颜色交界处添加内壁。 */
final class MeltMesh {
    private static final int STRIDE = 8;

    private MeltMesh() {
    }

    // 舱门高度换算到制品局部坐标。两侧分别裁切，跨门的长面也能保留原始纹理比例。
    static float[] atDoor(float[] vertices, float door, float opening) {
        if (vertices.length == 0) {
            return vertices;
        }
        var result = new FloatArrayList(vertices.length);
        if (door <= 0) {
            result.addElements(0, vertices);
        } else {
            slice(vertices, door, Float.POSITIVE_INFINITY, result);
        }
        float scale = (float) MoldingModelBounds.PRINT_SCALE;
        float lift = door > 0 ? 0 : (1 - opening)
            * (float) (MoldingModelBounds.PRINTING_WORKSPACE_VERTICAL_MIN / MoldingModelBounds.PIXELS_PER_BLOCK);
        float[] inside = result.elements();
        for (int i = 0; i < result.size(); i += STRIDE) {
            inside[i] = 1.5f + (inside[i] - 1.5f) * scale;
            inside[i + 1] = door + (inside[i + 1] - door) * scale + lift;
            inside[i + 2] = 1.5f + (inside[i + 2] - 1.5f) * scale;
        }
        if (door > 0) {
            slice(vertices, Float.NEGATIVE_INFINITY, door, result);
        }
        return result.size() == result.elements().length ? result.elements() : result.toFloatArray();
    }

    static float[] slice(float[] vertices, float bottom, float top) {
        if (vertices.length == 0) {
            return vertices;
        }
        var result = new FloatArrayList();
        slice(vertices, bottom, top, result);
        return result.toFloatArray();
    }

    private static void slice(float[] vertices, float bottom, float top, FloatArrayList result) {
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
