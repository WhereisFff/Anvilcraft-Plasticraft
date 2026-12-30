---
navigation:
  title: "Casting"
  icon: "anvilcraft:giant_anvil"
---

# Cast and release

Casting fits models up to 48×48×48 pixels. Leave the top of the chamber clear and lay a 3×3 platform of crafting tables directly above the three-block-tall work area behind it.

<structure id="../../structures/casting_press.nbt"/>

## Choose the output

- Nine crafting tables leave a movable product standing in the work area.
- Swapping the center table for a <ref item="anvilcraft:space_overcompressor"/> drops the finished product as an item for collection.

## Filling the mold and multi-color pours

The melt tank holds 16 B of one plastic material independently of clay. Adding different colors of the same plastic stacks them from bottom to top, and casting draws from the bottom up to form layered multi-color products.

- Hover a color layer and click with an empty cursor to cap that color at its current amount (limits persist across draining and moving the chamber).
- Click a locked layer or its empty marker twice to unlock it.

Click the lower-left slot with clay balls (or `Shift`-click them in your inventory), add melt, and lock the model. The machine fills the mold in layers and pumps in melt.

![A full clay mold reaches the underside of the platform](../../textures/mold.png)

<warning>
Hover the lower-left tank and wait for a full batch before dropping a giant anvil onto the platform. A mold can release with as little as 250 mB, leaving the top half missing and potentially disabling container functions.
</warning>

Clay balls returned on release are collected automatically if left near the chamber.
