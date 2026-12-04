package dev.anvilcraft.plasticraft.client.gui.screen;

import com.mojang.blaze3d.platform.InputConstants;
import dev.anvilcraft.plasticraft.client.gui.screen.ImprintCanvas.SelectionMode;
import dev.anvilcraft.plasticraft.client.gui.screen.ImprintCanvas.Tool;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** 将工具按钮的按压帧、松开操作和临时快捷键恢复到同一个工具选择状态。 */
final class ImprintToolButtons {
    private final ImprintCanvas canvas;
    private final Set<Integer> down = new HashSet<>();
    private final List<HeldTool> temporary = new ArrayList<>(2);
    private @Nullable Tool pressed;

    ImprintToolButtons(ImprintCanvas canvas) {
        this.canvas = canvas;
    }

    private static @Nullable Tool binding(int key) {
        return switch (key) {
            case InputConstants.KEY_B -> Tool.BRUSH;
            case InputConstants.KEY_E -> Tool.ERASER;
            case InputConstants.KEY_LALT, InputConstants.KEY_RALT -> Tool.PICKER;
            case InputConstants.KEY_M -> Tool.SELECTION;
            default -> null;
        };
    }

    private static boolean immediate(Tool tool) {
        return tool == Tool.PICKER || tool == Tool.SELECTION;
    }

    boolean keyDown(int key, long now) {
        Tool tool = binding(key);
        if (tool == null || (tool == Tool.ERASER && this.canvas.tool() == null)) {
            return false;
        }
        if (this.down.add(key) && immediate(tool)) {
            this.temporary.add(new HeldTool(key, now, this.canvas.tool(), this.canvas.selectionMode()));
            activate(tool, false);
        }
        return true;
    }

    boolean keyUp(int key, long now) {
        if (!this.down.remove(key)) {
            return false;
        }
        Tool tool = binding(key);
        if (tool == null) {
            return false;
        }
        if (!immediate(tool)) {
            this.temporary.clear();
            activate(tool, false);
            return true;
        }
        for (int i = 0; i < this.temporary.size(); i++) {
            HeldTool held = this.temporary.get(i);
            if (held.key != key) {
                continue;
            }
            this.temporary.remove(i);
            if (now - held.start <= 500) {
                this.temporary.subList(0, i).clear();
            } else if (i == this.temporary.size()) {
                this.canvas.chooseTool(held.previous);
                this.canvas.setSelectionMode(held.mode);
            } else {
                // 先松开较早按下的键时，后一个临时工具应恢复到较早按键之前的状态。
                HeldTool next = this.temporary.get(i);
                this.temporary.set(i, new HeldTool(next.key, next.start, held.previous, held.mode));
            }
            break;
        }
        return true;
    }

    void press(Tool tool) {
        this.temporary.clear();
        this.pressed = tool;
        if (immediate(tool)) {
            activate(tool, true);
        }
    }

    boolean release(@Nullable Tool underPointer) {
        Tool tool = this.pressed;
        this.pressed = null;
        if (tool == null) {
            return false;
        }
        if (tool == underPointer && !immediate(tool)) {
            this.temporary.clear();
            activate(tool, true);
        }
        return true;
    }

    void cancel() {
        if (!this.temporary.isEmpty()) {
            HeldTool initial = this.temporary.getFirst();
            this.canvas.chooseTool(initial.previous);
            this.canvas.setSelectionMode(initial.mode);
        }
        this.pressed = null;
        this.down.clear();
        this.temporary.clear();
    }

    private void activate(Tool tool, boolean mouse) {
        if (this.canvas.tool() != tool) {
            this.canvas.chooseTool(tool);
            return;
        }
        switch (tool) {
            case BRUSH, PICKER -> this.canvas.chooseTool(null);
            case ERASER -> {
                if (mouse) {
                    this.canvas.clearCanvas();
                }
            }
            case FILL -> {
                if (this.canvas.gradient()) {
                    this.canvas.setGradient(false);
                    this.canvas.chooseTool(null);
                } else {
                    this.canvas.setGradient(true);
                }
            }
            case SELECTION -> {
                SelectionMode[] modes = SelectionMode.values();
                int next = this.canvas.selectionMode().ordinal() + 1;
                if (next == modes.length) {
                    this.canvas.setSelectionMode(SelectionMode.RECTANGLE);
                    this.canvas.chooseTool(null);
                } else {
                    this.canvas.setSelectionMode(modes[next]);
                }
            }
            default -> throw new IllegalStateException("未知画布工具 " + tool);
        }
    }

    int frame(Tool tool, boolean hovered) {
        boolean selected = tool == this.canvas.tool();
        boolean pushing = this.pressed == tool && hovered;
        if (tool == Tool.FILL || tool == Tool.SELECTION) {
            int group = 0;
            if (selected) {
                group = tool == Tool.SELECTION ? this.canvas.selectionMode().ordinal() + 1 : this.canvas.gradient() ? 2 : 1;
            }
            return group * 3 + (pushing ? 2 : hovered ? 1 : 0);
        }
        if (pushing) {
            return tool == Tool.ERASER && selected ? 5 : 2;
        }
        return (selected ? 3 : 0) + (hovered ? 1 : 0);
    }

    private record HeldTool(int key, long start, @Nullable Tool previous, SelectionMode mode) {
    }
}
