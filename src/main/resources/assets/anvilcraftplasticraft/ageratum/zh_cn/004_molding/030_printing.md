---
navigation:
  title: "3D 打印"
  icon: "anvilcraftplasticraft:plastic_3d_printing_component"
items:
  - anvilcraftplasticraft:plastic_3d_printing_component
---

# 3D 打印

手持<ref item="anvilcraftplasticraft:plastic_3d_printing_component"/>右击空闲的成型舱。组件装到机顶，打印舱就会在后方展开。右击组件也能打开成型舱的界面。

<recipe id="anvilcraftplasticraft:plastic_3d_printing_component"/>

锁定模型，等机器攒够整件制品所需的熔体，打印就会自动开始。舱门打开后取走成品，等门关好，就能印下一件。[大红按钮的瓶盖](../005_products/050_caps.md)只能用这种方法做。

![打印舱侧门打开，青色矮凳已经成型](../../textures/printer.png)

## 模型放不进打印舱

默认能打印 32×32×32 像素。模型明明很小却锁不上，先看看它摆在哪儿。X 和 Z 要在 -8 到 24 之间，Y 要在 -15 到 17 之间。按 `Ctrl+A` 全选，把整个模型移回来。

在任一资源槽放入<ref item="anvilcraft:space_overcompressor"/>，三条轴的范围就都扩展到 -16 至 32，足够容纳 3×3×3 格的模型。超出原来范围的模型会先缩小打印，出舱时穿过紫光，再变回原来的大小。

两个资源槽各放一个超压器，成品就会从舱门直接掉出来。超压器可以反复用，只有打印模式能把它放进资源槽。

## 打印带贴图的模型

如果[导入的模型](050_blueprints.md)带有贴图，往液槽里加红、黄、蓝三色熔体，三种颜色都用同一种塑料。三种颜色各用三分之一，印出来的制品会保留原图的颜色、贴图位置和动画。

只够用两种原色时，机器会用这两色调色。连两种都凑不齐，就从槽底往上依次取料，印出一层层的颜色。没有贴图的模型始终用塑料本身的纹理。
