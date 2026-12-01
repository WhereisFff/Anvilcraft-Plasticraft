---
navigation:
  title: "成型舱"
  icon: "anvilcraftplasticraft:plastic_molding_chamber"
items:
  - anvilcraftplasticraft:plastic_molding_chamber
---

# 塑料成型舱

<recipe id="anvilcraftplasticraft:plastic_molding_chamber"/>

成型舱按模型 Cube 显示选择框，斜面会保留斜线，准星可以穿过 Cube 之间的空隙。有电和无电外观都适用；后方成型区域仍按当前生产阶段提供交互范围

Jade 在名称右侧显示当前状态。名称下方的能源条在电网供电时显示成型舱当前用电功率，背景表示电池充电进度；使用电池时显示已有 FE 与总容量。成型方式位于能源条下方，成型区域的流体分组标为“当前批次”。

## 成型区域

把 <ref item="anvilcraftplasticraft:plastic_molding_chamber"/> 放下之后，方块背面会留出一个 3x3x3 成型区域，成品就在那里出现。模型坐标以像素为单位：普通工作空间是 48x48x48px，一个世界方块折 16px。模型里既能放实体积 Cube，也能放零厚度平面

两种成型方式的尺寸门槛不一样。铸造成型要求模型每个轴的外接尺寸都不超过 48px；3D 打印更严，模型得挤进 32x32x32px 的打印区域，X/Z 四周各留 8px，底部留出 1px 空间。超过限制的模型仍可载入和编辑，只是锁不上、加工不了

## 建立周期

编辑状态下至少加入一个 Cube，然后锁定模型。锁定的那一刻，本周期内的模型和成型方式就定死了，系统会照模型形状和成型舱上方的结构确定成型方法。要是模型、材料或结构有一样不满足条件，这个周期不会白吃粘土、熔体和电力

普通模型在没有 3D 打印组件时使用铸造成型；手持 <ref item="anvilcraftplasticraft:plastic_3d_printing_component"/> 右击成型舱任意面即可安装到正上方一格，无需 Shift，安装时不打开界面。安装后所有模型都改用 3D 打印。成型方式在锁定时确定，一个周期内不会切换

模型不满足所选制品类型时，还有一条后路：往资源槽里放 <ref item="anvilcraft:multiphase_transcendium"/>，本周期就按所选类型强制加工，而不是直接拒绝。它突破不了铸造或打印的尺寸限制，而且只在模型确实不符合该类型时才每周期消耗 1 个

## 压印墙纸和贴纸

手持 <ref item="anvilcraftplasticraft:plastic_imprinting_component"/> 右击成型舱即可安装压印组件。打开成型舱，选择墙纸或贴纸，在 48×48 画布上绘制图案。暂存罐中熔体的本色可以直接使用，加入染料能解锁相应色阶。成型舱后方是开放式压印台，可以站在底板上观察加工。

开始压印时，每个着色像素消耗 1 mB 熔体，透明孔洞不耗料。滚筒扫过底板时，图案按画布上的位置逐行显现。滚筒抬起退回后，底板升起末影紫光，图案逐渐变白、淡去，成品随即从顶部压印组件正面弹出。全程约 3 秒。加工期间草图和颜料锁定。拆除组件或破坏加工区域会中止本轮，草图保留，已投入的熔体不返还。

放置贴纸或墙纸时，图案边缘默认吸附到方块面的 16×16 像素网格，按住 `Ctrl` 可以自由贴放。按住 `Alt` 固定预览位置，再移动准星，松开后图案会保持与准星的相对偏移。

## 相关

- [编辑、导入与保存模型](010_model_editor_and_import.md)
- [铸造与 3D 打印](020_casting_and_printing.md)
- [生产模式、平台与物流](030_production_modes.md)
