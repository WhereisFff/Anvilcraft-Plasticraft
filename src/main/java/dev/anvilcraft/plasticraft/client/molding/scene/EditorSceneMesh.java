package dev.anvilcraft.plasticraft.client.molding.scene;

import dev.anvilcraft.plasticraft.client.molding.editor.MoldingSelection;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/** 不引用纹理、buffer 或图形 API 的完整不可变视口网格。 */
public record EditorSceneMesh(
    long staticRevision, long dynamicRevision, List<EditorScenePart> parts, MoldingSelection selection, boolean invalid
) {
    public EditorSceneMesh(long staticRevision, long dynamicRevision, List<EditorScenePart> parts) {
        this(staticRevision, dynamicRevision, parts, MoldingSelection.EMPTY, false);
    }

    public EditorSceneMesh {
        parts = List.copyOf(parts);
    }

    public EditorSceneMesh withHover(long revision, @Nullable UUID id) {
        return new EditorSceneMesh(this.staticRevision, revision,
            this.parts.stream().map(part -> part.withHover(id)).toList(), this.selection, this.invalid);
    }

    public List<EditorScenePart> parts(EditorDrawPhase phase) {
        return this.parts.stream().filter(part -> part.phase() == phase).toList();
    }
}
