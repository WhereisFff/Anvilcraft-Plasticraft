---
navigation:
  title: "Crates and tanks"
  icon: "anvilcraftplasticraft:clear_plastic"
---

# Crates and tanks

Make a 16-pixel hollow cube with 1-pixel walls (14×14×14 inside). Depending on the selected type, this shell becomes a 16-bucket tank or a crate with 5,488 units of storage.

![A molded orange plastic crate next to a clear plastic tank holding liquid](../../textures/storage_products.png)

## Seal all six panels

Start with 16×1×16 top and bottom plates, add 16×14×1 front and back walls, and close the sides with two 1×14×14 panels. The full shell takes 338 mB of melt.

All six sides must be sealed and the interior must make up at least half the total volume. Check seams and wall thickness if the model refuses to lock.

## Capacity rules

- **Crates**: 2 units per cubic pixel inside (64-stack items take 1 unit, 16-stack items take 4, unstackable items take 64).
- **Tanks**: 1 bucket per 171 cubic pixels inside; multiple liquids share capacity via buckets or pipes, and clear plastic shows the liquid level.

Crates can also be opened directly inside your inventory and linked to terminals; see [Portable use](005_portable_use.md).
