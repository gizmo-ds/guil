# Gizmo's UI Library

GUIL is a zero-dependency UI and layout library for Java 17, designed primarily for Minecraft mods.

English | [简体中文](README.zh-CN.md)

- [`guil-layout`](guil-layout) provides Flexbox, CSS Grid, and Block layout. It started as a port of Taffy 0.12.2 and incorporates fixes and features through [Taffy 0.16.1 and `main` (`6d53ad8f`)](https://github.com/DioxusLabs/taffy/commit/6d53ad8f1512974d8bdeb9d1a298702388106173).
- [`guil-ui`](guil-ui) adds a host-independent UI runtime with reactive state and built-in controls.

## Installation

Publish to Maven Local from the checkout with `./gradlew :guil-layout:publishToMavenLocal :guil-ui:publishToMavenLocal`.

```kotlin
repositories {
    mavenLocal()
}

dependencies {
    implementation("dev.aika:guil-ui:0.1.0-SNAPSHOT")
}
```

`guil-ui` brings in `guil-layout` transitively. For standalone layout, use `dev.aika:guil-layout:0.1.0-SNAPSHOT`.

## Quick Start

### Layout

```java
import dev.aika.guil.Node;

var first = Node.leaf().size(100, 50);
var second = Node.leaf().size(100, 50);
var row = Node.row(first, second).gap(10);
row.computeLayout(800, 600); // second.layout().x() == 110
```

Nodes now default to `Position.STATIC`. Add `.relative()` to apply a node's insets or make it the containing block for absolute descendants. An absolute node uses its nearest positioned ancestor, and a fixed node uses the viewport supplied to `computeLayout`. `Layout.x()` and `Layout.y()` are relative to the direct parent. GUIL's UI continues to apply scrolling and clipping along the UI tree. Sticky offsets require scroll state from the caller.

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

Supply a `UiHost` and `PaintCanvas`, call `render` from each host frame, and forward pointer events to `mouseDown` and `mouseUp`. See the [Fabric screen](examples/minecraft-fabric/src/main/java/dev/aika/guil/examples/fabric/DemoScreen.java) for a complete integration.

## Demos

Run the Minecraft Fabric 1.20.1 demo with JDK 17 and open **GUIL Example** from the title screen. Java2D and Web demos are also in [`examples`](examples).

```bash
./gradlew :examples:minecraft-fabric:runClient
```

## Layout verification

Run `./gradlew check`. The generated suite runs 6,208 cases from Taffy `main` at `6d53ad8f`. It checks geometry and any provided scroll ranges for Flexbox, Grid, Block, standalone leaves, and mixed layouts across both text directions and box-sizing modes. The [fixture manifest](guil-layout/src/test/resources/dev/aika/guil/generated/manifest.json) records exclusions and the fixtures' upstream revision.

[JMH 1.37 results](guil-layout/src/jmh/java/dev/aika/guil/bench/GuilLayoutBenchmark.java) for `6d721e0` on an AMD Ryzen 7 5700X, Linux x86-64, and Temurin 17.0.21.1.

| Scenario | Throughput (ops/s) | Allocation (B/op) |
| --- | ---: | ---: |
| Build the sample tree | 74,279 | 72,416 |
| First layout on a fresh tree | 1,413 | 2,003,300 |
| Relayout without changes | 133,750,218 | 32 |
| Relayout after invalidating one measured leaf | 1,762 | 1,444,084 |

First-layout allocations include building the tree during setup.

```bash
./gradlew :guil-layout:jmh --args="-bm thrpt -tu s -t 1 -wi 3 -w 1s -i 5 -r 1s -f 2 -jvmArgs '-Xms256m -Xmx512m' -prof gc"
```

## License

[MIT](LICENSE)
