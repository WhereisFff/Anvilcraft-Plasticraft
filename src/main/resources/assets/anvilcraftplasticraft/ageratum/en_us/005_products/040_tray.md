---
navigation:
  title: "Redstone tray"
  icon: "anvilcraft:pulse_generator"
---

# Move a circuit

Choose **Tray** and make a panel with a flat top and bottom, at most 4 pixels thick. Each 16×16 cell holds one component, up to nine in all.

![A three-cell tray carrying redstone components](../../textures/tray.png)

## Try a row of three

Use [casting](../004_molding/020_casting.md). Enter `-16, 0, 0` for position and `48, 2, 16` for size. This tray takes 384 mB of melt.

1. Right-click the first cell with a lever. Add a repeater to each of the next two cells, both pointing away from the lever.
2. Put a redstone lamp at the far end and flip the lever. The outputs move and turn with the tray.
3. Sneak and right-click a component with an empty hand to remove it.

Comparators, redstone torches, pressure plates, pulse generators and item detectors fit too.

## Configure components in your inventory

Right-click a tray in your inventory to adjust pulse generators, advanced comparators and item detectors. A single configurable component opens directly. With several, each settings window connects to its mounting point in a preview of the tray.

Drag the preview to move the group, or drag one window on its own. Right-click a connection point to close that window and click the point again to reopen it. The tray keeps the settings when you place it back in the world.

<tip>
For a plastic block that conducts redstone, make a 16×16×16 cube from universal, engineering or heat-resistant plastic. Clear and elastic plastic do not conduct.
</tip>
