---
navigation:
  title: "3D printing"
  icon: "anvilcraftplasticraft:plastic_3d_printing_component"
items:
  - anvilcraftplasticraft:plastic_3d_printing_component
---

# 3D printing

Right-click an idle chamber with the <ref item="anvilcraftplasticraft:plastic_3d_printing_component"/>. It mounts on top and encloses the work area. You can open the controls from the attachment too.

<recipe id="anvilcraftplasticraft:plastic_3d_printing_component"/>

## Fit the print area

The default print area is 32×32×32 pixels. In the editor's coordinates, every edge of the model must fit within these limits.

| Axis | Min | Max |
| --- | ---: | ---: |
| X, Z | -8 | 24 |
| Y | -15 | 17 |

If a small model refuses to lock, press `Ctrl+A` to select all the parts and move the whole model into range.

![A finished stool inside the open printer](../../textures/printer.png)

Once locked, the printer waits for a full batch of melt and then prints automatically. Remove the product and let the doors close before starting another. This is the method for [bottle caps](../005_products/050_caps.md).

## Space Overcompressors

While printing, place a <ref item="anvilcraft:space_overcompressor"/> in either resource slot to use the full 3×3×3 block workspace. Each axis runs from -16 to 32 in the editor. A stack in one slot counts as one upgrade.

Models that already fit print as usual. Larger models print at a reduced scale and use the full amount of melt. As the product drops through the violet light, each part returns to full size while the rest stays small inside the chamber.

With an overcompressor in each slot, the finished product drops through the doors as an item. Overcompressors are reusable. Removing the printer leaves them in their slots for retrieval. Casting and imprinting do not accept them.

## Color printing

For textured models, stock enough melt for a complete print. If the print needs more than 16 B, refill the staging tank as the first batch moves into the printer. The printer splits the cost evenly across red, yellow and blue melt of the same plastic. All three preserve the original colors, UVs and animated frames. Colors with spare stock cover any rounding. A 250 mB print can use 84 mB of red, 83 mB of yellow and 83 mB of blue.

If only two primaries can each cover half, the printer shifts the texture toward red and yellow, red and blue, or yellow and blue. With fewer than two, the product uses layers of the actual melt drawn from the bottom up. Models without textures use the plastic’s default texture.
