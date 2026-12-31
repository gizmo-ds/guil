# Gizmo's UI Library

English | [简体中文](README.zh-CN.md) · [Installation](#installation) · [Quick start](#quick-start) · [Examples](#run-the-examples) · [Benchmarks](#compatibility-and-benchmarks) · [Changelog](CHANGELOG.md)

Zero-dependency UI and layout library for Java 17, built primarily for Minecraft mods.

| Module | What it provides | Guide | Maven |
| --- | --- | --- | --- |
| [`guil-layout`](guil-layout) | Flexbox, CSS Grid, and Block layout aligned with [Taffy](https://github.com/DioxusLabs/taffy) | [Layout](docs/layout.md) | [![](https://img.shields.io/maven-metadata/v?metadataUrl=https%3A%2F%2Fmaven.aika.dev%2Freleases%2Fdev%2Faika%2Fguil%2Fguil-layout%2Fmaven-metadata.xml&strategy=releaseProperty&label=guil-layout&color=blue)](https://maven.aika.dev/?repository=releases&path=dev%2Faika%2Fguil%2Fguil-layout) |
| [`guil-ui`](guil-ui) | Host-independent UI runtime, reactive state, CSS styling, and controls | [UI runtime](docs/ui.md) | [![](https://img.shields.io/maven-metadata/v?metadataUrl=https%3A%2F%2Fmaven.aika.dev%2Freleases%2Fdev%2Faika%2Fguil%2Fguil-ui%2Fmaven-metadata.xml&strategy=releaseProperty&label=guil-ui&color=blue)](https://maven.aika.dev/?repository=releases&path=dev%2Faika%2Fguil%2Fguil-ui) |
| [`guil-graph`](guil-graph) | Optional node editor with zoomable canvas and connection policies | [Node editor](docs/graph.md) | [![](https://img.shields.io/maven-metadata/v?metadataUrl=https%3A%2F%2Fmaven.aika.dev%2Freleases%2Fdev%2Faika%2Fguil%2Fguil-graph%2Fmaven-metadata.xml&strategy=releaseProperty&label=guil-graph&color=blue)](https://maven.aika.dev/?repository=releases&path=dev%2Faika%2Fguil%2Fguil-graph) |
| [`guil-markdown`](guil-markdown) | Optional Markdown parser and renderer | [Markdown](docs/markdown.md) | [![](https://img.shields.io/maven-metadata/v?metadataUrl=https%3A%2F%2Fmaven.aika.dev%2Freleases%2Fdev%2Faika%2Fguil%2Fguil-markdown%2Fmaven-metadata.xml&strategy=releaseProperty&label=guil-markdown&color=blue)](https://maven.aika.dev/?repository=releases&path=dev%2Faika%2Fguil%2Fguil-markdown) |

Using GUIL in Minecraft? See the [Minecraft integration guide](docs/minecraft.md) (Fabric 1.20.1 adapter, inventory slots, and EMI/JEI/REI exclusions).

## Installation

Use the version shown on the module's Maven badge for `<version>`, and keep all GUIL modules on the same version. In `build.gradle.kts`, add the repository and the highest-level module you need; its dependencies are included automatically.

```kotlin
repositories {
    maven("https://maven.aika.dev/releases")
}

dependencies {
    implementation("dev.aika.guil:guil-layout:<version>")
    // implementation("dev.aika.guil:guil-ui:<version>")     // includes guil-layout
    // implementation("dev.aika.guil:guil-graph:<version>")  // includes guil-ui
    // implementation("dev.aika.guil:guil-markdown:<version>") // includes guil-ui
}
```

GUIL is still `0.x`, so minor releases can break source and binary compatibility. When upgrading from 0.4.0, read the breaking changes in the [0.5.0 changelog](CHANGELOG.md#050---2026-12-31) and recompile your mod.

## Quick start

### Layout

```java
import dev.aika.guil.Node;

var first = Node.leaf().size(100, 50);
var second = Node.leaf().size(100, 50);
var row = Node.row(first, second).gap(10);
row.computeLayout(800, 600); // second.layout().x() == 110
```

### UI

**Controls are unstyled.** GUIL handles layout, focus and input, but does not load a skin. The counter below uses the host’s text rendering. To draw the button background without replacing its label, use [CSS](docs/ui.md#css-styles) or register a [theme painter](docs/ui.md#painters) with `surfacePainter("button", painter)`. The [demo sheet](examples/shared/src/main/resources/guil-demo.css) belongs to the examples, not `guil-ui`.

Supply a `UiHost` (`host`) for text measurement and a `PaintCanvas` (`canvas`) for drawing — see [Connect a host](docs/ui.md#connect-a-host).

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

## Run the examples

- [Fabric](examples/minecraft-fabric) — `./gradlew :examples:minecraft-fabric:runClient`, then choose **GUIL Example** on the title screen.
- [Java2D](examples/java2d) — `./gradlew :examples:java2d:run` (toggle **Light mode** to switch themes; use `JAVA_TOOL_OPTIONS=-Duser.language=ar` to preview RTL).
- [Web](examples/web) — `./gradlew :examples:web:webSite` (builds TeaVM WebAssembly output to `examples/web/build/site`).

## Compatibility and benchmarks

`guil-layout` passes **6,604** layout fixtures generated from Taffy 0.16.1+ (`6d53ad8f`). They cover Flexbox, Grid, Block, containment, LTR/RTL and both box-sizing modes. The [fixture manifest](guil-layout/src/test/resources/dev/aika/guil/generated/manifest.json) lists the excluded CSS `float` and `clear` cases.

### Layout time across Java engines

On the Grid sample, GUIL took **61.5% less time** than taffy-java for the first layout and **83.2% less** for a single-leaf relayout. On the Flexbox sample, GUIL and Yoga took about the same time for the first layout. Yoga took about 6 µs less for a single-leaf relayout.

[GUIL `c5d1a96`](https://github.com/gizmo-ds/guil/tree/c5d1a967d9325eca56354a878960adec0ef13c02/guil-layout) · [vfyjxf/taffy-java `b594b52`](https://github.com/vfyjxf/taffy-java/tree/b594b52da83f60ca2b48db4d8b30e6889107c903) · [AppliedEnergistics/yoga `6e419a3`](https://github.com/AppliedEnergistics/yoga/tree/6e419a3e407469e02fadbda6eb1ccce88b626318)

| Layout | Time (lower is better) | GUIL | taffy-java | Yoga |
| --- | --- | ---: | ---: | ---: |
| Grid | First layout (µs/op) | 256.20 | 665.23 | — |
| Grid | Single-leaf relayout (µs/op) | 82.14 | 488.96 | — |
| Grid | Unchanged call (ns/op) | 8.32 | 8,442.70 | — |
| Grid | Build tree (µs/op) | 16.46 | 22.26 | — |
| Flexbox | First layout (µs/op) | 268.09 | 534.87 | 267.16 |
| Flexbox | Single-leaf relayout (µs/op) | 36.22 | 92.66 | 30.50 |
| Flexbox | Unchanged call (ns/op) | 8.09 | 9,230.74 | 56.71 |
| Flexbox | Build tree (µs/op) | 15.22 | 24.83 | 30.25 |

Both samples contain 24 cards. Grid uses 133 nodes at 1280 × 720. Flexbox uses 141 nodes at 1280 × 960. Yoga does not support Grid. Within each group, every node's pixel-rounded position and size matched across engines over 129 passes.

First layout excludes tree construction. Single-leaf relayout toggles one title between 20 and 40 px tall, marks it dirty and runs layout again. Unchanged calls still invoke the root layout API. Building the tree creates nodes, styles and callbacks without running layout. Both samples use synthetic text measurements and exclude rendering.

[Reproduce the comparison](benchmarks/README.md) · Run `bash benchmarks/run.sh` from the repository root.

### GUIL throughput and allocation

The [standalone benchmark](guil-layout/src/jmh/java/dev/aika/guil/bench/GuilLayoutBenchmark.java) uses the Grid sample in throughput mode. The unchanged case reuses the cached layout.

| Scenario | Throughput (ops/s) | Allocation (B/op) |
| --- | ---: | ---: |
| Build sample tree | 69,866 | 76,280 |
| First layout (fresh tree) | 3,877 | 710,339 |
| Relayout (unchanged) | 122,696,231 | 32 |
| Relayout (single leaf invalidated) | 12,043 | 161,857 |

The first-layout allocation figure includes building the tree during setup.

Run the GUIL throughput benchmark from the repository root. Without `--args`, the task reports average time per operation.

```sh
./gradlew :guil-layout:jmh --args='GuilLayoutBenchmark -bm thrpt -tu s -t 1 -f 2 -wi 5 -w 600ms -i 6 -r 500ms -jvmArgs "-Xms512m -Xmx512m" -prof gc'
```

### Test environment

- AMD Ryzen 7 5700X, Fedora Linux 45 x86-64, Temurin 17.0.21.1, G1 GC.
- JMH 1.37, two JVM forks per case, one worker thread and a 512 MiB heap per fork, 5 × 600 ms of warmup and 6 × 500 ms of measurement. Both tables report the median of 12 iteration scores.

## License

[MIT](LICENSE)
