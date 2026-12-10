# Gizmo's UI Library

GUIL 目前主要面向 Minecraft 模组开发，也能用于其他场景，但使用体验可能没那么顺手。

[English](README.md) | 简体中文

Gizmo's UI Library（GUIL）是一个零依赖的 Java 17 UI 与布局库。

- [`guil-layout`](guil-layout) 提供 Flexbox、CSS Grid 与 Block 布局，移植自 [Taffy 0.12.2（`bb351fc`）](https://github.com/DioxusLabs/taffy/commit/bb351fcc056c93dbb967292acc4242a5d1c46b3c)。
- [`guil-ui`](guil-ui) 在此基础上提供独立于宿主的保留式 UI 运行时，支持响应式状态、控件、主题和 CSS 样式。

## 安装

```kotlin
repositories {
    maven("https://maven.aika.dev/releases")
    mavenCentral()
}

dependencies {
    implementation("dev.aika:guil-ui:0.1.0")
}
```

`guil-ui` 已包含 `guil-layout`。仅使用布局引擎时，依赖 `dev.aika:guil-layout:0.1.0` 即可。

## 快速上手

```java
import dev.aika.guil.Node;

var first = Node.leaf().size(100, 50);
var second = Node.leaf().size(100, 50);
var row = Node.row(first, second).gap(10);
row.computeLayout(800, 600); // second.layout().x() == 110
```

接入 UI 时，用 `Ui` 构建 `Element`，提供 `UiHost` 和 `PaintCanvas`，并将宿主输入转发给 `UiRuntime`。完整接入方式见 [Java2D 示例面板](examples/java2d/src/main/java/dev/aika/guil/examples/java2d/DemoPanel.java)。

## 运行示例

示例需要 JDK 17。Java2D 和 Minecraft 需要桌面环境。运行 Minecraft Fabric 1.20.1 示例时，将 `JAVA_HOME` 指向 JDK 17，启动后从标题画面打开 **GUIL Example**。

```bash
./gradlew :examples:java2d:run
./gradlew :examples:minecraft-fabric:runClient
```

打开 **GUIL Example → Native Controls**，可以体验本地化 `Component` 标签、原版点击音效和原版按钮皮肤。

接入 JEI、REI 或 EMI 时，可在布局后把可见 GUIL 面板的非空 `UiNode.visibleBounds()` 交给对应模组的排除区域 API。边界已包含在 `UiRuntime` 中设置的原点。如果宿主绘制时另外加了偏移，导出时需换算成界面坐标。

构建并启动 Web 示例后，用支持 WebAssembly GC 的浏览器打开 [127.0.0.1:8000](http://127.0.0.1:8000)。

```bash
./gradlew :examples:web:assemble
python3 -m http.server 8000 --bind 127.0.0.1 --directory examples/web/build/site
```

## 开发

```bash
./gradlew check
```

### 布局测试覆盖

生成式布局测试用 1,104 个 Taffy 测试场景验证节点位置和尺寸，每个场景各测 LTR、RTL 与 `border-box`、`content-box` 的四种组合。4,416 个用例覆盖 Flexbox（2,252）、Grid（1,132）、Block（868）、独立叶节点（56），以及 Block/Flexbox（28）、Block/Grid（56）、Grid/Flexbox（24）三类混合布局。

[用例清单](guil-layout/src/test/resources/dev/aika/guil/generated/manifest.json)将 CSS float/clear 布局和 Rust 专用的序列化测试列为排除项。

### 布局性能基准

以下数据来自一次本地 [JMH 1.37 基准测试](guil-layout/src/jmh/java/dev/aika/guil/bench/GuilLayoutBenchmark.java)，环境为 AMD Ryzen 7 5700X、Linux x86-64 和 Temurin 17.0.21.1。启动两个独立 JVM，每个 JVM 使用单线程，预热 3 轮、测量 5 轮，每轮 1 秒。

| 场景 | 吞吐量（ops/s） | 分配量（B/op） |
| --- | ---: | ---: |
| 构建示例树 | 71,965 | 81,040 |
| 新树首次布局 | 1,101 | 2,374,673 |
| 无变更时重新布局 | 133,288,985 | 32 |
| 一个叶节点测量失效后重新布局 | 1,408 | 1,741,777 |

首次布局的分配量包含每次调用前构建新树的开销。

```bash
./gradlew :guil-layout:jmh --args="-bm thrpt -tu s -t 1 -wi 3 -w 1s -i 5 -r 1s -f 2 -jvmArgs '-Xms256m -Xmx512m' -prof gc"
```

## 许可证

[MIT](LICENSE)
