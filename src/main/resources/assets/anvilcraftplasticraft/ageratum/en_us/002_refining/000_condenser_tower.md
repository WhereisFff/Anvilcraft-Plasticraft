---
navigation:
  title: "Condenser Tower"
  icon: "anvilcraftplasticraft:condenser_tower"
items:
  - anvilcraftplasticraft:condenser_tower
  - anvilcraftplasticraft:high_heat_fuel_bucket
  - anvilcraftplasticraft:plastic_oil_bucket
  - anvilcraftplasticraft:crude_oil_acid_bucket
---

# Condenser Tower

Targeting any tower part highlights the precise model outline of the entire 3x3x3 module, while the crosshair can still pass through model gaps. Hits belong to the actual targeted cell, keeping the four lower fluid ports distinct

<row halign="center">
<recipe id="anvilcraftplasticraft:multiblock/condenser_tower"/>
<recipe id="anvilcraftplasticraft:multiblock_conversion/condenser_tower"/>
</row>

One module requires 4 High-Viscosity Resin Blocks, 4 Straight Pipes, 8 Cut Brass Pillars, 8 Glass blocks, and 2 Copper Trapdoors, arranged from bottom to top

- Bottom: resin blocks in the corners, outward-facing horizontal pipes at the four edge centers, and a bottom-half copper trapdoor in the center
- Middle: vertical brass pillars in the corners, glass at the four edge centers, and air in the center
- Top: vertical brass pillars in the corners, glass at the four edge centers, and a top-half copper trapdoor in the center

Both trapdoors must be closed and face north, and neither the pipes nor the trapdoors may be waterlogged. The whole structure can be rotated horizontally. Pipe end caps and check valves are optional

Place a 3x3 layer of crafting tables directly above the structure and drop a Giant Anvil onto it to convert the structure into a tower in place. Replace the center crafting table with a Space Overcompressor to consume the structure and produce one Condenser Tower item instead

One Condenser Tower module takes up 3x3x3 blocks and stacks straight onto a Large Cauldron. Every layer comes with its own 64B condensate tank, 64B gas buffer, and four output-only ports

A tower stack supports up to five contiguous layers. Crude-oil separation uses the first three, water, experience, high-heat fuel and plastic oil use only the first, and anything you stack above that is just scenery

## Vaporization rate

You can build a four-block-tall tungsten tube flush against the bottom of a Large Cauldron. Enclose all four sides of each layer and both normal and enhanced jets will heat all four layers, with no gap needed.

Fit a PigeonPlus nozzle to a large cauldron and ignite high-heat fuel with liquid oxygen. The white hydrogen plume uses 800 mB of fuel and 500 mB of oxygen every 20 ticks. Hold a falling anvil in stasis at the center of the jet. One nozzle adds 3 m/gt each tick, reaching 300 m/gt in five seconds from rest.

Each ordinary jet vaporizes 5 mB per tick and each enhanced jet vaporizes 50 mB per tick. The entire tower shares one 50 mB per tick inlet. Above that rate, backpressure keeps the excess liquid in the cauldron while the jets keep running.

High-heat fuel and plastic oil each condense back into the same volume of liquid on the first layer. That layer condenses up to 50 mB per tick in total. Each tower module stores multiple liquids in a shared 64 B tank and multiple vapors in a separate 64 B buffer. Pipes can extract a specific liquid.

Plasma jets convert crude oil essence directly into an equal volume of crude oil in the cauldron.

An enhanced jet uses 10 mB of continuously supplied high-heat fuel per tick.

- A High-Heat Fuel Cauldron consumes one 250 mB layer for 50 ticks of enhanced jet operation. Once lit, it can restart on the remaining fuel when heating resumes. Pipes cannot extract a spent layer. Other ignited fluid containers supply fuel continuously

Worth mentioning: High-Heat Fuel is ignitable itself, and its fire deals twice the damage of ordinary fuel fire

## Crude-oil separation

In JEI, hover over a High-Heat Fuel Bucket, Plastic Oil Bucket, or Crude Oil Essence Bucket and press the recipe key (R by default) to view its condensation recipe. The page shows the actual fluid amount processed per operation

Gaseous crude oil rises through the tower on its own, and the first three layers separate each 50mB batch exactly:

| Layer | Input | Output |
| --- | ---: | ---: |
| First | 10mB gaseous crude oil | 10mB <ref item="anvilcraftplasticraft:high_heat_fuel_bucket"/> |
| Second | 30mB gaseous crude oil | 30mB <ref item="anvilcraftplasticraft:plastic_oil_bucket"/> |
| Third | 10mB gaseous crude oil | 10mB <ref item="anvilcraftplasticraft:crude_oil_acid_bucket"/> |

Combine 1 B of crude oil essence with 1 B of high-heat fuel or plastic oil to get 5 B of that liquid, a net gain of 4 B.

<row halign="center">
<recipe id="anvilcraftplasticraft:fluid_mixing/high_heat_fuel_enrichment"/>
<recipe id="anvilcraftplasticraft:fluid_mixing/plastic_oil_enrichment"/>
</row>

## Water and experience

The first layer handles these two jobs on the side:

| Input | Output |
| ---: | ---: |
| 50mB gaseous water | 50mB water |
| 50mB gaseous experience | 50mB experience fluid |

Gaseous experience nobody caught drifts out, and players or employed adult villagers within three blocks horizontally and three blocks above an open outlet can absorb it. Without a tower, every open Large Cauldron outlet emits it; with a tower, only the highest layer's open center outlet does, so standing underneath the tower gets you nothing. You gain 1 experience point per 10mB, while a villager advances from novice to master after absorbing 64B; multiple targets split the gas equally

Escaping water vapor helpfully extinguishes flames, campfires, candles, and burning entities in the same area. Crude-oil vapor does the opposite: it gathers into a temporary cloud that can be ignited

## Vapor backpressure

With the top open, vapor can pass a full middle layer and escape from the top. If a full block seals the top-center outlet, vaporization stops when any layer has a full gas buffer and cannot store the next full batch of condensate

The second layer produces 30 mB of Plastic Oil per batch. With the gas buffer full and only 10 mB of liquid space left, drain at least 20 mB of Plastic Oil to resume condensation

Without a Condenser Tower, covering all 3x3 outlets above a Large Cauldron does the same thing. Backpressure also removes and extinguishes active jets, so after clearing the obstruction and draining the tower you still have to rebuild the jets to resume processing
