---
navigation:
  title: "Blueprints"
  icon: "anvilcraft:structure_disk"
---

# Model blueprints

Place a <ref item="anvilcraft:structure_disk"/> in the slot on the right. Use the down arrow to save the model to the disk and the shared library. Insert the disk into another chamber and click the up arrow to load it.

![Load above, save below, library to the right](../../textures/disk.png)

<warning>
Structures, molding models and imprint patterns use the same disks. Check the contents before confirming an overwrite.
</warning>

## Share a blueprint

Insert a blank disk and click the colored cube on the right to open the library. Left-click a blueprint to write it to the disk. Click the up arrow to load it. Deleting a shared blueprint leaves existing disk copies intact.

## Import a file

1. In the library, hold `Shift` and click the folder button to open the import directory.
2. Add a Minecraft Java model (`.json`) or Blockbench model (`.bbmodel`). Return to the game and click the folder button to refresh.
3. Check the files, sharing destination and any proposed shift in position before confirming.

Each source file can be up to 8 MiB with up to 1,024 cubes and 256 groups per model. Each batch accepts up to eight models totaling 512 KiB. Refresh again to import the rest.

Face UVs, box UVs and animated textures travel with the blueprint. Embed PNGs in Blockbench or place them next to the model. Java models can use active resource packs or `assets/<namespace>/textures/` inside the import directory. Keep each `.png.mcmeta` beside its PNG. Confirming shares the textures with the model. Source files stay on this device.

A model can use up to 64 images with 1,048,576 pixels across all frames and 256 KiB of compressed texture data. Each frame can be up to 1,024 pixels wide and tall. Missing textures leave the geometry intact and use the plastic’s default finish.

Load the imported model from the library as above. Check size and orientation before [choosing a process](index.md).
