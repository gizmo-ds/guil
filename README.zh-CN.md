# Gizmo's UI Library

[English](README.md) | 简体中文

Gizmo's UI Library（GUIL）是一个零依赖的 Java 17 UI 与布局库。

- [`guil-layout`](guil-layout) 提供 Flexbox、CSS Grid 与 Block 布局，移植自 [Taffy](https://github.com/DioxusLabs/taffy)。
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

构建并启动 Web 示例后，用支持 WebAssembly GC 的浏览器打开 [127.0.0.1:8000](http://127.0.0.1:8000)。

```bash
./gradlew :examples:web:assemble
python3 -m http.server 8000 --bind 127.0.0.1 --directory examples/web/build/site
```

## 开发

```bash
./gradlew check
```

`./gradlew publish` 默认发布快照版本，可用 `-PreleaseVersion=<version>` 指定版本。发布认证使用 `aikaReleasesAuthHeaderName` 和 `aikaReleasesAuthHeaderValue` 两项 Gradle 属性。

## 许可证

[MIT](LICENSE)
