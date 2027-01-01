---
navigation:
  title: "Vapor environments"
  icon: "anvilcraft:exp_fluid_bucket"
items:
  - minecraft:lapis_ore
  - minecraft:deepslate_lapis_ore
---

# Vapor environments and lapis ore

Heating an open large cauldron, or venting uncondensed vapor from the top of a tower, creates a glowing vapor zone above the outlet.

![Steam, oil vapor, and experience vapor clouds rising above large cauldrons](../../textures/gas_environment.png)

A zone activates at 5 mB/t (3×3×3), and each doubling of the escaping rate expands the radius by one block. Effects are uniform inside the boundary without consuming vapor; where different clouds overlap, the faster source wins.

- **Steam (pale blue)**: puts out fires, campfires, candles, and burning entities.
- **Oil vapor (amber)**: comes from crude oil, plastic oil, or high-heat fuel and can be ignited; fire spreads faster, explosions deal double power, and plasma jet height limits increase by half.
- **Experience (yellow-green)** lets you absorb 1 mB per tick. Each mB gives you one thousandth of the XP in a bucket of experience fluid. Fractions carry over until you earn a full point.

When infinite experience fluid is allowed, the cloud randomly multiplies all XP and level gains by 1× to 2×, including absorbed XP. If experience fluid has the `anvilcraft:cannot_be_infinite` fluid tag, you still absorb vapor, and all gains stay at their base values.

Employed adult villagers also absorb 1 mB per tick and earn 1 career XP per 256 mB until they reach Master.

## Synthesizing lapis lazuli ore

1. Drop a blue Universal Plastic Granule onto stone or deepslate and strike it with an anvil to embed it (works in normal air).
2. Place a lit corrupted beacon directly beneath the workpiece, cover it with experience vapor, and drop an anvil to time warp it into lapis lazuli ore.

<structure id="../../structures/lapis_gas.nbt"/>

<row halign="center">
<recipe id="anvilcraftplasticraft:procedural_process/lapis_ore"/>
<recipe id="anvilcraftplasticraft:procedural_process/deepslate_lapis_ore"/>
</row>
