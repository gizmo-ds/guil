# Gizmo's UI Library · Minecraft 接入

[返回首页](../README.zh-CN.md) · [English](minecraft.md) | 简体中文

[Fabric 示例](../examples/minecraft-fabric)面向 Minecraft Java 1.20.1，使用 Mojang 映射。[客户端适配器](../examples/minecraft-fabric/src/main/java/dev/aika/guil/minecraft/fabric)随示例提供。把适配器复制到模组中，再按[安装说明](../README.zh-CN.md#安装)添加 `guil-ui` 依赖。

## 运行示例

在仓库根目录运行 `./gradlew :examples:minecraft-fabric:runClient`，在标题界面点击 **GUIL Example**。

- **Layout** 演示 Flexbox、Grid、尺寸、定位和溢出。
- **UI** 演示状态、控件、容器、弹层和动画。打开 **Native Controls** 可以查看原版皮肤和物品提示。

## 选择界面适配器

创建独立界面时，继承 [`MinecraftScreen`](../examples/minecraft-fabric/src/main/java/dev/aika/guil/minecraft/fabric/MinecraftScreen.java)，在 `createContent(width, height)` 中返回 `Element`。界面首次初始化时挂载节点树，调整窗口大小时保留已有状态。

如果已有界面类，可以在其中持有一个 [`MinecraftUi`](../examples/minecraft-fabric/src/main/java/dev/aika/guil/minecraft/fabric/MinecraftUi.java) 实例。每次初始化界面时调用 `init`，让适配器更新视口大小并刷新字体度量。每帧调用 `render`，输入事件先交给 GUIL，未消费的事件再交给原版。移除界面时调用 `close()`。

## 绑定物品栏槽位

继承 [`MinecraftContainerScreen`](../examples/minecraft-fabric/src/main/java/dev/aika/guil/minecraft/fabric/MinecraftContainerScreen.java) 可保留原版物品栏绘制和操作。在 `createElement(width, height)` 中构建节点树，调用 `super.init()` 后，用 `bindSlot(slot, node)` 让槽位跟随主界面树中已挂载的节点。调用 `unbindSlot(slot)` 可恢复原始坐标。

适配器会写入 `Slot.x` 和 `Slot.y`。请合入示例中的 [Access Widener 条目](../examples/minecraft-fabric/src/main/resources/guil.accesswidener)，并在 [Loom](../examples/minecraft-fabric/build.gradle.kts) 和 [fabric.mod.json](../examples/minecraft-fabric/src/main/resources/fabric.mod.json) 中配置该文件。

## 让配方查看器避让面板

在 `super.init()` 之后，用 `registerPanel(node)` 注册需要避让的面板。在配方查看器的回调中读取 `getExclusionRects()`，即可获得各面板当前可见区域的屏幕坐标。坐标转换见 [EMI、JEI 和 REI 接入片段](../examples/minecraft-fabric/README.md)。

要试用 [EMI 示例](../examples/minecraft-fabric/src/main/java/dev/aika/guil/examples/fabric/EmiExclusionDemoScreen.java)，在生存世界打开物品栏。放下鼠标指针上拿着的物品，点击 **GUIL EMI Demo**，切换侧栏显示，观察物品列表如何避让。看不到切换按钮时，可加宽窗口或调低 GUI 缩放。只有示例依赖 EMI。
