---
navigation:
  title: "Model editor"
  icon: "anvilcraft:structure_scanner"
---

# Edit a model

Press `Ctrl+Space` to expand the modeling workspace. When parts overlap, select them by name in the outliner on the right, press `F` to focus, or press `Home` to view the whole model.

![Expanded workspace with coordinates, size, and outliner on the right](../../textures/workspace_en.png)

## Camera and selection

Left-drag empty space to orbit, right-drag to pan, and scroll to zoom. Press `1`, `3`, or `7` for front, right, or top views, and `5` to return to perspective. Hold `Ctrl` to multi-select or `Shift` to box-select.

## Common controls

| Action | Keys |
| --- | --- |
| New cube | N |
| Move, resize, rotate | V, S, R |
| Pivot, mirror | P, M |
| Duplicate, group | Ctrl+D, Ctrl+G |
| Undo, redo | Ctrl+Z, Ctrl+Y |

Numeric fields accept expressions (such as `+16` to raise selected panels by one block, or `8/2`), and scrolling over a field adjusts it in steps (hold `Shift` for finer steps or `Ctrl` for larger ones).

<tip>
Setting one edge to 0 creates a flat sheet that accepts stickers without blocking movement. Leave thickness on floors or steps.
</tip>

[Save or import a model](050_blueprints.md)
