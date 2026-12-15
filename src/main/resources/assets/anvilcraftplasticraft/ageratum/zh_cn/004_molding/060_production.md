---
navigation:
  title: "连续生产"
  icon: "anvilcraft:spacetime_supercomputer"
---

# 接入生产线

用左下角的滚轮选择生产方式。它决定下一件何时开始。

- **单次加工**只做一件，完成后可以改模型。
- **红石控制**是默认模式。机器空闲时给一次脉冲，启动一轮。常亮信号不会连续启动。
- **循环加工**沿用当前设计。及时运走成品，机器就会继续备料。铸造仍要每轮落砧。

## 供料和提速

[查看图册示例的熔体与粘土用量](../005_products/060_supplies.md)

从成型舱底面接管输入熔体，侧面送入粘土球等物品。空手右击空的资源槽设置过滤，鼠标悬停在槽上滚动滚轮可调数量上限。换色或换料前先抽空旧料。

<row halign="center">
<item id="anvilcraft:capacitor" showText="false"/>
<item id="anvilcraft:supercapacitor" showText="false"/>
<item id="anvilcraft:spacetime_supercomputer" showText="false"/>
</row>

在一个资源槽里放入时空超算，加工速度变为 4 倍。两槽各放一个可达 16 倍，叠在同一槽里仍是 4 倍。

## 机器在等什么？

- **等待粘土球**　暂存液槽和粘土共用空间。投不进粘土时，先抽走一些熔体。
- **区域被阻塞**　请人离开成型区，捡走掉落物。打印后还要取走成品。
- **等待供电**　检查电网，或放入充好电的电容器。
- **可以加工**　铸模已经就绪。核对熔体用量，让巨型铁砧砸向[平台](020_casting.md)。
