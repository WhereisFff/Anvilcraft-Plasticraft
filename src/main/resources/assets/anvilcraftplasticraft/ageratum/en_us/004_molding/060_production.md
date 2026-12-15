---
navigation:
  title: "Production"
  icon: "anvilcraft:spacetime_supercomputer"
---

# Run a production line

Use the roller at the lower left to choose when the next piece starts.

- **Single processing** makes one piece, then returns to editing.
- **Redstone control** is the default. Pulse the idle machine once per cycle. A steady signal only starts one cycle.
- **Continuous processing** repeats the current design. Remove each product to make room. Casting still needs an anvil strike each time.

## Supplies and speed

[Check the melt and clay costs of the examples](../005_products/060_supplies.md).

Pipe melt into the bottom of the chamber and feed clay balls and other items through the sides. Right-click an empty resource slot with an empty cursor to set a filter. Scroll over the slot to change its limit. Drain old melt before changing material or color.

<row halign="center">
<item id="anvilcraft:capacitor" showText="false"/>
<item id="anvilcraft:supercapacitor" showText="false"/>
<item id="anvilcraft:spacetime_supercomputer" showText="false"/>
</row>

A spacetime supercomputer in one resource slot gives 4× speed. One in each slot gives 16×. Stacking both in one slot still gives 4×.

## What is it waiting for?

- **Clay** shares space with the melt buffer. Drain some melt if clay will not fit.
- **Blocked area** means players, drops or products may be in the way. Clear the area and remove completed prints.
- **Power** can come from the grid or a charged capacitor.
- **Ready** means the mold is prepared. Check the amount of melt and drop the giant anvil onto the [platform](020_casting.md).
