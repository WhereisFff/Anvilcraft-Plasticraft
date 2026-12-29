package dev.anvilcraft.plasticraft.client.molding.editor;

import dev.anvilcraft.plasticraft.molding.bake.MoldingModelBaker;
import dev.anvilcraft.plasticraft.molding.model.EditableMoldingModel;
import dev.anvilcraft.plasticraft.molding.model.MoldingCommand;
import dev.anvilcraft.plasticraft.molding.model.MoldingElement;
import dev.anvilcraft.plasticraft.molding.model.MoldingGroup;
import dev.anvilcraft.plasticraft.molding.model.MoldingTransform;
import dev.anvilcraft.plasticraft.molding.model.MoldingVec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 一次按下到释放只生成一条命令，途中预览不会进入服务端历史。 */
public final class MoldingDragTransaction {
    private final EditableMoldingModel originalModel;
    private final Map<UUID, MoldingGroup> groups;
    private final List<Target> targets;
    private final MoldingTool tool;
    private final MoldingAxis axis;
    private final double axisDirection;
    private final MoldingVec3 rotationCenter;
    private EditableMoldingModel previewModel;
    private double value;

    public MoldingDragTransaction(
        EditableMoldingModel model,
        MoldingSelection selection,
        MoldingTool tool,
        MoldingAxis axis
    ) {
        this(model, selection, tool, axis, 1.0D);
    }

    public MoldingDragTransaction(
        EditableMoldingModel model,
        MoldingSelection selection,
        MoldingTool tool,
        MoldingAxis axis,
        double axisDirection
    ) {
        this(model, selection, tool, axis, axisDirection, null);
    }

    public MoldingDragTransaction(
        EditableMoldingModel model,
        MoldingSelection selection,
        MoldingTool tool,
        MoldingAxis axis,
        double axisDirection,
        @Nullable MoldingVec3 rotationCenter
    ) {
        this(selection.resolve(model), tool, axis, axisDirection, rotationCenter);
    }

    MoldingDragTransaction(
        MoldingSelection.Resolved selection,
        MoldingTool tool,
        MoldingAxis axis,
        double axisDirection,
        @Nullable MoldingVec3 rotationCenter
    ) {
        if (tool == MoldingTool.NONE || tool == MoldingTool.MIRROR) {
            throw new IllegalArgumentException("Selected tool cannot start a drag transaction");
        }
        this.originalModel = selection.model();
        this.previewModel = this.originalModel;
        this.groups = selection.groups();
        this.tool = tool;
        this.axis = axis;
        this.axisDirection = Math.copySign(1, axisDirection);
        this.rotationCenter = rotationCenter == null && tool == MoldingTool.ROTATE
            ? center(selection)
            : rotationCenter == null ? MoldingVec3.ZERO : rotationCenter;
        this.targets = new ArrayList<>(selection.editable().size());
        double unit = tool == MoldingTool.SCALE ? MoldingGizmoBasis.forSelection(selection).worldUnitsPerLocalUnit(axis) : 1;
        // 预览不改变元素顺序，按原模型下标更新可编辑成员，避免每次移动重新解析组层级。
        List<MoldingElement> elements = this.originalModel.elements();
        for (int index = 0; index < elements.size() && this.targets.size() < selection.editable().size(); index++) {
            MoldingElement element = elements.get(index);
            if (element != selection.editable().get(this.targets.size())) {
                continue;
            }
            double localUnit = tool == MoldingTool.SCALE
                ? MoldingGizmoBasis.forElement(this.groups, element).worldUnitsPerLocalUnit(axis)
                : 1;
            this.targets.add(new Target(index, element, unit, localUnit));
        }
    }

    public EditableMoldingModel originalModel() {
        return this.originalModel;
    }

    public EditableMoldingModel preview(double rawValue) {
        return this.preview(rawValue, this.tool == MoldingTool.ROTATE ? 15.0D : 1.0D);
    }

    public EditableMoldingModel preview(double rawValue, double step) {
        if (!Double.isFinite(rawValue) || !Double.isFinite(step) || step < 0.0D) {
            throw new IllegalArgumentException("Invalid transform step");
        }
        double snapped = step == 0 ? rawValue : Math.rint(rawValue / step) * step;
        if (snapped == this.value) {
            return this.previewModel;
        }
        if (snapped == 0) {
            this.previewModel = this.originalModel;
        } else {
            List<MoldingElement> replacements = new ArrayList<>(this.originalModel.elements());
            for (Target target : this.targets) {
                replacements.set(target.index(), transform(target.element(), snapped * target.unit() / target.localUnit()));
            }
            this.previewModel = this.originalModel.withElements(replacements);
        }
        this.value = snapped;
        return this.previewModel;
    }

    public EditableMoldingModel previewModel() {
        return this.previewModel;
    }

    public boolean changed() {
        return this.value != 0.0D && !this.previewModel.equals(this.originalModel);
    }

    public MoldingCommand command() {
        List<MoldingCommand> commands = new ArrayList<>();
        for (Target target : this.targets) {
            MoldingElement element = this.previewModel.elements().get(target.index());
            if (!element.equals(target.element())) {
                commands.add(new MoldingCommand.ReplaceElement(element));
            }
        }
        if (commands.isEmpty()) {
            throw new IllegalStateException("Drag did not change the model");
        }
        return commands.size() == 1 ? commands.getFirst() : new MoldingCommand.Batch(commands);
    }

    private MoldingElement transform(MoldingElement element, double value) {
        return switch (this.tool) {
            case MOVE -> MoldingElementTransforms.move(this.groups, element, add(MoldingVec3.ZERO, this.axis, value));
            case ROTATE -> MoldingElementTransforms.rotate(this.groups, element, this.rotationCenter, this.axis, value);
            case PIVOT -> MoldingElementTransforms.pivot(this.groups, element,
                add(MoldingElementTransforms.worldPivot(this.groups, element), this.axis, value));
            case SCALE -> resize(element, this.axis, this.axisDirection, value);
            case NONE, MIRROR -> throw new IllegalStateException("Selected tool cannot be dragged");
        };
    }

    private static MoldingElement resize(MoldingElement element, MoldingAxis axis, double direction, double value) {
        double size = component(element.to(), axis) - component(element.from(), axis);
        boolean moveFrom = (direction < 0.0D) == (size >= 0.0D);
        return new MoldingElement(
            element.id(), element.name(), element.groupId(),
            moveFrom ? add(element.from(), axis, direction * value) : element.from(),
            moveFrom ? element.to() : add(element.to(), axis, direction * value),
            element.transform(), element.visible(), element.locked(), element.faces()
        );
    }

    private static MoldingVec3 center(MoldingSelection.Resolved selection) {
        if (selection.elements().isEmpty()) {
            return MoldingVec3.ZERO;
        }
        MoldingVec3 min = new MoldingVec3(Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE);
        MoldingVec3 max = new MoldingVec3(-Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE);
        for (MoldingElement element : selection.elements()) {
            for (MoldingVec3 vertex : MoldingModelBaker.transformedVertices(selection.groups(), element)) {
                min = min.min(vertex);
                max = max.max(vertex);
            }
        }
        return new MoldingVec3((min.x() + max.x()) / 2, (min.y() + max.y()) / 2, (min.z() + max.z()) / 2);
    }

    static MoldingElement replaceTransform(MoldingElement element, MoldingTransform transform) {
        return new MoldingElement(
            element.id(),
            element.name(),
            element.groupId(),
            element.from(),
            element.to(),
            transform,
            element.visible(),
            element.locked(), element.faces()
        );
    }

    static MoldingVec3 add(MoldingVec3 value, MoldingAxis axis, double amount) {
        return withComponent(value, axis, component(value, axis) + amount);
    }

    static MoldingVec3 withComponent(MoldingVec3 value, MoldingAxis axis, double replacement) {
        return switch (axis) {
            case X -> new MoldingVec3(replacement, value.y(), value.z());
            case Y -> new MoldingVec3(value.x(), replacement, value.z());
            case Z -> new MoldingVec3(value.x(), value.y(), replacement);
        };
    }

    static double component(MoldingVec3 value, MoldingAxis axis) {
        return switch (axis) {
            case X -> value.x();
            case Y -> value.y();
            case Z -> value.z();
        };
    }

    private record Target(int index, MoldingElement element, double unit, double localUnit) {
    }
}
