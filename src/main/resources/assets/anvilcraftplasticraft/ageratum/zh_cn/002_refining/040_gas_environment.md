---
navigation:
  title: "气体环境"
  icon: "anvilcraft:exp_fluid_bucket"
items:
  - minecraft:lapis_ore
  - minecraft:deepslate_lapis_ore
---

# 气体环境

加热敞口的大型炼药锅，锅口上方会慢慢起雾。装了冷凝塔，多余的蒸汽就从塔顶冒出来。雾气边缘有一圈微光，圈里各处的效果都一样。

![水汽、油汽与经验环境在大型炼药锅上方扩散](../../textures/gas_environment.png)

## 看颜色辨认雾气

**浅蓝色的水汽**能扑灭火焰，也会浇灭营火和蜡烛。身上着了火也可以往水汽里跑。

**琥珀色的油汽**来自原油、塑料油或高热燃料。油汽很容易点燃。火势在里面蔓延得更快，爆炸威力也会翻倍。等离子喷流管在油汽中能比平时高出一半。

**黄绿色的经验雾**能让你每刻吸收 1 mB 气态经验。每 1 mB 相当于一桶经验液所含经验的千分之一，攒满 1 点就会到账。

允许无限供应经验液时，雾里获得的经验点和等级都会随机增至原来的 1 到 2 倍，包括吸收所得。若经验液被列入 `anvilcraft:cannot_be_infinite` 流体标签，经验雾仍可吸收，所有经验收益都按原值结算。

有职业的成年村民在雾里也能每刻吸收 1 mB，每积累 256 mB 获得 1 点职业经验，直到晋升大师。

每刻逸出 5 mB 蒸汽时，雾气覆盖 3×3×3 格。逸出速度每翻一倍，半径就多一格。雾气发挥作用时不会被消耗。两片雾重叠时，只有逸出速度较快的那种气体起作用。

## 在经验雾里做青金石矿

先在石头或深板岩上丢一粒[蓝色通用塑料粒](../003_plastic/020_color.md)，让铁砧把它压进石头里。这一步用不着经验雾。

<structure id="../../structures/lapis_gas.nbt"/>

把点亮的腐化信标放在半成品正下方。等黄绿色的雾气罩住半成品，再让铁砧落下触发时移，就能得到对应的青金石矿。

<row halign="center">
<recipe id="anvilcraftplasticraft:procedural_process/lapis_ore"/>
<recipe id="anvilcraftplasticraft:procedural_process/deepslate_lapis_ore"/>
</row>
