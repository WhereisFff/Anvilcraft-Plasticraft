---
navigation:
  title: "Plastic chutes"
  icon: "anvilcraft:chute"
---

# Plastic chutes

A six-port chute can draw iron ingots from three barrels, split them between two chests, and send the surplus to a third chest.

## Build a straight tube

Select the chute icon on the left of the [molding chamber](../004_molding/index.md). Make four walls and leave both ends open. This tube is one block long, 12 pixels wide, and has an 8-pixel bore.

| Wall | Position X, Y, Z | Size X, Y, Z |
| --- | --- | --- |
| Front | 2, 0, 2 | 12, 16, 2 |
| Back | 2, 0, 12 | 12, 16, 2 |
| Left | 2, 0, 4 | 2, 16, 8 |
| Right | 12, 0, 4 | 2, 16, 8 |

Bends and branches work as long as the passage links at least two openings. Leave a rim around each opening. When Multiphase Transcendium or Creative mode overrides the shape check, a solid model gets ports at the top and bottom of its bounding box.

## Connect containers

Face an input toward a chest, barrel, or container minecart. A gap of up to one pixel (1/16 block) still connects. An outlet facing open space ejects items.

An open input collects items whose centers line up with the opening up to one block away. Connecting a chest or barrel stops pickup in front of that input. The chute still collects items caught inside the passage. Items resting against the outside wall or on the rim stay in place.

Gravity determines height. Ports above the midpoint between the highest and lowest openings are inputs. Ports at or below it are outputs. Higher inputs and lower outputs go first. If every opening is at the same height, magnetize the chute to start it.

## Set an overflow

Sneak and right-click the chute with a magnet, open the chute, and click the direction button at the top right. Click a square on the model to open the settings for that port. Click its button to cycle between input, output, and overflow. Magnetic chutes can move items horizontally or uphill.

Once magnetized, a straight chute shows the flow direction in the middle. A branched chute shows it on each branch. Blue arrows point in and red arrows point out. A short bar behind a red arrow marks overflow.

Each cycle sends the contents of the nine buffer slots, then draws up to one stack per input. On the next cycle, compatible items merge and split evenly between regular outputs, up to one stack per port. Only the excess goes to overflow. Anything still blocked stays in the buffer.

With three inputs, two outputs and one overflow, three stacks of ingots send one stack to each destination. Two inputs holding 17 and 14 ingots give the regular outputs 16 and 15, leaving the overflow empty.

## Filters and redstone

Right-click the chute in the world or [in your inventory](005_portable_use.md). Enabling filtering records the current items. Place an item or a filter in an empty slot to set its filter. Shift-click an empty slot to toggle it. Scroll to adjust a slot limit or hold `Shift` to change it by five.

Right-click with a disk to copy filter settings. Hold the saved disk in your off hand to apply those settings when placing a chute. Redstone power pauses transfer. A comparator facing the chute reads the number of occupied slots, including after you glue it in place. Disabled slots also count when filtering is off.
