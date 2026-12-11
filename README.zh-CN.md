# Gizmo's UI Library

[English](README.md) | 简体中文

面向 Java 17 的零依赖 UI 与布局库，主要用于 Minecraft 模组开发。

- [`guil-layout`](guil-layout) — Flexbox、CSS Grid 与 Block 布局引擎，行为对齐 [Taffy](https://github.com/DioxusLabs/taffy)（`6d53ad8f`，0.16.1+）。
- [`guil-ui`](guil-ui) — 独立于宿主的 UI 运行时，提供响应式状态、CSS 样式解析与内置控件。

## 快速上手

### 布局

```java
import dev.aika.guil.Node;

var first = Node.leaf().size(100, 50);
var second = Node.leaf().size(100, 50);
var row = Node.row(first, second).gap(10);
row.computeLayout(800, 600); // second.layout().x() == 110
```

### UI

```java
import dev.aika.guil.ui.Element;
import dev.aika.guil.ui.Ui;
import dev.aika.guil.ui.UiRuntime;

Element counter = scope -> {
    var count = scope.state(0);
    return Ui.column(
        Ui.text(count, value -> "Count: " + value),
        Ui.button("Add one").onClick(() -> count.set(count.get() + 1))
    );
};

var runtime = new UiRuntime(counter, host, 320, 180);
runtime.render(canvas);
```

用 `node.theme(theme)` 为子树设置主题，用 `node.theme(null)` 恢复继承。可通过 `UiTheme.DEFAULT.toBuilder()` 或现有主题的 `toBuilder()` 创建变体。下拉菜单、GUIL 悬停提示和锚定弹层会继承来源节点的主题。

[Fabric 示例](examples/minecraft-fabric) 包含可复制的 Minecraft Java 1.20.1 客户端适配代码。示例菜单分为两部分：**Layout** 演示 Flexbox、Grid、尺寸、定位和溢出；**UI** 演示状态、控件、容器、弹层、动画，以及使用原版皮肤和物品提示的 **Native Controls** 界面。[`examples`](examples) 中还包含 Java2D 和 Web 示例。

使用 `MinecraftScreen` 创建 GUIL 界面，或通过 `MinecraftUi` 接入现有界面。每次初始化界面时调用 `init`，以刷新字体度量并保留已挂载的状态。先把输入交给 GUIL，未消费的事件继续交给原版，界面移除时关闭适配器。

容器界面可继承 `MinecraftContainerScreen`，保留原版物品栏绘制和操作。在 `super.init()` 后调用 `bindSlot(slot, node)`，使槽位跟随已挂载的节点。用 `registerPanel(node)` 注册需避让的面板，再用 `getExclusionRects()` 取其可见屏幕坐标。类型转换见 [EMI、JEI、REI 接入片段](examples/minecraft-fabric/README.md)。

运行 `./gradlew :examples:minecraft-fabric:runClient` 可以在带 EMI 的客户端试用。在生存世界打开物品栏，点击 **GUIL EMI Demo**，切换侧栏的显示状态，即可观察 EMI 物品列表如何避让。如果看不到切换按钮，可加宽窗口或调低 GUI 缩放。EMI 插件及其开发依赖都在 Fabric 示例中。

## 兼容性与基准测试

`guil-layout` 通过了来自 Taffy（`6d53ad8f`）的 **6,604** 个生成测试用例，覆盖 Flexbox、Grid、Block、containment、LTR/RTL 及两种盒模型（不含 CSS `float`/`clear`，详见 [manifest.json](guil-layout/src/test/resources/dev/aika/guil/generated/manifest.json)）。

以下为提交 `7b1e49c` 的 [JMH 1.37](guil-layout/src/jmh/java/dev/aika/guil/bench/GuilLayoutBenchmark.java) 基准结果（AMD Ryzen 7 5700X，Linux x86-64，Temurin 17.0.21.1）：

| 场景 | 吞吐量（ops/s） | 分配量（B/op） |
| --- | ---: | ---: |
| 构建示例树 | 72,068 | 76,672 |
| 新树首次布局* | 4,039 | 709,450 |
| 无变更重新布局 | 129,730,481 | 32 |
| 单叶节点失效后重新布局 | 12,801 | 161,553 |

*\*首次布局的分配量包含每次调用前构建示例树的开销。*

## 许可证

[MIT](LICENSE)
