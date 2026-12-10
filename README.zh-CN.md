# Gizmo's UI Library

GUIL 是一个零依赖的 Java 17 UI 与布局库，主要面向 Minecraft 模组开发。

[English](README.md) | 简体中文

- [`guil-layout`](guil-layout) 基于 [Taffy 0.12.2（`bb351fc`）](https://github.com/DioxusLabs/taffy/commit/bb351fcc056c93dbb967292acc4242a5d1c46b3c)，提供 Flexbox、CSS Grid 与 Block 布局。
- [`guil-ui`](guil-ui) 提供独立于宿主的 UI 运行时，支持响应式状态和内置控件。

## 安装

在仓库目录运行 `./gradlew :guil-layout:publishToMavenLocal :guil-ui:publishToMavenLocal`，发布到 Maven 本地仓库。

```kotlin
repositories {
    mavenLocal()
}

dependencies {
    implementation("dev.aika:guil-ui:0.1.0-SNAPSHOT")
}
```

`guil-ui` 会传递引入 `guil-layout`。仅使用布局引擎时，依赖 `dev.aika:guil-layout:0.1.0-SNAPSHOT`。

## 快速上手

### Layout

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

由宿主提供 `UiHost` 和 `PaintCanvas`，每帧调用 `render`，并将鼠标按下和抬起事件转发给 `mouseDown` 和 `mouseUp`。完整接入见 [Fabric Screen](examples/minecraft-fabric/src/main/java/dev/aika/guil/examples/fabric/DemoScreen.java)。

## 运行示例

使用 JDK 17 启动 Minecraft Fabric 1.20.1 示例，然后在标题画面打开 **GUIL Example**。[`examples`](examples) 中也有 Java2D 和 Web 示例。

```bash
./gradlew :examples:minecraft-fabric:runClient
```

## 布局验证

运行 `./gradlew check`。生成的测试集采用 Taffy 0.16.1 后的 `main` 提交 `6d53ad8f`，运行 5,504 个几何用例，覆盖 Flexbox、Grid、Block、独立叶节点和混合布局，并涵盖两种文本方向和盒模型。[测试集清单](guil-layout/src/test/resources/dev/aika/guil/generated/manifest.json)记录了排除项和上游版本。

以下是提交 `6d721e0` 的 [JMH 1.37 基准结果](guil-layout/src/jmh/java/dev/aika/guil/bench/GuilLayoutBenchmark.java)，测试环境为 AMD Ryzen 7 5700X、Linux x86-64 和 Temurin 17.0.21.1。

| 场景 | 吞吐量（ops/s） | 分配量（B/op） |
| --- | ---: | ---: |
| 构建示例树 | 74,279 | 72,416 |
| 新树首次布局 | 1,413 | 2,003,300 |
| 无变更时重新布局 | 133,750,218 | 32 |
| 一个叶节点测量失效后重新布局 | 1,762 | 1,444,084 |

首次布局的分配量包含每次调用前构建新树的开销。

```bash
./gradlew :guil-layout:jmh --args="-bm thrpt -tu s -t 1 -wi 3 -w 1s -i 5 -r 1s -f 2 -jvmArgs '-Xms256m -Xmx512m' -prof gc"
```

## 许可证

[MIT](LICENSE)
