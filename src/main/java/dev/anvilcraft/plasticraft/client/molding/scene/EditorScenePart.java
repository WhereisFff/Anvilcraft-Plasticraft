package dev.anvilcraft.plasticraft.client.molding.scene;

import dev.anvilcraft.plasticraft.client.molding.editor.ViewportTransform;
import dev.anvilcraft.plasticraft.molding.model.MoldingTextures;
import net.minecraft.util.FastColor;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 面以四个角点保存，模型轮廓以端点对保存。悬停区间独立于几何，切换目标可复用显存。 */
public record EditorScenePart(
    EditorDrawPhase phase,
    List<EditorVertex> geometry,
    Map<UUID, Range> ranges,
    @Nullable Range hovered,
    MoldingTextures textures
) {
    public EditorScenePart(EditorDrawPhase phase, List<EditorVertex> geometry, Map<UUID, Range> ranges, @Nullable Range hovered) {
        this(phase, geometry, ranges, hovered, MoldingTextures.EMPTY);
    }

    public EditorScenePart {
        geometry = List.copyOf(geometry);
        ranges = Map.copyOf(ranges);
        if (geometry.size() % (phase.outline() ? 2 : 4) != 0) {
            throw new IllegalArgumentException("Incomplete primitive for " + phase);
        }
    }

    /** 端点索引与面顶点索引分别属于各自批次，线宽按逻辑视口高度换算到裁剪空间。 */
    public Vector3f shaderParameters(ViewportTransform transform) {
        return new Vector3f(
            this.hovered == null ? 0 : this.hovered.start,
            this.hovered == null ? 0 : this.hovered.end,
            MoldingSceneBuilder.SOURCE_LINE_WIDTH_PIXELS / transform.height()
        );
    }

    public int[] indices() {
        return java.util.stream.IntStream.range(0, this.geometry.size()).toArray();
    }

    /** 仅在 CPU 读取带高亮的顶点时展开，视口着色器直接使用原始顶点和区间。 */
    public List<EditorVertex> vertices() {
        if (this.hovered == null) {
            return this.geometry;
        }
        List<EditorVertex> result = new ArrayList<>(this.geometry);
        for (int i = this.hovered.start; i < this.hovered.end; i++) {
            EditorVertex vertex = this.geometry.get(i);
            result.set(i, new EditorVertex(vertex.x(), vertex.y(), vertex.z(), highlight(vertex.color()), vertex.u(), vertex.v()));
        }
        return List.copyOf(result);
    }

    static int highlight(int color) {
        return FastColor.ARGB32.lerp(0.3f, color, 0xFFFFFFFF);
    }

    EditorScenePart withHover(@Nullable UUID id) {
        Range next = id == null ? null : this.ranges.get(id);
        return this.hovered == next ? this : new EditorScenePart(this.phase, this.geometry, this.ranges, next, this.textures);
    }

    /** 单个元素在连续顶点缓冲中的左闭右开区间。 */
    public record Range(int start, int end) {
    }
}
