---
navigation:
  title: "3D打印"
  icon: "anvilcraftplasticraft:plastic_3d_printing_component"
items:
  - anvilcraftplasticraft:plastic_3d_printing_component
---

# 3D打印

手持<ref item="anvilcraftplasticraft:plastic_3d_printing_component"/>右击空闲的成型舱。组件会装在机顶，成型区变成打印舱。右击组件也能打开操作面板。

<recipe id="anvilcraftplasticraft:plastic_3d_printing_component"/>

## 模型放在哪里？

打印范围是 32×32×32 像素。以编辑器右侧的坐标为准，整个模型都要落在以下范围内。

| 方向 | 最小 | 最大 |
| --- | ---: | ---: |
| X、Z | -8 | 24 |
| Y | -15 | 17 |

模型够小却锁不上时，按 `Ctrl+A` 全选，再把模型整体移回打印范围。

![打印舱侧门打开，青色矮凳已经成型](../../textures/printer.png)

锁定后，组件会先备齐整件所需的熔体，再自动打印。取走成品，等舱门关闭，才能开始下一件。要做[瓶盖](../005_products/050_caps.md)，就用这种工艺。

## 彩色打印

模型有贴图时，先在熔体槽备齐一件的总用量。打印组件优先均分同一种塑料的红、黄、蓝三色熔体，保留原图、UV 和动态帧。用量除不尽时，余下的毫桶由库存足够的颜色分担。例如一件需要 250 mB，可以用红 84 mB、黄 83 mB、蓝 83 mB。

只有两种原色能各供一半时，打印组件会按红黄、红蓝或黄蓝组合调整图案的颜色。凑不齐两种原色时，按槽底到槽顶的实际用量分层。无贴图的模型始终使用对应塑料的默认贴图。
