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

The print area is 32×32×32 pixels. In the editor's coordinates, every edge of the model must fit within these limits.

| Axis | Min | Max |
| --- | ---: | ---: |
| X, Z | -8 | 24 |
| Y | -15 | 17 |

If a small model refuses to lock, press `Ctrl+A` to select all the parts and move the whole model into range.

![A finished stool inside the open printer](../../textures/printer.png)

Once locked, the printer waits for a full batch of melt and then prints automatically. Remove the product and let the doors close before starting another. This is the method for [bottle caps](../005_products/050_caps.md).
