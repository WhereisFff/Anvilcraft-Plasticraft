---
navigation:
  title: "Collect the oil"
  icon: "anvilcraftplasticraft:plastic_oil_bucket"
items:
  - anvilcraftplasticraft:plastic_oil_bucket
  - minecraft:lapis_ore
  - minecraft:deepslate_lapis_ore
---

# Tap the second tower

Place the first tower directly on the large cauldron. Stack the second flush on top. Each tower has four outlets around its bottom rim. They share a reservoir, so use whichever is easiest to reach.

![A straight pipe leads out of the lower rim, then an elbow turns down to a tank](../../textures/outlet.png)

Run a straight pipe out from the port and turn the next pipe down. Place a <ref item="anvilcraft:fluid_tank"/> under the elbow so gravity carries the liquid into it.

- Use an empty bucket on the second tank to collect [plastic oil for catalysis](../003_plastic/000_catalysis.md).
- The first gives [high-heat fuel](030_essence.md) for a stronger jet.

## Vaporization and condensation

An ordinary jet vaporizes 5 mB per tick and an enhanced jet vaporizes 50 mB per tick. The inlet accepts the combined flow. With two enhanced jets heating experience fluid, the first layer condenses 50 mB per tick and the other 50 mB escapes through the open top.

High-heat fuel and plastic oil each condense back into the same volume of liquid on the first layer. That layer condenses up to 50 mB per tick in total. Each tower module stores multiple liquids in a shared 64 B tank and multiple vapors in a separate 64 B buffer. Pipes can extract a specific liquid.

Plasma jets convert crude oil essence directly into an equal volume of crude oil in the cauldron.

## If the tower stops

Check the top layer of liquid in the large cauldron. Only that layer vaporizes. Then check the outlets and tanks. Excess vapor escapes through an open roof and can catch fire.

If a solid block seals the top center, trapped vapor can put out the jets. Make room in the tanks, clear the outlet and restart the burners.

## Vapor environments

Vapor spreads in a cube centered one block above the Large Cauldron. If the center is blocked, the nearest open outlet becomes the center. A Condenser Tower vents excess vapor only above the top module. Capping the tower stores the excess. Reopening the top releases any vapor left after condensation.

| Escaping vapor | Coverage |
| ---: | ---: |
| Below 5 mB/t | None |
| 5 mB/t | 3×3×3 |
| 10 mB/t | 5×5×5 |
| 20 mB/t | 7×7×7 |
| 40 mB/t | 9×9×9 |
| 80 mB/t | 11×11×11 |

Each further doubling adds one block of radius. Effects are uniform throughout the cloud and do not consume vapor. Clouds of the same type merge. Where different clouds overlap, the faster source wins. Ties favor steam, then oil vapor, then experience vapor.

- Pale blue steam puts out fires, campfires, candles and burning entities.
- Amber vapor comes from crude oil, plastic oil or high-heat fuel. Flint and steel, fire charges and dropped fire starters can ignite it. Fire spreads faster, explosions have twice the power and plasma jets can rise 50% higher, from four tube layers to six by default.
- Yellow-green experience vapor multiplies each XP gain by a random factor between 1 and 2, most often 1.5. Employed adult villagers gain experience steadily, reaching master from novice in about 64 seconds.

## Lapis Lazuli Ore

Drop one blue Universal Plastic Granule onto stone or deepslate and let an anvil fall on it. The granule becomes embedded in the block. This first step works in ordinary air.

Place a lit Corrupted Beacon directly beneath the work in progress. Cover the workpiece with experience vapor and drop the anvil again to time warp it. Stone yields Lapis Lazuli Ore and deepslate yields Deepslate Lapis Lazuli Ore. Two ordinary jets heating experience fluid in an open cauldron can reach a workpiece two blocks to the side and one block above the outlet.

<row halign="center">
<recipe id="anvilcraftplasticraft:procedural_process/lapis_ore"/>
<recipe id="anvilcraftplasticraft:procedural_process/deepslate_lapis_ore"/>
</row>
