---
navigation:
  title: "Blueprints"
  icon: "anvilcraft:structure_disk"
---

# Model blueprints

Place a <ref item="anvilcraft:structure_disk"/> in the slot on the right. Click the down arrow to save the current model to the disk and shared library, or insert a written disk into another chamber and click the up arrow to load it.

![Load above, save below, library to the right](../../textures/disk.png)

<warning>
Structures, molding models, and imprint patterns share the same disk item. Check what is stored before overwriting.
</warning>

## Shared library

Insert a blank disk and click the colored cube on the right to open the library. Left-click a blueprint to write it to the disk, then click the up arrow to load it. Deleting a shared blueprint keeps existing disk copies intact.

## Importing files

1. Hold `Shift` and click the folder button in the library to open the import folder.
2. Drop in Minecraft Java models (`.json`) or Blockbench models (`.bbmodel`), then click the folder button in-game to refresh.
3. Review the file names, destination, and suggested offset before confirming.

Imports preserve face UVs, box UVs, and animated textures. Embed PNGs in Blockbench or place them beside the model; Java models read from active resource packs or `assets/<namespace>/textures/` inside the import folder, with `.png.mcmeta` files next to their PNGs. Missing textures fall back to the plastic's default finish.

Write the imported blueprint to a disk, load it into the chamber, and check size and facing before [choosing a process](index.md).
