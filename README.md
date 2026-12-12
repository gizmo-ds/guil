# Gizmo's UI Library

English | [简体中文](README.zh-CN.md)

Zero-dependency UI and layout library for Java 17, built primarily for Minecraft mods.

- [`guil-layout`](guil-layout) — Flexbox, CSS Grid, and Block layout engine aligned with [Taffy](https://github.com/DioxusLabs/taffy) (`6d53ad8f`, 0.16.1+).
- [`guil-ui`](guil-ui) — Host-independent UI runtime with reactive state, CSS styling, and built-in controls.

## Installation

Add the repository to `build.gradle.kts`:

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

### Mounting a subtree

Call `mount` on a mounted container to append an element with its own state. Each call returns the element's root as a direct child, so you can remove it by identity.

```java
var parent = runtime.root();
var secondCounter = parent.mount(counter);
// Later, when the second counter is no longer needed
parent.remove(secondCounter);
```

Detaching the subtree or closing the runtime releases its bindings and animations and runs its `onDispose` callbacks. If construction or initial binding throws, GUIL removes the failed child and disposes its scope. Other changes made by your callbacks remain in effect.

### Subtree rendering

To draw a panel into an offscreen surface, select it in `PaintCanvas.interceptsSubtree(node)` and override `paintSubtree(node, paint)`. The parent clip and transform are already active. Call `paint.run()` once before returning to draw the panel with its local transform, children and foreground. Restore the previous surface in `finally`. The runtime skips these hooks for scene and overlay roots. Host effects leave layout and hit testing unchanged.

## Theming

Build a theme with `UiTheme.DEFAULT.toBuilder()`, or call `toBuilder()` on an existing theme. Apply it to the whole runtime with `runtime.theme(theme)`, or to a subtree with `node.theme(theme)`. Pass `null` to `node.theme` to resume inheritance. Dropdown menus, GUIL hover tooltips, and anchored overlays inherit the theme of their source node.

## Minecraft

The [Fabric example](examples/minecraft-fabric) includes a copyable client adapter for Minecraft Java 1.20.1.

### Screens

Extend `MinecraftScreen` for a GUIL screen, or use `MinecraftUi` to embed GUIL in an existing screen. Call `init` on each screen initialization to refresh font metrics and keep the mounted state. Forward input to GUIL first, pass unhandled events to vanilla, and close the adapter when the screen is removed.

### Container Screens

Extend `MinecraftContainerScreen` to keep vanilla inventory rendering and gestures. After `super.init()`:

- `bindSlot(slot, node)` aligns a slot with a mounted node.
- `registerPanel(node)` reserves space for a panel, and `getExclusionRects()` returns its visible screen bounds.

See the [EMI, JEI, and REI adapter snippets](examples/minecraft-fabric/README.md) for the rectangle conversions.

## Examples

- **Fabric** — run `./gradlew :examples:minecraft-fabric:runClient`.
  - Choose **GUIL Example** on the title screen. **Layout** covers Flexbox, Grid, sizing, positioning, and overflow. **UI** covers state, controls, containers, overlays, animation, and **Native Controls** with vanilla skins and an item tooltip.
  - To try the EMI integration, open the inventory in a Survival world, choose **GUIL EMI Demo**, and toggle the side panel to see the item list make room for it. Widen the window or lower the GUI scale if the toggle is hidden. EMI is a dependency of the example only.
- **Java2D** — run `./gradlew :examples:java2d:run`.
- **Web** — run `./gradlew :examples:web:webSite` to build a TeaVM WebAssembly site into `examples/web/build/site`.

## Compatibility & Benchmarks

`guil-layout` passes **6,604** generated layout fixtures from Taffy (`6d53ad8f`), covering Flexbox, Grid, Block, containment, LTR/RTL, and both box-sizing modes (excluding CSS `float`/`clear`; see [manifest.json](guil-layout/src/test/resources/dev/aika/guil/generated/manifest.json)).

[JMH 1.37](guil-layout/src/jmh/java/dev/aika/guil/bench/GuilLayoutBenchmark.java) results for `989e130` (AMD Ryzen 7 5700X, Linux x86-64, Temurin 17.0.21.1).

| Scenario | Throughput (ops/s) | Allocation (B/op) |
| --- | ---: | ---: |
| Build sample tree | 72,325 | 76,672 |
| First layout (fresh tree)* | 4,024 | 709,450 |
| Relayout (unchanged) | 130,120,099 | 32 |
| Relayout (single leaf invalidated) | 12,570 | 161,552 |

*\*First-layout allocations include building the tree during setup.*

## License

[MIT](LICENSE)
