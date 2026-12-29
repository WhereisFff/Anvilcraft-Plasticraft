---
navigation:
  title: "Casting and 3D Printing"
  icon: "anvilcraftplasticraft:plastic_3d_printing_component"
items:
  - anvilcraftplasticraft:plastic_3d_printing_component
---

# Casting and 3D Printing

<recipe id="anvilcraftplasticraft:plastic_3d_printing_component"/>

## Power

The chamber uses AnvilCraft grid power, draws a fixed 256kW while working and stores up to 160,000,000FE. A grid disconnect does not stop it right away — it keeps burning its stored FE, and when the FE runs out the current step pauses without losing the model, clay, melt or progress

The recipe accepts a charged or empty Super Capacitor, and the chamber inherits its energy. Its resource slot also takes a charged Capacitor or Super Capacitor for 8,000,000FE or 160,000,000FE respectively and hands the empty item back. A capacitor is consumed only when the chamber has room for its full charge, so nothing goes to waste

## Melt and batch size

The melt tank holds 16 B independently of the clay slot. All colors must use the same plastic. The first color settles at the bottom. Adding more of a color fills its existing layer.

Hover over a layer and left- or right-click with an empty cursor to cap that color at its current amount. For example, add 8 B of red universal plastic, lock it, then add 8 B of blue universal plastic. The limit survives draining and replacing the chamber. Click a locked layer or its empty color marker twice to unlock it.

Casting draws melt from the bottom up. Mixed-color products have a layer for each color used. The volume of each layer follows the amount consumed.

Both resource slots work at once. They can discharge two capacitors or empty two melt containers in the same tick when the chamber has room for both. Note that the casting batch and printing component have their own separate storage and do not share this capacity. The base pump rate is 250 mB/gt.

A Spacetime Supercomputer speeds up casting, printing, and imprinting. A stack of any size in one slot gives 4× speed. Putting one in each slot gives 16× speed and raises the pump rate to 4000 mB/gt.

The arithmetic is easy: one complete product needs 1mB of melt for every 4 cubic pixels, rounded up, with a minimum batch of 250mB

The printing component holds 8,192 mB of melt, or 27,648 mB with a Space Overcompressor. Printing starts once the component has enough melt for one product and consumes up to 1 mB per tick at normal speed.

## Casting clay

Casting fills the mold with clay first: one clay ball for every 1024 empty cubic pixels in the forming space, rounded up. The ordinary 48x48x48px workspace needs at most 108 clay balls. Cavities need clay too, and zero-thickness Cubes will not save you any

After locking, clay filling takes 12 gt at normal speed and completes the 3x3 mold in three layers. If the next layer lacks clay or power, the chamber stops before it and takes no partial layer

## Short batches and complete printing

Running low on melt still ships something, just half of it. Casting can start with 250mB in the batch: the available melt forms 4 cubic pixels per mB from the model's lowest Y upward, the paid lower section keeps its original shape, and the upper section is omitted. A model of at most 1000 cubic pixels is therefore complete at the minimum 250mB

3D Printing never makes a partial product. It first pumps the complete amount into the component, then prints the complete model pixel by pixel

## Printing component

The printing component uses its model cubes for outlines and precise selection, including the screen and eyes shown while powered. The crosshair can pass through gaps between its cubes

Hold a <ref item="anvilcraftplasticraft:plastic_3d_printing_component"/> and right-click any face of a chamber without one to install it exactly one block above. No Shift is needed, and this click does not open the GUI. If the space above is obstructed, installation fails without consuming the item. Installing it selects 3D Printing; right-clicking the component also opens the chamber

Printing normally produces a plastic entity without clay, a crafting platform or a giant anvil. For casting, see [Production modes, platform and logistics](030_production_modes.md).

## Space Overcompressors

While printing, place a <ref item="anvilcraft:space_overcompressor"/> in either resource slot to use the full 3×3×3 block workspace. Each axis runs from -16 to 32 in the editor. A stack in one slot counts as one upgrade.

Models that already fit print as usual. Larger models print at a reduced scale and use the full amount of melt. As the product drops through the violet light, each part returns to full size while the rest stays small inside the chamber.

With an overcompressor in each slot, the finished product drops through the doors as an item. Overcompressors are reusable. Removing the printer leaves them in their slots for retrieval. Casting and imprinting do not accept them.

## Color printing

For textured models, stock enough melt for a complete print. If the print needs more than 16 B, refill the staging tank as the first batch moves into the printer. The printer splits the cost evenly across red, yellow and blue melt of the same plastic. All three preserve the original colors, UVs and animated frames. Colors with spare stock cover any rounding. A 250 mB print can use 84 mB of red, 83 mB of yellow and 83 mB of blue.

If only two primaries can each cover half, the printer shifts the texture toward red and yellow, red and blue, or yellow and blue. With fewer than two, the product uses layers of the actual melt drawn from the bottom up. Models without textures use the plastic’s default texture.
