# Gizmo's UI Library

English | [简体中文](README.zh-CN.md)

Zero-dependency UI and layout library for Java 17, built primarily for Minecraft mods.

- [`guil-layout`](guil-layout) — Flexbox, CSS Grid, and Block layout engine aligned with [Taffy](https://github.com/DioxusLabs/taffy) (`6d53ad8f`, 0.16.1+).
- [`guil-ui`](guil-ui) — Host-independent UI runtime with reactive state, CSS styling, and built-in controls.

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

Use `node.theme(theme)` to set a theme for a subtree and `node.theme(null)` to resume inheritance. Build a variant with `UiTheme.DEFAULT.toBuilder()` or with `toBuilder()` on an existing theme. Dropdown menus, GUIL hover tooltips, and anchored overlays inherit the theme of their source node.

The [Fabric example](examples/minecraft-fabric) includes a copyable client adapter for Minecraft Java 1.20.1. Its menu has two sections. **Layout** covers Flexbox, Grid, sizing, positioning, and overflow. **UI** covers state, controls, containers, overlays, animation, and a **Native Controls** screen with vanilla skins and an item tooltip. Additional Java2D and Web demos live in [`examples`](examples).

Extend `MinecraftScreen` for a GUIL screen, or use `MinecraftUi` to embed GUIL in an existing screen. Call `init` on each screen initialization to refresh font metrics and keep the mounted state. Forward input to GUIL first, pass unhandled events to vanilla, and close the adapter when the screen is removed.

Extend `MinecraftContainerScreen` to keep vanilla inventory rendering and gestures. After `super.init()`, use `bindSlot(slot, node)` to align a slot with a mounted node. Use `registerPanel(node)` to reserve space for a panel and `getExclusionRects()` to read its visible screen bounds. See the [EMI, JEI, and REI adapter snippets](examples/minecraft-fabric/README.md) for the rectangle conversions.

Run `./gradlew :examples:minecraft-fabric:runClient` to try the example with EMI. Open the inventory in a Survival world, choose **GUIL EMI Demo**, and toggle the side panel to see the item list make room for it. Widen the window or lower the GUI scale if the toggle is hidden. The EMI plugin and its development dependencies live in the Fabric example.

## Compatibility & Benchmarks

`guil-layout` passes **6,604** generated layout fixtures from Taffy (`6d53ad8f`), covering Flexbox, Grid, Block, containment, LTR/RTL, and both box-sizing modes (excluding CSS `float`/`clear`; see [manifest.json](guil-layout/src/test/resources/dev/aika/guil/generated/manifest.json)).

[JMH 1.37](guil-layout/src/jmh/java/dev/aika/guil/bench/GuilLayoutBenchmark.java) on commit `7b1e49c` (AMD Ryzen 7 5700X, Linux x86-64, Temurin 17.0.21.1):

| Scenario | Throughput (ops/s) | Allocation (B/op) |
| --- | ---: | ---: |
| Build sample tree | 72,068 | 76,672 |
| First layout (fresh tree)* | 4,039 | 709,450 |
| Relayout (unchanged) | 129,730,481 | 32 |
| Relayout (single leaf invalidated) | 12,801 | 161,553 |

*\*First-layout allocations include building the tree during setup.*

## License

[MIT](LICENSE)
