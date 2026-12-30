---
navigation:
  title: "Production"
  icon: "anvilcraft:spacetime_supercomputer"
---

# Run a production line

Use the roller at lower left to decide when the next piece starts.

- **Single processing**: makes one piece and unlocks so you can keep editing.
- **Redstone control** (default): starts one cycle on a redstone pulse while idle; a steady signal does not repeat.
- **Continuous processing**: keeps preparing batches of the current design as finished pieces are cleared (casting still needs an anvil drop each round).

## Supplies and speed

[Check melt and clay costs for the examples](../005_products/060_supplies.md)

Pipe melt into the bottom of the chamber and feed clay balls or upgrades through the sides. Right-click an empty resource slot with an empty cursor to set a filter, and scroll to adjust its limit. Drain old melt before switching plastic materials (or returning to a pure single color).

<row halign="center">
<item id="anvilcraft:capacitor" showText="false"/>
<item id="anvilcraft:supercapacitor" showText="false"/>
<item id="anvilcraft:spacetime_supercomputer" showText="false"/>
</row>

A spacetime supercomputer in one resource slot gives 4× speed; one in each slot reaches 16× (stacking them in a single slot stays at 4×).

## Common wait states

- **Waiting for clay**: add enough clay balls for casting, or raise the clay slot limit.
- **Waiting for Space Overcompressor**: the model exceeds the default print bounds and needs a Space Overcompressor in a resource slot.
- **Blocked area**: clear players, drops, and completed prints from the work area.
- **Waiting for power**: supply 256 kW from the grid or insert a charged capacitor.
- **Ready**: the mold is ready; verify the melt batch and drop a giant anvil onto the [platform](020_casting.md).
