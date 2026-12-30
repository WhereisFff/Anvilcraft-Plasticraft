---
navigation:
  title: "3D printing"
  icon: "anvilcraftplasticraft:plastic_3d_printing_component"
items:
  - anvilcraftplasticraft:plastic_3d_printing_component
---

# 3D printing

Right-click an idle chamber with a <ref item="anvilcraftplasticraft:plastic_3d_printing_component"/> to mount it on top and enclose the work area. Right-clicking the attachment opens the interface as well.

<recipe id="anvilcraftplasticraft:plastic_3d_printing_component"/>

![A finished stool inside the open printer](../../textures/printer.png)

The default print area is 32×32×32 pixels (X and Z from -8 to 24, Y from -15 to 17 in the editor). If a small model refuses to lock, press `Ctrl+A` and move it back inside the bounds.

Once locked, the printer gathers a full batch of melt and prints automatically. Remove the finished piece and let the doors close before starting the next. [Bottle caps](../005_products/050_caps.md) require printing.

## Expanding with Space Overcompressors

Place a <ref item="anvilcraft:space_overcompressor"/> in either resource slot to unlock the full 3×3×3 workspace (-16 to 32 on all axes). Oversized models print scaled down inside the chamber and expand back to full size as they pass out through the violet doorway light.

Placing one overcompressor in each resource slot ejects the finished piece directly as a dropped item. Overcompressors are reusable and only accepted in printing mode.

## Printing textured models in color

For models with imported textures, stock red, yellow, and blue melt of the same plastic to split the volume across all three primaries and keep the original colors, UVs, and animations.

With only two primaries available, the colors shift toward that pair; with fewer than two, the print falls back to bottom-up color layers. Untextured models always use the plastic's default finish.
