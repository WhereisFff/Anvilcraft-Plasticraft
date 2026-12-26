---
navigation:
  title: "Shared Movable-Product Rules"
  icon: "anvilcraftplasticraft:universal_plastic"
---

# Shared Movable-Product Rules

Both 16x16x14px products cooled from melt in the world and products made in the molding chamber can move. Crates, tanks, anvils, trays, and seats all retain the properties of their material.

## Creative inventory

Each plastic material gets its own labeled section in the Plasticraft creative tab. Its banner starts on a new row and shows a material tooltip on hover. Each section holds a melt bucket, granules, a standard 16x16x16px block, a crate, a tank, an anvil, a tray, a seat, and a bottle cap.

16-color items are folded into one representative slot by default, so the tab stays readable. Right-click that slot to open the 16-color picker; click a material banner to expand every color-capable slot in the section, and click it again to fold it back. The client configuration controls the initial state, and disabling folding starts with all sixteen colors visible

## Seats

Select Seat in the molding chamber to cast a seat or use the 3D Printing Component to print one. The creative tab includes a chair with a backrest in each of the five materials. For a custom design, leave a flat area for riders. Make it wider to fit a hoglin or longer to seat several riders on a bench.

Right-click where you want to sit and press Sneak to get up. Nearby mobs can board from the side, stand on the seat, or get picked up by a falling seat. Water touching the seat or a rider makes them dismount immediately.

## Placement and recovery

Hold Alt while holding a plastic product to open the orientation wheel. Scroll through the six faces and pick one of four turns per face. Release Alt over an option to lock that world orientation for the whole stack. The product still sits against the surface you click, and its inventory icon follows your view. Hold Shift before pressing Alt to open the inventory balancing wheel for a crate that acts as a terminal.

The client Placement Preview Mode setting selects Outline, Ghost or Off, with separate opacity controls. Previews cover the molding chamber and its workspace, condenser towers, 3D printing components and all plastic entities. Entity previews use the actual shape, color and orientation, with red outlines when blocked. Aim at ordinary plastic to preview placement and right-click to place an item. Crates, anvils with menus, and cauldrons respond to their own interactions first. Sneak and right-click to place against their surface.

All six faces of a plastic product can support attachments, including parts that extend beyond a bonded product’s anchor cell. Lay dust or rails on top, mount a lever, ladder, or wall torch on a side, or hang a lantern underneath. The collision faces must cover a full cell in one plane. Steps at different heights count separately. An offset of up to 1/16 of a block along each axis is allowed. Attachments drop when moving, rotating, or retrieving the product leaves them without support.

AnvilCraft redstone wire can attach to any full face, wrap around an edge, and climb a full side to reach the top. Use a wire item on the support face again to edit an existing wire. A button or lever mounted on a conductive full block of plastic can power wire attached to another face.

- Products are entities, so gravity, buoyancy, pushing and sliding rails all apply
- Let a product land on your head to carry it while walking or flying in Creative mode. A seat brings its passenger along. When you descend, the product falls behind. Dive and veer sideways to slip out from under it. The product keeps moving in its original direction for a while.
- Right-click a movable plastic entity with a <ref item="minecraft:lead"/> and walk away. Once the lead pulls tight, the product follows you. You can also pull a group of glued products together. Right-click the tethered product again to release it.
- Sneak-use a Magnet or a Multitool in Magnet mode to magnetize a product. Faint red and blue marks appear on its corners. Repeat to demagnetize it
- Click any of the six block faces to place one, with four in-face turns per face for 24 orientations; hold an Anvil Hammer use to adjust the orientation wheel
- Sneak-use any Anvil Hammer to retrieve a product; model, material, color, magnetism and container contents are all preserved, while the orientation is chosen again when placing it
- In Creative Mode, middle-click to pick an empty product with its original material, color, magnetization and shape. Ctrl + middle-click also copies contents and saved settings. A copied plastic cauldron has its own items and fluids, so taking them out leaves the original intact
- High-Viscosity Resin can bond products to blocks or to other products; pistons and sliding rails move a bonded group as one
- Products follow the movement rules of Resin Blocks, Slime Blocks and Honey Blocks; one bonded group counts as one position against the piston push limit
- When piston movement finishes, a Resin Block, High-Viscosity Resin Block or Slime Block occupying a product's former space launches it in the movement direction at an initial speed of 1 block per game tick; Honey Blocks, ordinary blocks and side adhesion do not add this launch

The real shape is what you stand on, push, select and collide with — what you see is what you touch. Zero-thickness planes are the exception: they can be selected and retrieved, but they neither support nor block entities

The crosshair can pass through gaps between solid parts of the model, and the selection outline preserves slanted edges. Products bonded into blocks use the same selection behavior, while attached interactive tray components remain selectable. Complex models may initially show a simplified outline before their merged edges are ready; exceptionally complex outlines remain simplified without changing physical collisions

If a bonded product extends more than 2 blocks beyond any face of its anchor block, it retains the compatibility selection bounds while its outline still follows the product geometry

Dropped items settle on the real slope just like mobs; entering empty space inside its bounding box does not trigger escape jitter. Arrows, snowballs and other projectiles hit the real surface of products, passing through empty corners and holes inside their bounding boxes. This also applies after products become blocks, including portions extending outside their anchor cells; ordinary blocks behind empty corners still stop projectiles

## Redstone

The redstone rule is blunt: only a non-transparent plastic block or product whose model fills exactly 16px along X, Y and Z receives and conducts redstone like a vanilla solid block. The ordinary 16x16x16px plastic block qualifies; Clear and Elastic Plastic stay non-conductive like glass even when they fill a full block, and neither the 16x16x14px world-cooled product nor any other model with a non-16px axis conducts

Redstone components mounted on a tray are exempt from all of this and keep their own vanilla behavior; see [Redstone Trays](040_plastic_components.md)

Material abilities are listed in [Material Comparison](000_material_comparison.md); how much melt a product costs and how casting differs from printing are covered by [Casting and 3D Printing](../004_molding/020_casting_and_printing.md)
