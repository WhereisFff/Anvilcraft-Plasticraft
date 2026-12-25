---
navigation:
  title: "Collect the oil"
  icon: "anvilcraftplasticraft:plastic_oil_bucket"
items:
  - anvilcraftplasticraft:plastic_oil_bucket
---

# Tap the second tower

Place the first tower directly on the large cauldron. Stack the second flush on top. Each tower has four outlets around its bottom rim. They share a reservoir, so use whichever is easiest to reach.

![A straight pipe leads out of the lower rim, then an elbow turns down to a tank](../../textures/outlet.png)

Run a straight pipe out from the port and turn the next pipe down. Place a <ref item="anvilcraft:fluid_tank"/> under the elbow so gravity carries the liquid into it.

- Use an empty bucket on the second tank to collect [plastic oil for catalysis](../003_plastic/000_catalysis.md).
- The first gives [high-heat fuel](030_essence.md) for a stronger jet.

## Vaporization and condensation

Each ordinary jet vaporizes 5 mB per tick and each enhanced jet vaporizes 50 mB per tick. The entire tower shares one 50 mB per tick inlet. Above that rate, backpressure keeps the excess liquid in the cauldron while the jets keep running.

High-heat fuel and plastic oil each condense back into the same volume of liquid on the first layer. That layer condenses up to 50 mB per tick in total. Each tower module stores multiple liquids in a shared 64 B tank and multiple vapors in a separate 64 B buffer. Pipes can extract a specific liquid.

Plasma jets convert crude oil essence directly into an equal volume of crude oil in the cauldron.

## If the tower stops

Check the top layer of liquid in the large cauldron. Only that layer vaporizes. Then check the outlets and tanks. Excess vapor escapes through an open roof and can catch fire.

If a solid block seals the top center, trapped vapor can put out the jets. Make room in the tanks, clear the outlet and restart the burners.
