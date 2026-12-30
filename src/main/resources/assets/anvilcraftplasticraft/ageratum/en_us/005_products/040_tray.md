---
navigation:
  title: "Redstone tray"
  icon: "anvilcraft:pulse_generator"
---

# Move a circuit

Choose **Tray** and make a panel with flat top and bottom faces at most 4 pixels thick. Each 16×16 cell holds one component, up to nine in total.

![A three-cell tray carrying redstone components](../../textures/tray.png)

## Try a row of three

Enter `-16, 0, 0` for position and `48, 2, 16` for size (384 mB of melt; use [casting](../004_molding/020_casting.md) or 3D printing with a Space Overcompressor).

1. Right-click the first cell with a lever, then place two repeaters pointing away from it in the remaining cells.
2. Set a redstone lamp at the end and flip the lever; moving or rotating the tray rotates its output with it.
3. Sneak and right-click a component with an empty hand to remove it.

Trays also accept comparators, advanced comparators, redstone torches, buttons, pressure plates, daylight detectors, pulse generators, and item detectors. Configurable components can be tuned inside your inventory; see [Portable use](005_portable_use.md).

<tip>
For a plastic block that conducts redstone like a solid block, make a 16×16×16 cube from universal, engineering, or heat-resistant plastic. Clear and elastic plastic do not conduct.
</tip>
