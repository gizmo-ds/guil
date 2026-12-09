# Gizmo's UI Library

English | [简体中文](README.zh-CN.md)

Gizmo's UI Library (GUIL) is a zero-dependency UI and layout library for Java 17.

- [`guil-layout`](guil-layout) provides Flexbox, CSS Grid, and Block layout, ported from [Taffy](https://github.com/DioxusLabs/taffy).
- [`guil-ui`](guil-ui) adds a host-independent retained UI runtime with reactive state, controls, theming, and CSS styling.

## Installation

```kotlin
repositories {
    maven("https://maven.aika.dev/releases")
    mavenCentral()
}

dependencies {
    implementation("dev.aika:guil-ui:0.1.0")
}
```

`guil-ui` includes `guil-layout`. For standalone layout, use `dev.aika:guil-layout:0.1.0`.

## Quick Start

```java
import dev.aika.guil.Node;

var first = Node.leaf().size(100, 50);
var second = Node.leaf().size(100, 50);
var row = Node.row(first, second).gap(10);
row.computeLayout(800, 600); // second.layout().x() == 110
```

For UI integration, build an `Element` with `Ui`, supply a `UiHost` and `PaintCanvas`, and forward host input to `UiRuntime`. The [Java2D demo panel](examples/java2d/src/main/java/dev/aika/guil/examples/java2d/DemoPanel.java) shows the complete integration.

## Demos

Run with JDK 17. Java2D and Minecraft need a desktop session. For Minecraft Fabric 1.20.1, set `JAVA_HOME` to JDK 17 and open **GUIL Example** from the title screen.

```bash
./gradlew :examples:java2d:run
./gradlew :examples:minecraft-fabric:runClient
```

Build and serve the web demo, then open [127.0.0.1:8000](http://127.0.0.1:8000) in a browser with WebAssembly GC support.

```bash
./gradlew :examples:web:assemble
python3 -m http.server 8000 --bind 127.0.0.1 --directory examples/web/build/site
```

## Development

```bash
./gradlew check
```

`./gradlew publish` publishes a snapshot by default. Set `-PreleaseVersion=<version>` to select a version. Publishing uses the `aikaReleasesAuthHeaderName` and `aikaReleasesAuthHeaderValue` Gradle properties.

## License

[MIT](LICENSE)
