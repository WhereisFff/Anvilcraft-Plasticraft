package dev.anvilcraft.plasticraft.client.molding.scene;

import net.minecraft.util.FastColor;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record EditorScenePart(
    EditorDrawPhase phase,
    List<EditorVertex> vertices,
    int[] indices,
    Map<UUID, Surface> surfaces,
    @Nullable Surface hovered
) {
    public EditorScenePart {
        vertices = List.copyOf(vertices);
        indices = indices.clone();
        surfaces = Map.copyOf(surfaces);
        if (indices.length % 4 != 0) {
            throw new IllegalArgumentException("Scene part indices must contain quads");
        }
        for (int index : indices) {
            if (index < 0 || index >= vertices.size()) {
                throw new IllegalArgumentException("Scene index is out of range");
            }
        }
    }

    @Override
    public int[] indices() {
        return this.indices.clone();
    }

    static int highlight(int color) {
        return FastColor.ARGB32.lerp(0.3f, color, 0xFFFFFFFF);
    }

    // 高亮直接使用已有的明暗分布，避免共面叠绘，也不必在移动鼠标时重新采样遮蔽。
    EditorScenePart withHover(@Nullable UUID id) {
        Surface next = id == null ? null : this.surfaces.get(id);
        if (this.hovered == next) {
            return this;
        }
        List<EditorVertex> updated = new ArrayList<>(this.vertices);
        if (this.hovered != null) {
            this.hovered.apply(updated, false);
        }
        if (next != null) {
            next.apply(updated, true);
        }
        return new EditorScenePart(this.phase, updated, this.indices, this.surfaces, next);
    }

    // 每个元素在同一绘制批次中占据一段连续顶点，移出时用采样原色恢复这一段。
    record Surface(int start, List<EditorVertex> original) {
        Surface {
            original = List.copyOf(original);
        }

        private void apply(List<EditorVertex> vertices, boolean tint) {
            for (int i = 0; i < this.original.size(); i++) {
                EditorVertex vertex = this.original.get(i);
                vertices.set(this.start + i, tint
                    ? new EditorVertex(vertex.x(), vertex.y(), vertex.z(), highlight(vertex.color()))
                    : vertex);
            }
        }
    }
}
