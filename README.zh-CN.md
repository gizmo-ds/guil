# Gizmo's UI Library

[English](README.md) | 简体中文

面向 Java 17 的零依赖 UI 与布局库，主要用于 Minecraft 模组开发。

- [`guil-layout`](guil-layout) — Flexbox、CSS Grid 与 Block 布局引擎，行为对齐 [Taffy](https://github.com/DioxusLabs/taffy)（`6d53ad8f`，0.16.1+）。
- [`guil-ui`](guil-ui) — 独立于宿主的 UI 运行时，提供响应式状态、CSS 样式解析与内置控件。

## 安装

在 `build.gradle.kts` 中添加仓库：

```kotlin
repositories {
    maven("https://maven.aika.dev/releases")
}
```

再按需添加模块，并将 `<version>` 替换为对应徽章显示的版本号。

**仅布局** [![](https://img.shields.io/maven-metadata/v?metadataUrl=https%3A%2F%2Fmaven.aika.dev%2Freleases%2Fdev%2Faika%2Fguil%2Fguil-layout%2Fmaven-metadata.xml&strategy=releaseProperty&label=guil-layout&color=blue)](https://maven.aika.dev/?repository=releases&path=dev%2Faika%2Fguil%2Fguil-layout)

```kotlin
dependencies {
    implementation("dev.aika.guil:guil-layout:<version>")
}
```

**UI 运行时**（会传递引入 `guil-layout`） [![](https://img.shields.io/maven-metadata/v?metadataUrl=https%3A%2F%2Fmaven.aika.dev%2Freleases%2Fdev%2Faika%2Fguil%2Fguil-ui%2Fmaven-metadata.xml&strategy=releaseProperty&label=guil-ui&color=blue)](https://maven.aika.dev/?repository=releases&path=dev%2Faika%2Fguil%2Fguil-ui)

```kotlin
dependencies {
    implementation("dev.aika.guil:guil-ui:<version>")
}
```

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

### 动态挂载子树

在已挂载的容器上调用 `mount`，可以追加一个拥有独立状态的元素。每次调用都会将元素的根节点直接添加为子节点，并返回该节点，方便后续移除。

```java
var parent = runtime.root();
var secondCounter = parent.mount(counter);
// 不再需要第二个计数器时
parent.remove(secondCounter);
```

移除子树或关闭运行时会解除绑定、停止动画并执行该作用域的 `onDispose` 回调。如果构建或初始绑定抛出异常，GUIL 会移除本次挂载的子节点并释放其作用域。回调自行做出的其他修改会保留。

### 子树渲染

要把面板绘制到离屏画布上，在 `PaintCanvas.interceptsSubtree(node)` 中选中面板，并覆写 `paintSubtree(node, paint)`。此时父节点的裁剪和变换已经生效。切换画布后，同步调用一次 `paint.run()`，让运行时应用面板自身的变换，绘制面板、子节点和前景，再在 `finally` 中恢复原画布。主界面和各弹层的根节点会跳过这两个钩子。宿主添加的绘制效果不影响布局和命中测试。

## 主题

用 `UiTheme.DEFAULT.toBuilder()` 或现有主题的 `toBuilder()` 创建主题。`runtime.theme(theme)` 作用于整个运行时，`node.theme(theme)` 只作用于该节点所在子树，给 `node.theme` 传 `null` 即恢复继承。下拉菜单、GUIL 悬停提示和锚定弹层会继承来源节点的主题。

## Minecraft

[Fabric 示例](examples/minecraft-fabric) 包含可复制的 Minecraft Java 1.20.1 客户端适配代码。

### 界面

使用 `MinecraftScreen` 创建 GUIL 界面，或通过 `MinecraftUi` 接入现有界面。每次初始化界面时调用 `init`，以刷新字体度量并保留已挂载的状态。先把输入交给 GUIL，未消费的事件继续交给原版，界面移除时关闭适配器。

### 容器界面

继承 `MinecraftContainerScreen` 可保留原版物品栏绘制和操作。在 `super.init()` 之后：

- `bindSlot(slot, node)` 让槽位跟随已挂载的节点。
- `registerPanel(node)` 注册需要避让的面板，`getExclusionRects()` 返回其可见部分的屏幕坐标。

坐标类型转换见 [EMI、JEI、REI 接入片段](examples/minecraft-fabric/README.md)。

## 示例

- **Fabric**：运行 `./gradlew :examples:minecraft-fabric:runClient`。
  - 在标题界面点击 **GUIL Example**。**Layout** 演示 Flexbox、Grid、尺寸、定位和溢出；**UI** 演示状态、控件、容器、弹层、动画，以及使用原版皮肤和物品提示的 **Native Controls**。
  - 试用 EMI 接入：在生存世界打开物品栏，点击 **GUIL EMI Demo**，切换侧栏显示，观察 EMI 物品列表如何避让。看不到切换按钮时，可加宽窗口或调低 GUI 缩放。EMI 仅是示例的依赖。
- **Java2D**：运行 `./gradlew :examples:java2d:run`。
- **Web**：运行 `./gradlew :examples:web:webSite`，把 TeaVM WebAssembly 站点构建到 `examples/web/build/site`。

## 兼容性与基准测试

`guil-layout` 通过了来自 Taffy（`6d53ad8f`）的 **6,604** 个生成测试用例，覆盖 Flexbox、Grid、Block、containment、LTR/RTL 及两种盒模型（不含 CSS `float`/`clear`，详见 [manifest.json](guil-layout/src/test/resources/dev/aika/guil/generated/manifest.json)）。

以下是提交 `989e130` 的 [JMH 1.37](guil-layout/src/jmh/java/dev/aika/guil/bench/GuilLayoutBenchmark.java) 基准结果（AMD Ryzen 7 5700X，Linux x86-64，Temurin 17.0.21.1）。

| 场景 | 吞吐量（ops/s） | 分配量（B/op） |
| --- | ---: | ---: |
| 构建示例树 | 72,325 | 76,672 |
| 新树首次布局* | 4,024 | 709,450 |
| 无变更重新布局 | 130,120,099 | 32 |
| 单叶节点失效后重新布局 | 12,570 | 161,552 |

*\*首次布局的分配量包含每次调用前构建示例树的开销。*

## 许可证

[MIT](LICENSE)
