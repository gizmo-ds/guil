# Gizmo's UI Library

**GUIL** (Gizmo's UI Library) is a zero-dependency Java 17 library with two modules. `guil-layout` implements Flexbox, CSS Grid, Block, and Measured Leaf layout, ported from Rust [Taffy](https://github.com/DioxusLabs/taffy) `v0.12.2` (commit `bb351fcc056c93dbb967292acc4242a5d1c46b3c`, Cargo features `std,taffy_tree,flexbox,grid,block_layout,calc,content_size`). `guil-ui` adds retained components (`Ui.column`, `Ui.row`, `Ui.text`, `Ui.multilineText`, `Ui.richText`, `Ui.button`, `Ui.checkbox`, `Ui.slider`, `Ui.textField`, `Ui.scroll`, `Ui.custom`, `Ui.list`), themeable styling (`UiStyle`, `UiTheme`), reactive `State<T>` bindings, and input handling over a host-provided canvas and text measurer.

## Installation

Run `./gradlew publishToMavenLocal` to install both modules locally. Use `guil-layout` for standalone layout, or choose `guil-ui` to bring in both modules.

```kotlin
repositories {
    mavenLocal()
    mavenCentral()
}

dependencies {
    implementation("dev.aika:guil-layout:0.1.0-SNAPSHOT")
    // For components, state, and input: implementation("dev.aika:guil-ui:0.1.0-SNAPSHOT")
}
```

## UI Quick Start

```java
import dev.aika.guil.ui.Element;
import dev.aika.guil.ui.Ui;

Element counter = scope -> {
    var count = scope.useState(0);
    return Ui.column(
        Ui.text(count, value -> "Count: " + value),
        Ui.button("Increment").onClick(() -> count.set(count.get() + 1))
    ).style(style -> style.padding(12).gap(8));
};
```

Mount the element with `new UiRuntime(counter, host, width, height)`. Supply a `TextMeasurer` and use the same font for `PaintCanvas.drawText`. Call `render(canvas, mouseX, mouseY)` with both drawing and pointer coordinates in the viewport's logical pixels.

Forward pointer and scroll events to `mouseDown`, `mouseUp`, `mouseMove`, `mouseDrag`, and `mouseScroll`. Forward keyboard and text input to `keyDown` (`UiKey`) and `charTyped`. Each method returns whether the UI consumed the event. Call `resize` on viewport changes, `invalidateTextMetrics` when font metrics change, `clearFocus` when the host loses focus, and `close` when the UI is removed. Use the runtime and mounted component state from a single thread.

### CSS stylesheets

Keep component styles together in a UTF-8 file such as `hud.css`.

```css
.health-bar {
    width: 80px;
    height: 6px;
    background-color: #333;
    fill-color: #8c4;
}

.health-bar.low {
    fill-color: #d44;
}
```

Load the stylesheet once and select its rules explicitly when creating a component. The selected rules edit the component's current style, so only declared properties change.

```java
import dev.aika.guil.ui.CssParser;
import dev.aika.guil.ui.Ui;

import java.nio.file.Path;

var parser = new CssParser().register("fill-color", CssParser::parseColor);
var sheet = parser.parse(Path.of("hud.css"));

var healthBar = Ui.custom(ctx -> {
    var box = ctx.bounds();
    int fill = ctx.node().style().property("fill-color", Integer.class);
    ctx.canvas().fillRect(box.left(), box.top(), box.left() + box.width() / 2, box.bottom(), fill);
}).style(sheet.styleFor(".health-bar.low"));
```

`styleFor` accepts a single component descriptor such as `button#save.primary` or `.health-bar.low`. Rules support type, ID, class and `*` selectors, including combinations on a single component and comma-separated groups. ID selectors outrank classes, which outrank types. When specificity ties, the later rule wins. Each call to `style(...)` applies an edit once. Include an explicit base value for any property you want to restore when applying a different descriptor later.

Built-in declarations cover box dimensions and spacing, Flexbox, basic Grid tracks, and colors including `color`, `background-color`, and `border-color`. Lengths accept `px`, `%`, `0`, and `auto` where the property allows it. Register application-specific properties before parsing and read their decoded values from `UiStyle` in your painter. Unknown properties and invalid values report a line and column. For inline declarations, pass `parser.parseDeclarations("gap: 4px; color: #fff")` directly to `.style(...)`.

## Layout Quick Start

### 1. Flexbox Row Layout

```java
import dev.aika.guil.Node;

var first = Node.leaf().size(100, 50);
var second = Node.leaf().size(100, 50);
var root = Node.row(first, second).gap(10);

root.computeLayout(800, 600);

// second.layout().x() == 110
// root.layout().width() == 210, root.layout().height() == 50
```

### 2. CSS Grid Layout

```java
import dev.aika.guil.Node;
import dev.aika.guil.Track;

var sidebar = Node.leaf().height(40);
var content = Node.leaf().height(40);
var grid = Node.grid(sidebar, content)
        .columnTracks(Track.px(240), Track.fr(1))
        .gapX(12)
        .width(600);

grid.computeLayout(600, 400);

// content.layout().x() == 252, content.layout().width() == 348
```

### 3. Measured Leaf & Invalidation

```java
import dev.aika.guil.AvailableSpace;
import dev.aika.guil.Node;
import dev.aika.guil.Size;

var text = new StringBuilder("Hi");
var label = Node.leaf(input -> {
    var width = input.availableWidth();
    int perLine = Math.max(1, text.length());
    if (width instanceof AvailableSpace.Definite finite) {
        perLine = Math.max(1, (int) (finite.value() / 10));
    } else if (width == AvailableSpace.Intrinsic.MIN_CONTENT) {
        perLine = 1;
    }
    int lines = Math.max(1, (int) Math.ceil((double) text.length() / perLine));
    return new Size(Math.min(text.length(), perLine) * 10, lines * 20);
}).padding(0, 8);
var root = Node.column(label).width(60);

root.computeLayout(AvailableSpace.available(60), AvailableSpace.maxContent());
// label.layout().height() == 20, label.layout().width() == 60

text.replace(0, text.length(), "Hello GUIL");
label.invalidateMeasure();
root.computeLayout(AvailableSpace.available(60), AvailableSpace.maxContent());
// label.layout().height() == 60, label.layout().width() == 60
```

## Core Concepts

- **Layout Constraints**: `computeLayout(float, float)` or `computeLayout(AvailableSpace, AvailableSpace)` with `AvailableSpace.available(px)`, `AvailableSpace.minContent()`, and `AvailableSpace.maxContent()`. Only root nodes (with `parent() == null`) can be laid out directly.
- **Measurement**: Leaf nodes can supply or dynamically update a `Measure` callback (`Node.leaf(measure)` or `node.measure(measure)`) receiving `MeasureInput` (`knownWidthOr`, `resolvedWidthOr`, `availableWidth`, etc.). Call `node.invalidateMeasure()` when external measured state changes.
- **Coordinates & Styles**: `LayoutStyle` (`dev.aika.guil`) and `UiStyle` (`dev.aika.guil.ui`) have distinct names so both modules import cleanly together. `Node.absoluteBounds()`, `absoluteX()`, and `absoluteY()` compute root-relative `Rect` bounds directly.
- **Snapshot Lifecycle**: `computeLayout(...)` computes and commits immutable `Layout` snapshots on each `Node`. Before the first successful layout, `hasLayout()` returns `false` and `layout()` / `unroundedLayout()` throw `IllegalStateException`. Once committed, snapshots remain readable even after style mutations, node detachment, or a failed layout rollback. `layoutRevision()` starts at `0`, becomes `1` on the first commit, and increments only when the node's published `Layout` actually changes.

## Taffy Parity & Test Generation

GUIL's test suite includes 4,416 offline generated layout cases ported from Taffy `v0.12.2` across 7 groups:

| Group | Cases |
| --- | ---: |
| `leaf` | 56 |
| `flex` | 2,252 |
| `block` | 868 |
| `grid` | 1,132 |
| `blockflex` | 28 |
| `blockgrid` | 56 |
| `gridflex` | 24 |
| **Total** | **4,416** |

Excluded upstream fixture groups:
- `float` (CSS floats are outside GUIL's layout scope)
- `serde` (serialization fixtures are not layout engine tests)

To regenerate the offline JSON fixtures from a local Taffy `v0.12.2` checkout:

```bash
./gradlew :guil-layout:generateLayoutTests -PtaffyReferenceDir=/path/to/taffy
```

## Verification

Run the full build, tests, Javadoc check, and local Maven publish:

```bash
./gradlew clean check javadoc publishToMavenLocal --offline
```

Verify the standalone consumer project against the published `mavenLocal()` artifact:

```bash
./gradlew -p ci/consumer check --offline
```

## Publishing a release

The `publish` task uploads both modules with the same release version.

Set `aikaReleasesAuthHeaderName` and `aikaReleasesAuthHeaderValue` in your
`~/.gradle/gradle.properties` to the header name and value required by
`https://maven.aika.dev/releases`. In CI, supply them through the environment
variables `ORG_GRADLE_PROJECT_aikaReleasesAuthHeaderName` and
`ORG_GRADLE_PROJECT_aikaReleasesAuthHeaderValue`.

To publish, pass the intended release version with `-PreleaseVersion`:

```bash
./gradlew publish -PreleaseVersion=0.1.0
```

## Benchmarks

Run JMH benchmarks (`-wi 3 -i 5 -f 1 -prof gc`):

```bash
./gradlew :guil-layout:jmh --offline
```

Measured on JDK `17.0.21+9` (OpenJDK 64-Bit Server VM) with JMH `1.37`:

| Benchmark | Mode | Score (`us/op`) | `gc.alloc.rate.norm` (`B/op`) |
| --- | --- | ---: | ---: |
| `GuilLayoutBenchmark.buildTree` | `avgt` | `15.956 ± 0.439` | `79920.009 ± 0.001` |
| `GuilLayoutBenchmark.firstLayout` | `avgt` | `953.217 ± 40.838` | `2404048.578 ± 0.026` |
| `GuilLayoutBenchmark.relayoutUnchanged` | `avgt` | `0.008 ± 0.001` | `32.000 ± 0.001` |
| `GuilLayoutBenchmark.relayoutSingleLeafDirty` | `avgt` | `821.258 ± 111.348` | `2081716.506 ± 0.148` |
