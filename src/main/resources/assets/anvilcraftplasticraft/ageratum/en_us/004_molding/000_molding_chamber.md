---
navigation:
  title: "Molding Chamber"
  icon: "anvilcraftplasticraft:plastic_molding_chamber"
items:
  - anvilcraftplasticraft:plastic_molding_chamber
---

# Plastic Molding Chamber

<recipe id="anvilcraftplasticraft:plastic_molding_chamber"/>

The chamber uses its model cubes for selection, preserving slanted edges and allowing the crosshair through gaps between cubes in both powered and unpowered appearances. The forming region behind it keeps the interaction bounds defined by the current production stage

Jade places the current state at the right of the name. The energy bar directly below shows the chamber power draw while the grid supplies it, with battery charge as the background. On battery power it shows stored FE and capacity. The forming method follows the energy bar, and the forming-region fluid group is labeled Current batch.

## Forming region

Place a <ref item="anvilcraftplasticraft:plastic_molding_chamber"/> and it reserves a 3x3x3 forming region behind the block — that is where your product shows up. Model coordinates use pixels: the ordinary workspace is 48x48x48px, with 16px per world block. A model may contain volumetric Cubes and zero-thickness planes

The two forming methods have different size gates. Casting accepts an outer span of at most 48px on every axis; 3D Printing is stricter and only accepts a model inside the 32x32x32px printing region, with 8px margins on the X/Z edges and a 1px bottom margin. An oversized model can still be loaded and edited, it just cannot be locked for processing

## Starting a cycle

Add at least one Cube in the editor, then lock the model. The moment you lock, the model and forming method for that cycle are settled, and the method is determined from the model and the structure above the chamber. If the model, material or structure falls short, the cycle does not waste clay, melt or power

Without a 3D Printing Component, an ordinary model uses Casting. Hold <ref item="anvilcraftplasticraft:plastic_3d_printing_component"/> and right-click any chamber face to install it exactly one block above, without Shift or opening the GUI. Once installed, every model switches to 3D Printing. The method is fixed when the cycle is locked and cannot switch midway

If the model does not meet the selected product type, there is a way out: place <ref item="anvilcraft:multiphase_transcendium"/> in the resource slot and the chamber processes it as that type instead of rejecting the cycle. It cannot bypass the Casting or Printing size limit, and one is consumed per cycle only when the type actually needs overriding

## Printing wallpaper and stickers

Hold a <ref item="anvilcraftplasticraft:plastic_imprinting_component"/> and right-click the chamber to install it. The chamber makes stickers by default. You can switch to wallpaper before drawing on the 48×48 canvas. The buffered melt supplies its base color, and dyes unlock additional shades. The component keeps its dyes when removed. Reinstall it to use those colors again. The open printing platform behind the chamber lets you watch the process from its base.

Each colored pixel uses 1 mB of melt, and transparent pixels use none. The roller reveals the pattern row by row. After the roller lifts and retracts, purple light rises from the platform, the pattern fades to white, and the finished item ejects from the front of the printing component. A cycle takes about three seconds. The pattern and dyes stay locked during printing. Removing the component or obstructing the production area interrupts the cycle and retains the draft. The melt used for that cycle is spent.

Stickers and wallpaper snap to a 16×16 pixel grid on block faces. Hold `Ctrl` for free placement. Hold `Alt` to pin the preview while moving the crosshair. Releasing `Alt` keeps the offset from the crosshair. Hold `Alt` and scroll to rotate 90° per notch. The translucent preview shows what will stick. Red means you cannot place it here.

Right-click the surface of a free-moving or bonded plastic entity with a patterned sticker. Sloped and zero-thickness faces also accept stickers. Each sticker clips to the valid surface in the selected plane and stays on a single entity. Grid snapping, `Ctrl` for free placement, and `Alt` to pin the preview also work on entities. The offset follows the selected surface.

The painted parts of a new sticker replace the older sticker artwork facing the same way on the same plane, on blocks and plastic entities. Transparent holes leave the older artwork visible. Apply wallpaper to blocks, with each sheet covering its own area. Stickers can be layered over the front of wallpaper and leave the wallpaper underneath intact.

Right-click a printed sheet with an axe to peel off all of its remaining pieces at the cost of one durability point. The parts of older stickers removed by an overlap stay gone after you peel off the top sticker. Stickers follow a plastic entity through movement, rotation, and bonding. Picking up the product with an anvil hammer or breaking it for drops preserves its stickers for the next placement. In Creative mode, middle-clicking copies the stickers with the product, with or without `Ctrl`.

## Related

- [Edit, import and save models](010_model_editor_and_import.md)
- [Cast and print](020_casting_and_printing.md)
- [Production modes, platform and logistics](030_production_modes.md)
