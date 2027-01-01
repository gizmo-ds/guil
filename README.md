# Gizmo's UI Library

English | [简体中文](README.zh-CN.md) · [Installation](#installation) · [Quick start](#quick-start) · [Examples](#run-the-examples) · [Benchmarks](#compatibility-and-benchmarks) · [Changelog](CHANGELOG.md)

Zero-dependency UI and layout library for Java 17, built primarily for Minecraft mods.

| Module | What it provides | Guide | Maven |
| --- | --- | --- | --- |
| [`guil-layout`](guil-layout) | Flexbox, CSS Grid, and Block layout aligned with [Taffy](https://github.com/DioxusLabs/taffy) | [Layout](docs/layout.md) | [![](https://img.shields.io/maven-metadata/v?metadataUrl=https%3A%2F%2Fmaven.aika.dev%2Freleases%2Fdev%2Faika%2Fguil%2Fguil-layout%2Fmaven-metadata.xml&strategy=releaseProperty&label=guil-layout&color=blue)](https://maven.aika.dev/?repository=releases&path=dev%2Faika%2Fguil%2Fguil-layout) |
| [`guil-ui`](guil-ui) | Host-independent UI runtime, reactive state, GCSS styling, and controls | [UI runtime](docs/ui.md) | [![](https://img.shields.io/maven-metadata/v?metadataUrl=https%3A%2F%2Fmaven.aika.dev%2Freleases%2Fdev%2Faika%2Fguil%2Fguil-ui%2Fmaven-metadata.xml&strategy=releaseProperty&label=guil-ui&color=blue)](https://maven.aika.dev/?repository=releases&path=dev%2Faika%2Fguil%2Fguil-ui) |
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

GUIL is still `0.x`, so minor releases can break source and binary compatibility.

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

**GCSS (GUIL Cascading Style Sheets)** uses familiar CSS syntax to style GUIL controls and their parts, not the browser DOM. See [how GCSS differs from Web CSS](docs/ui.md#how-gcss-differs-from-web-css).

**Controls are unstyled.** GUIL handles layout, focus and input, but does not load a skin. The counter below uses the host’s text rendering. To draw the button background without replacing its label, use [GCSS](docs/ui.md#gcss-styles) or register a [theme painter](docs/ui.md#painters) with `surfacePainter("button", painter)`. The [demo sheet](examples/shared/src/main/resources/guil-demo.gcss) belongs to the examples, not `guil-ui`.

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

For a single choice, use [radio buttons](docs/ui.md#radio-buttons) to show all options or a [dropdown](docs/ui.md#custom-dropdown-options) to save space. [Virtualize long menus](docs/ui.md#virtualized-dropdowns) to mount only the rows near the viewport.

Use `Ui.slider(...)` for one value or a [range slider](docs/ui.md#range-sliders) for an interval. Pair it with two number fields to enter exact bounds.

## Run the examples

- [Fabric](examples/minecraft-fabric) — `./gradlew :examples:minecraft-fabric:runClient`, then choose **GUIL Example** on the title screen.
- [Java2D](examples/java2d) — `./gradlew :examples:java2d:run` (toggle **Light mode** to switch themes; use `JAVA_TOOL_OPTIONS=-Duser.language=ar` to preview RTL).
- [Web](examples/web) — `./gradlew :examples:web:webSite` (builds TeaVM WebAssembly output to `examples/web/build/site`).

## Compatibility and benchmarks

`guil-layout` passes **6,604** layout fixtures generated from Taffy 0.16.1+ (`6d53ad8f`). They cover Flexbox, Grid, Block, containment, LTR/RTL and both box-sizing modes. The [fixture manifest](guil-layout/src/test/resources/dev/aika/guil/generated/manifest.json) lists the excluded CSS `float` and `clear` cases.

### Layout time across Java engines

GUIL took **34.1% less time** than taffy-java for the first Grid layout and **34.9% less** for the first Flexbox layout. Single-leaf relayouts took about **15% less time** in both samples. In the Flexbox sample, Yoga took about 4 µs less than GUIL for a single-leaf relayout.

[GUIL `703e71b`](https://github.com/gizmo-ds/guil/tree/703e71bee98c66fe8ce487caf801323b47a8d01c/guil-layout) · [vfyjxf/taffy-java `b27a968`](https://github.com/vfyjxf/taffy-java/tree/b27a968e014f65a7d6277f04aba5c2857cdc6a7d) · [AppliedEnergistics/yoga `6e419a3`](https://github.com/AppliedEnergistics/yoga/tree/6e419a3e407469e02fadbda6eb1ccce88b626318)

| Layout | Time (lower is better) | GUIL | taffy-java | Yoga |
| --- | --- | ---: | ---: | ---: |
| Grid | First layout (µs/op) | 241.37 | 366.27 | — |
| Grid | Single-leaf relayout (µs/op) | 77.02 | 90.35 | — |
| Grid | Unchanged call (ns/op) | 8.14 | 10.17 | — |
| Grid | Build tree (µs/op) | 17.76 | 18.93 | — |
| Flexbox | First layout (µs/op) | 250.58 | 384.98 | 260.37 |
| Flexbox | Single-leaf relayout (µs/op) | 33.15 | 38.98 | 29.05 |
| Flexbox | Unchanged call (ns/op) | 8.81 | 10.46 | 54.30 |
| Flexbox | Build tree (µs/op) | 14.94 | 20.02 | 32.31 |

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
