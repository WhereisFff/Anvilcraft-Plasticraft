---
navigation:
  title: "硬化树脂炼药锅"
  icon: "anvilcraftplasticraft:hardend_resin_cauldron"
items:
  - anvilcraftplasticraft:hardend_resin_cauldron
---

# 硬化树脂炼药锅

<row halign="center">
<recipe id="anvilcraftplasticraft:hardend_resin_cauldron"/>
<recipe id="anvilcraftplasticraft:magnetic_hardend_resin_cauldron"/>
</row>

一口能推走的锅。它和树脂铁砧一样是实体，受重力和浮力影响，也能用 24 种姿态贴在方块上

- 8 个输入槽、8 个输出槽，流体最多装 1B
- 六个面都接得上管道头、泵和控制阀，不过得紧贴管道不能有空隙
- 手持任意铁砧锤潜行右击可以把锅连物品一起收走，但流体不跟着走
- 非磁性的锅开口一旦朝侧面或朝下就会把流体洒出来。没装满或没有流体源的流体直接洒没。
- 催化配方和炼药锅配方都要求开口朝上
- 锅本身就能催化弹性塑料：开口朝上装入塑料油，锅底有寒冷方块时无需另放树脂，400gt（20 秒）便会等量转成弹性塑料熔体；有效寒冷包括水、冰雪及配方接受的其他冷却方块，详见[塑料熔体](../002_refining/010_plastic_melts.md)
- 用铁砧锤左击时，只加工真正命中的那口锅；实体铁砧砸进一格时，才会把碰撞箱确实进入该落点格的所有锅一起加工，隔壁格的锅不受牵连
- 用手持磁铁或切到磁铁模式的多用途工具潜行右击锅即可磁化，再潜行右击一次即可消磁

<warning>
锅里装熔岩没问题，锅本身可不耐火；直接碰到世界里的熔岩，锅和里面的东西一起烧光
</warning>

塑料炼药锅是塑料成型舱里的一种制品类型，形状和容量全看你自己建的模型，功能与硬化树脂炼药锅一样，开口够大的模型还会升级成大型塑料炼药锅，不过这是以后造出塑料才能玩到的东西啦，详见[塑料板条箱、储罐与炼药锅](../003_plastic/020_plastic_containers.md)

## 喷流燃料

普通油点燃后沿用本体鱼缸的燃料策略：默认每消耗 1mB 油延长喷流 24gt，消耗量和持续时间跟随本体配置。实体锅和粘合后的方块锅规则相同；高热燃料强化喷流仍按每条每 gt 消耗 10mB
