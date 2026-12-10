# Gizmo's UI Library

GUIL is currently designed primarily for Minecraft mods. It can run in other hosts, where it may be less convenient to use.

English | [简体中文](README.zh-CN.md)

Gizmo's UI Library (GUIL) is a zero-dependency UI and layout library for Java 17.

- [`guil-layout`](guil-layout) provides Flexbox, CSS Grid, and Block layout, ported from [Taffy 0.12.2 (`bb351fc`)](https://github.com/DioxusLabs/taffy/commit/bb351fcc056c93dbb967292acc4242a5d1c46b3c).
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

Open **GUIL Example → Native Controls** to see localized `Component` labels, vanilla click sounds, and the vanilla button skin.

To reserve space in JEI, REI, or EMI, give the overlay mod the nonempty `UiNode.visibleBounds()` of your visible GUIL panels after layout. The bounds already include the origin configured on `UiRuntime`. Convert them to screen coordinates if your host applies a separate offset when drawing.

Build and serve the web demo, then open [127.0.0.1:8000](http://127.0.0.1:8000) in a browser with WebAssembly GC support.

```bash
./gradlew :examples:web:assemble
python3 -m http.server 8000 --bind 127.0.0.1 --directory examples/web/build/site
```

## Development

```bash
./gradlew check
```

### Layout test coverage

The generated layout tests check node positions and sizes against 1,104 Taffy fixtures, each in four variants combining LTR and RTL with `border-box` and `content-box` sizing. The 4,416 cases cover Flexbox (2,252), Grid (1,132), Block (868), standalone leaves (56), and mixed layouts including Block/Flexbox (28), Block/Grid (56), and Grid/Flexbox (24).

The [fixture manifest](guil-layout/src/test/resources/dev/aika/guil/generated/manifest.json) lists CSS float/clear and Rust-specific serialization as exclusions.

### Layout benchmarks

The results below come from one local run of the [JMH 1.37 benchmarks](guil-layout/src/jmh/java/dev/aika/guil/bench/GuilLayoutBenchmark.java) on an AMD Ryzen 7 5700X, Linux x86-64, and Temurin 17.0.21.1. Each of the two JVM forks uses one thread, three 1-second warmup iterations, and five 1-second measurement iterations.

| Scenario | Throughput (ops/s) | Allocation (B/op) |
| --- | ---: | ---: |
| Build the sample tree | 71,965 | 81,040 |
| First layout on a fresh tree | 1,101 | 2,374,673 |
| Relayout without changes | 133,288,985 | 32 |
| Relayout after invalidating one measured leaf | 1,408 | 1,741,777 |

For first layout, the GC profiler's allocation count includes creation of the fresh tree in per-invocation setup.

```bash
./gradlew :guil-layout:jmh --args="-bm thrpt -tu s -t 1 -wi 3 -w 1s -i 5 -r 1s -f 2 -jvmArgs '-Xms256m -Xmx512m' -prof gc"
```

## License

[MIT](LICENSE)
