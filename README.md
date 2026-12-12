# Gizmo's UI Library

English | [简体中文](README.zh-CN.md) · [Quick start](#quick-start) · [Guides](#guides) · [Examples](#run-the-examples) · [Benchmarks](#compatibility-and-benchmarks) · [Changelog](CHANGELOG.md)

Zero-dependency UI and layout library for Java 17, built primarily for Minecraft mods.

- [`guil-layout`](guil-layout) — Flexbox, CSS Grid, and Block layout engine aligned with [Taffy](https://github.com/DioxusLabs/taffy).
- [`guil-ui`](guil-ui) — Host-independent UI runtime with reactive state, CSS styling, and built-in controls.

## Installation

Add the repository to `build.gradle.kts`.

```kotlin
repositories {
    maven("https://maven.aika.dev/releases")
}
```

Then add the module you need, replacing `<version>` with the version shown in its badge.

**Layout only** [![](https://img.shields.io/maven-metadata/v?metadataUrl=https%3A%2F%2Fmaven.aika.dev%2Freleases%2Fdev%2Faika%2Fguil%2Fguil-layout%2Fmaven-metadata.xml&strategy=releaseProperty&label=guil-layout&color=blue)](https://maven.aika.dev/?repository=releases&path=dev%2Faika%2Fguil%2Fguil-layout)

```kotlin
dependencies {
    implementation("dev.aika.guil:guil-layout:<version>")
}
```

**UI runtime** (includes `guil-layout`) [![](https://img.shields.io/maven-metadata/v?metadataUrl=https%3A%2F%2Fmaven.aika.dev%2Freleases%2Fdev%2Faika%2Fguil%2Fguil-ui%2Fmaven-metadata.xml&strategy=releaseProperty&label=guil-ui&color=blue)](https://maven.aika.dev/?repository=releases&path=dev%2Faika%2Fguil%2Fguil-ui)

```kotlin
dependencies {
    implementation("dev.aika.guil:guil-ui:<version>")
}
```

## Quick Start

### Layout

```java
import dev.aika.guil.Node;

var first = Node.leaf().size(100, 50);
var second = Node.leaf().size(100, 50);
var row = Node.row(first, second).gap(10);
row.computeLayout(800, 600); // second.layout().x() == 110
```

### UI

Supply a `UiHost` (`host`) for text measurement and a `PaintCanvas` (`canvas`) for drawing. See [Connecting a host](docs/ui.md#connect-a-host) for a working example.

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

## Guides

- [Layout](docs/layout.md) — Size a sidebar, span grid columns, position a badge and remeasure content.
- [UI runtime](docs/ui.md) — Connect a host, apply themes, mount elements and wrap subtree painting.
- [Minecraft integration](docs/minecraft.md) — Use the Fabric 1.20.1 adapter, bind inventory slots and reserve panel space in recipe viewers.

## Run the examples

- [Fabric](examples/minecraft-fabric) — Run `./gradlew :examples:minecraft-fabric:runClient` and choose **GUIL Example** on the title screen.
- [Java2D](examples/java2d) — Run `./gradlew :examples:java2d:run`.
- [Web](examples/web) — Run `./gradlew :examples:web:webSite` to build the TeaVM WebAssembly site in `examples/web/build/site`.

## Compatibility and benchmarks

`guil-layout` passes **6,604** layout fixtures generated from Taffy 0.16.1+ (`6d53ad8f`). They cover Flexbox, Grid, Block, containment, LTR/RTL and both box-sizing modes. The [fixture manifest](guil-layout/src/test/resources/dev/aika/guil/generated/manifest.json) lists the excluded CSS `float` and `clear` cases.

[JMH 1.37](guil-layout/src/jmh/java/dev/aika/guil/bench/GuilLayoutBenchmark.java) results for `989e130` (AMD Ryzen 7 5700X, Linux x86-64, Temurin 17.0.21.1).

| Scenario | Throughput (ops/s) | Allocation (B/op) |
| --- | ---: | ---: |
| Build sample tree | 72,325 | 76,672 |
| First layout (fresh tree) | 4,024 | 709,450 |
| Relayout (unchanged) | 130,120,099 | 32 |
| Relayout (single leaf invalidated) | 12,570 | 161,552 |

The first-layout allocation figure includes building the tree during setup.

Run `./gradlew :guil-layout:jmh` from the repository root to benchmark your checkout. The default run reports average time per operation. The table above reports throughput.

## License

[MIT](LICENSE)
