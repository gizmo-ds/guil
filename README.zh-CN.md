# Gizmo's UI Library

[English](README.md) | 简体中文 · [快速上手](#快速上手) · [使用指南](#使用指南) · [运行示例](#运行示例) · [基准测试](#兼容性与基准测试) · [更新日志](CHANGELOG.zh-CN.md)

面向 Java 17 的零依赖 UI 与布局库，主要用于 Minecraft 模组开发。

- [`guil-layout`](guil-layout) — Flexbox、CSS Grid 与 Block 布局引擎，行为对齐 [Taffy](https://github.com/DioxusLabs/taffy)。
- [`guil-ui`](guil-ui) — 独立于宿主的 UI 运行时，提供响应式状态、CSS 样式解析与内置控件。

## 安装

在 `build.gradle.kts` 中添加以下仓库。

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

下例用 `UiHost`（`host`）测量文本，用 `PaintCanvas`（`canvas`）绘制界面。具体实现见[接入宿主](docs/ui.zh-CN.md#接入宿主)。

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

## 使用指南

- [布局](docs/layout.zh-CN.md) — 固定侧栏宽度、跨列布局、定位角标和重新测量内容。
- [UI 运行时](docs/ui.zh-CN.md) — 接入宿主、应用主题、动态挂载与子树渲染。
- [Minecraft 接入](docs/minecraft.zh-CN.md) — 使用 Fabric 1.20.1 适配器、绑定物品栏槽位、让配方查看器避让面板。

## 运行示例

- [Fabric](examples/minecraft-fabric) — `./gradlew :examples:minecraft-fabric:runClient`，在标题界面点击 **GUIL Example**。
- [Java2D](examples/java2d) — `./gradlew :examples:java2d:run`。
- [Web](examples/web) — `./gradlew :examples:web:webSite`，生成的 TeaVM WebAssembly 站点位于 `examples/web/build/site`。

## 兼容性与基准测试

`guil-layout` 通过了基于 Taffy 0.16.1+（`6d53ad8f`）生成的 **6,604** 个布局测试用例，覆盖 Flexbox、Grid、Block、containment、LTR/RTL 及两种盒模型。[测试清单](guil-layout/src/test/resources/dev/aika/guil/generated/manifest.json)记录了排除的 CSS `float` 和 `clear` 用例。

以下是提交 `989e130` 的 [JMH 1.37](guil-layout/src/jmh/java/dev/aika/guil/bench/GuilLayoutBenchmark.java) 基准结果（AMD Ryzen 7 5700X，Linux x86-64，Temurin 17.0.21.1）。

| 场景 | 吞吐量（ops/s） | 分配量（B/op） |
| --- | ---: | ---: |
| 构建示例树 | 72,325 | 76,672 |
| 新树首次布局 | 4,024 | 709,450 |
| 无变更重新布局 | 130,120,099 | 32 |
| 单叶节点失效后重新布局 | 12,570 | 161,552 |

首次布局的分配量包含每次调用前构建示例树的开销。

在仓库根目录运行 `./gradlew :guil-layout:jmh` 可测试当前检出的版本。默认输出为每次操作的平均耗时，表中记录的是吞吐量。

## 许可证

[MIT](LICENSE)
