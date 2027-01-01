# Gizmo's UI Library

[English](README.md) | 简体中文 · [安装](#安装) · [快速上手](#快速上手) · [运行示例](#运行示例) · [基准测试](#兼容性与基准测试) · [更新日志](CHANGELOG.zh-CN.md)

面向 Java 17 的零依赖 UI 与布局库，主要用于 Minecraft 模组开发。

| 模块 | 说明 | 指南 | Maven |
| --- | --- | --- | --- |
| [`guil-layout`](guil-layout) | Flexbox、CSS Grid 与 Block 布局引擎，行为对齐 [Taffy](https://github.com/DioxusLabs/taffy) | [布局](docs/layout.zh-CN.md) | [![](https://img.shields.io/maven-metadata/v?metadataUrl=https%3A%2F%2Fmaven.aika.dev%2Freleases%2Fdev%2Faika%2Fguil%2Fguil-layout%2Fmaven-metadata.xml&strategy=releaseProperty&label=guil-layout&color=blue)](https://maven.aika.dev/?repository=releases&path=dev%2Faika%2Fguil%2Fguil-layout) |
| [`guil-ui`](guil-ui) | 独立于宿主的 UI 运行时，提供响应式状态、GCSS 样式与内置控件 | [UI 运行时](docs/ui.zh-CN.md) | [![](https://img.shields.io/maven-metadata/v?metadataUrl=https%3A%2F%2Fmaven.aika.dev%2Freleases%2Fdev%2Faika%2Fguil%2Fguil-ui%2Fmaven-metadata.xml&strategy=releaseProperty&label=guil-ui&color=blue)](https://maven.aika.dev/?repository=releases&path=dev%2Faika%2Fguil%2Fguil-ui) |
| [`guil-graph`](guil-graph) | 可选的节点编辑器，支持可缩放画布与自定义连接策略 | [节点编辑器](docs/graph.zh-CN.md) | [![](https://img.shields.io/maven-metadata/v?metadataUrl=https%3A%2F%2Fmaven.aika.dev%2Freleases%2Fdev%2Faika%2Fguil%2Fguil-graph%2Fmaven-metadata.xml&strategy=releaseProperty&label=guil-graph&color=blue)](https://maven.aika.dev/?repository=releases&path=dev%2Faika%2Fguil%2Fguil-graph) |
| [`guil-markdown`](guil-markdown) | 可选的 Markdown 解析与渲染模块 | [Markdown](docs/markdown.zh-CN.md) | [![](https://img.shields.io/maven-metadata/v?metadataUrl=https%3A%2F%2Fmaven.aika.dev%2Freleases%2Fdev%2Faika%2Fguil%2Fguil-markdown%2Fmaven-metadata.xml&strategy=releaseProperty&label=guil-markdown&color=blue)](https://maven.aika.dev/?repository=releases&path=dev%2Faika%2Fguil%2Fguil-markdown) |

Minecraft 模组接入见 [Minecraft 接入指南](docs/minecraft.zh-CN.md)（Fabric 1.20.1 适配器、物品栏槽位绑定及 EMI/JEI/REI 避让）。

## 安装

`<version>` 填写上表中对应模块的 Maven 徽章版本号，各 GUIL 模块应使用同一版本。在 `build.gradle.kts` 中添加仓库，只需引入所需的最高层模块，下层依赖会自动引入。

```kotlin
repositories {
    maven("https://maven.aika.dev/releases")
}

dependencies {
    implementation("dev.aika.guil:guil-layout:<version>")
    // implementation("dev.aika.guil:guil-ui:<version>")     // 含 guil-layout
    // implementation("dev.aika.guil:guil-graph:<version>")  // 含 guil-ui
    // implementation("dev.aika.guil:guil-markdown:<version>") // 含 guil-ui
}
```

GUIL 仍处于 `0.x` 阶段，次版本更新可能破坏源码和二进制兼容性。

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

**GCSS（GUIL Cascading Style Sheets）** 是 GUIL 的样式语言。它借用 Web CSS 的写法，匹配的是 GUIL 控件和部件，不是网页 DOM。[查看与 Web CSS 的区别](docs/ui.zh-CN.md#gcss-与-web-css-的区别)。

**控件不自带皮肤。** GUIL 负责布局、焦点和输入，不会自动加载样式表。下方计数器使用宿主绘制文字。要给按钮加背景并保留标签，可使用 [GCSS](docs/ui.zh-CN.md#gcss-样式)，或在主题上注册 [`surfacePainter("button", painter)`](docs/ui.zh-CN.md#绘制器)。[演示样式表](examples/shared/src/main/resources/guil-demo.gcss)仅供示例使用，不随 `guil-ui` 提供。

`host`（`UiHost`）负责文本测量，`canvas`（`PaintCanvas`）负责绘制，详见[接入宿主](docs/ui.zh-CN.md#接入宿主)。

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

需要从多项中选一项时，用[单选框](docs/ui.zh-CN.md#单选框)展示全部选项，或用[下拉菜单](docs/ui.zh-CN.md#自定义下拉选项)节省空间。选项较多时可启用[虚拟化](docs/ui.zh-CN.md#虚拟化下拉菜单)，只挂载视口附近的行。

选择一个数值用 `Ui.slider(...)`；选择一个区间用[区间滑块](docs/ui.zh-CN.md#区间滑块)，还可以配上两个数字框精确输入上下限。

## 运行示例

- [Fabric](examples/minecraft-fabric) — `./gradlew :examples:minecraft-fabric:runClient`，在标题界面点击 **GUIL Example**。
- [Java2D](examples/java2d) — `./gradlew :examples:java2d:run`（用 **Light mode** 开关切换深浅主题；用 `JAVA_TOOL_OPTIONS=-Duser.language=ar` 预览 RTL）。
- [Web](examples/web) — `./gradlew :examples:web:webSite`（TeaVM WebAssembly 输出位于 `examples/web/build/site`）。

## 兼容性与基准测试

`guil-layout` 通过了基于 Taffy 0.16.1+（`6d53ad8f`）生成的 **6,604** 个布局测试用例，覆盖 Flexbox、Grid、Block、containment、LTR/RTL 及两种盒模型。[测试清单](guil-layout/src/test/resources/dev/aika/guil/generated/manifest.json)记录了排除的 CSS `float` 和 `clear` 用例。

### Java 布局引擎耗时对比

在 Grid 和 Flexbox 两组示例中，GUIL 的首次布局耗时比 taffy-java 分别少 **34.1%** 和 **34.9%**，单叶重排耗时均少约 **15%**。Flexbox 组中，Yoga 的单叶重排比 GUIL 快约 4 µs。

[GUIL `703e71b`](https://github.com/gizmo-ds/guil/tree/703e71bee98c66fe8ce487caf801323b47a8d01c/guil-layout) · [vfyjxf/taffy-java `b27a968`](https://github.com/vfyjxf/taffy-java/tree/b27a968e014f65a7d6277f04aba5c2857cdc6a7d) · [AppliedEnergistics/yoga `6e419a3`](https://github.com/AppliedEnergistics/yoga/tree/6e419a3e407469e02fadbda6eb1ccce88b626318)

| 布局 | 耗时（越低越好） | GUIL | taffy-java | Yoga |
| --- | --- | ---: | ---: | ---: |
| Grid | 首次布局 (µs/op) | 241.37 | 366.27 | — |
| Grid | 单叶重排 (µs/op) | 77.02 | 90.35 | — |
| Grid | 无变更调用 (ns/op) | 8.14 | 10.17 | — |
| Grid | 建树 (µs/op) | 17.76 | 18.93 | — |
| Flexbox | 首次布局 (µs/op) | 250.58 | 384.98 | 260.37 |
| Flexbox | 单叶重排 (µs/op) | 33.15 | 38.98 | 29.05 |
| Flexbox | 无变更调用 (ns/op) | 8.81 | 10.46 | 54.30 |
| Flexbox | 建树 (µs/op) | 14.94 | 20.02 | 32.31 |

两组都有 24 张卡片。Grid 组有 133 个节点（1280 × 720），Flexbox 组有 141 个节点（1280 × 960）。Yoga 不支持 Grid。每组核对了 129 次布局，各引擎的节点位置和尺寸在像素取整后完全一致。

首次布局不含建树。单叶重排将一个标题的高度在 20 和 40 像素之间切换，标记失效后重新布局。无变更调用仍执行根节点布局接口，建树只创建节点、样式和回调。测试使用模拟的文字尺寸，不含渲染。

[复现三库对比](benchmarks/README.zh-CN.md) · 在仓库根目录运行 `bash benchmarks/run.sh`。

### GUIL 吞吐量与分配量

[独立基准](guil-layout/src/jmh/java/dev/aika/guil/bench/GuilLayoutBenchmark.java)使用 Grid 组的示例树，以吞吐量模式运行。无变更时直接复用缓存的布局结果。

| 场景 | 吞吐量（ops/s） | 分配量（B/op） |
| --- | ---: | ---: |
| 构建示例树 | 69,866 | 76,280 |
| 新树首次布局 | 3,877 | 710,339 |
| 无变更重新布局 | 122,696,231 | 32 |
| 单叶节点失效后重新布局 | 12,043 | 161,857 |

首次布局的分配量包含每次调用前构建示例树的开销。

在仓库根目录运行以下命令可测量 GUIL 的吞吐量。省略 `--args` 时，默认输出每次操作的平均耗时。

```sh
./gradlew :guil-layout:jmh --args='GuilLayoutBenchmark -bm thrpt -tu s -t 1 -f 2 -wi 5 -w 600ms -i 6 -r 500ms -jvmArgs "-Xms512m -Xmx512m" -prof gc'
```

### 测试环境

- AMD Ryzen 7 5700X，Fedora Linux 45 x86-64，Temurin 17.0.21.1，G1 GC。
- JMH 1.37，每项测试启动 2 个 JVM，每个 JVM 使用 1 个工作线程和 512 MiB 堆，预热 5 × 600 ms，测量 6 × 500 ms。两张表均取 12 次迭代的中位数。

## 许可证

[MIT](LICENSE)
