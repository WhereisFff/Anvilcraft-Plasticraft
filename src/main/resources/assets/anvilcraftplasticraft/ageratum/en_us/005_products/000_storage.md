---
navigation:
  title: "Crates and tanks"
  icon: "anvilcraftplasticraft:clear_plastic"
---

# Crates and tanks

Make a hollow box 16 pixels across with walls 1 pixel thick. Its inner edges measure 14 pixels. The same model makes a 16-bucket tank or a crate with 5,488 units of storage.

![Six panels enclosing a hollow box, with a cutaway](../../textures/shell.png)

## Fit the six panels

Start with a 16×1×16 base and lid. Fit two 16×14×1 walls between them at the front and back. Close the sides with two 1×14×14 panels. The complete shell takes 338 mB of melt.

Seal all six sides. Keep the inside empty and leave at least half the volume hollow. Check the seams and wall thickness if the model refuses to lock.

## Storage capacity

- **Crates** hold 2 units per cubic pixel of space inside. Items that stack to 64 cost 1 unit each. Those that stack to 16 cost 4 each. Unstackable items cost 64.
- **Tanks** hold a bucket for every 171 cubic pixels inside. Fluids share the total capacity. Use buckets or pipes to transfer them. Clear plastic lets you see the liquid level.

## Opening crates and restocking

Right-click a crate with an empty cursor, then put one terminal in the slot below the scrollbar. Regular storage slots reject terminals. A crate in your inventory or leggings pocket supplies recipe transfers and restocks your hand while a terminal is installed. Removing the terminal leaves the crate usable on its own.

The window combines local items with the linked inventory. Local terminals look for a nearby large crate, shulker terminals prefer a carried shulker container, and hyperdimension terminals use their bound station. Linked items take up no crate space. Withdrawing or crafting consumes them directly from their source. Deposits still go into the crate.

Right-click a crate marked with a plus to deposit the items on your cursor. With an empty cursor, right-click a crate in any container slot, including a leggings pocket or an ender chest, to open it above the current screen. Drag an empty area to move the window or an edge to resize it. The crate remembers its position and size. Right-click the framed crate again to close it.

With both a container and a crate open, click the one you want to fill, then Shift-click items in your inventory. Left-click the framed crate to focus its window again.

While the crate has focus, hold Shift and drag the left mouse button across inventory slots to deposit stacks or across crate slots to withdraw them. Alt-click or Shift-double-click an inventory item to deposit all matching items. The bulk action follows your AnvilCraft storage settings, so you can also bind it to Space.

Esc closes the focused window. The inventory key also closes it unless you are typing in a text box. Click the original screen first to close both together. If the window is off screen, left-click the framed crate and press Esc to close just that window.
