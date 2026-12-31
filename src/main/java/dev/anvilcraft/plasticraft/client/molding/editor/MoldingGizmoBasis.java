package dev.anvilcraft.plasticraft.client.molding.editor;

import dev.anvilcraft.plasticraft.molding.bake.MoldingModelBaker;
import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.MoldingElement;
import dev.anvilcraft.plasticraft.molding.model.MoldingGroup;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;
import org.joml.Vector3d;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public record MoldingGizmoBasis(MoldingVec3 x, MoldingVec3 y, MoldingVec3 z) {
    private static final double MIN_LENGTH_SQUARED = 1.0E-18D;
    public static final MoldingGizmoBasis WORLD = new MoldingGizmoBasis(
        new MoldingVec3(1.0D, 0.0D, 0.0D),
        new MoldingVec3(0.0D, 1.0D, 0.0D),
        new MoldingVec3(0.0D, 0.0D, 1.0D)
    );

    public MoldingGizmoBasis {
        if (x.lengthSquared() < MIN_LENGTH_SQUARED
            || y.lengthSquared() < MIN_LENGTH_SQUARED
            || z.lengthSquared() < MIN_LENGTH_SQUARED) {
            throw new IllegalArgumentException("Molding gizmo basis axis is too small");
        }
    }

    public Vector3d direction(MoldingAxis axis) {
        MoldingVec3 value = vector(axis);
        return new Vector3d(value.x(), value.y(), value.z()).normalize();
    }

    public double worldUnitsPerLocalUnit(MoldingAxis axis) {
        return Math.sqrt(vector(axis).lengthSquared());
    }

    public static MoldingGizmoBasis forSelection(
        EditableMoldingModel model,
        MoldingSelection selection,
        MoldingTool tool
    ) {
        return tool == MoldingTool.SCALE ? forSelection(selection.resolve(model)) : WORLD;
    }

    static MoldingGizmoBasis forSelection(MoldingSelection.Resolved selection) {
        List<MoldingElement> selected = selection.editable();
        return selected.isEmpty() ? WORLD : forElement(selection.groups(), selected.getFirst());
    }

    public static boolean supportsScale(EditableMoldingModel model, MoldingSelection selection) {
        return supportsScale(selection.resolve(model));
    }

    static boolean supportsScale(MoldingSelection.Resolved selection) {
        List<MoldingElement> selected = selection.editable();
        if (selected.isEmpty()) {
            return false;
        }
        MoldingGizmoBasis first = forSelection(selection);
        for (int index = 1; index < selected.size(); index++) {
            MoldingGizmoBasis basis = forElement(selection.groups(), selected.get(index));
            for (MoldingAxis axis : MoldingAxis.values()) {
                if (first.direction(axis).dot(basis.direction(axis)) < 1 - 1.0E-7D) {
                    return false;
                }
            }
        }
        return true;
    }

    static MoldingGizmoBasis forElement(Map<UUID, MoldingGroup> groups, MoldingElement element) {
        MoldingVec3 pivot = element.transform().pivot();
        MoldingVec3 worldPivot = MoldingModelBaker.transformedPoint(groups, element, pivot);
        MoldingVec3 x = transformedAxis(groups, element, pivot, worldPivot, MoldingAxis.X);
        MoldingVec3 y = transformedAxis(groups, element, pivot, worldPivot, MoldingAxis.Y);
        MoldingVec3 z = transformedAxis(groups, element, pivot, worldPivot, MoldingAxis.Z);
        if (x.lengthSquared() < MIN_LENGTH_SQUARED
            || y.lengthSquared() < MIN_LENGTH_SQUARED
            || z.lengthSquared() < MIN_LENGTH_SQUARED) {
            return WORLD;
        }
        return new MoldingGizmoBasis(x, y, z);
    }

    private MoldingVec3 vector(MoldingAxis axis) {
        return switch (axis) {
            case X -> this.x;
            case Y -> this.y;
            case Z -> this.z;
        };
    }

    private static MoldingVec3 transformedAxis(
        Map<UUID, MoldingGroup> groups,
        MoldingElement element,
        MoldingVec3 pivot,
        MoldingVec3 worldPivot,
        MoldingAxis axis
    ) {
        MoldingVec3 endpoint = switch (axis) {
            case X -> pivot.add(new MoldingVec3(1.0D, 0.0D, 0.0D));
            case Y -> pivot.add(new MoldingVec3(0.0D, 1.0D, 0.0D));
            case Z -> pivot.add(new MoldingVec3(0.0D, 0.0D, 1.0D));
        };
        return MoldingModelBaker.transformedPoint(groups, element, endpoint).subtract(worldPivot);
    }
}
