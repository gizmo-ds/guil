# Gizmo's UI Library

English | [简体中文](README.zh-CN.md)

**Gizmo's UI Library** (GUIL) is a zero-dependency Java 17 UI and layout library:

- **`guil-layout`** — Flexbox, CSS Grid, and Block layout engine ported from [Taffy](https://github.com/DioxusLabs/taffy).
- **`guil-ui`** — Host-independent retained UI runtime with reactive state, controls, theming, and CSS styling, built on `guil-layout`.

## Installation

```kotlin
repositories {
    maven("https://maven.aika.dev/releases")
    mavenCentral()
}

dependencies {
    implementation("dev.aika:guil-ui:0.1.0") // transitively includes guil-layout
    // Or standalone layout only:
    // implementation("dev.aika:guil-layout:0.1.0")
}
```

## Java2D Demo

Run the example with JDK 17 in a desktop session. It renders `guil-ui` with Java2D and forwards Swing input events to the UI runtime.

```bash
./gradlew :examples:java2d:run
```

## Web Demo

Build the example with JDK 17, then serve the generated site over HTTP. TeaVM compiles GUIL to WebAssembly GC, and the example uses Canvas 2D for drawing and text measurement.

```bash
./gradlew :examples:web:assemble
python3 -m http.server 8000 --bind 127.0.0.1 --directory examples/web/build/site
```

Click **Increment** to fill the grid or type in the field and press **Enter** to submit. Browser input methods deliver committed text to the GUIL field. Open the demo in a browser with WebAssembly GC support at [127.0.0.1:8000](http://127.0.0.1:8000).

Below the controls, the layout examples show Flexbox wrapping, Grid column spans, and Block flow with percentage widths. Resize the browser to see the Flexbox items reflow.

## Minecraft Fabric Demo

Run the Minecraft 1.20.1 example in a desktop session with `JAVA_HOME` pointing to JDK 17.

```bash
./gradlew :examples:minecraft-fabric:runClient
```

Open **GUIL Example** from the title screen. **Flexbox**, **Grid**, and **Block** open separate screens showing row wrapping, column spans, and vertical flow with percentage widths. The **Counter** screen has an **Increment** button you can click or activate with **Tab** followed by **Enter** or **Space**. Press **Esc** to return to the example menu.

## UI Runtime (`guil-ui`)

```java
import dev.aika.guil.ui.Element;
import dev.aika.guil.ui.Ui;
import dev.aika.guil.ui.UiHost;
import dev.aika.guil.ui.UiRuntime;

Element counter = scope -> {
    var count = scope.state(0);
    return Ui.column(
        Ui.text(count, v -> "Count: " + v),
        Ui.button("Increment").onClick(() -> count.set(count.get() + 1))
    ).style(s -> s.padding(12).gap(8));
};

UiHost host = () -> text -> measureWithHostFont(text);
try (var runtime = new UiRuntime(counter, host, width, height)) {
    runtime.render(canvas, mouseX, mouseY);
}
```

- **Host integration**: Implement `UiHost` (`TextMeasurer` plus optional `UiTheme`) and `PaintCanvas` using viewport logical pixels for both drawing and pointer coordinates.
- **Input & lifecycle**: Forward events to `mouseDown`, `mouseUp`, `mouseMove`, `mouseDrag`, `mouseScroll`, `keyDown`, and `charTyped` (each returns `true` if consumed). Call `resize` when viewport dimensions change, `invalidateTextMetrics` when font metrics change, and `clearFocus` on host blur. `UiRuntime` and `State` are single-threaded.
- **Built-in factories**: `Ui.row`, `Ui.column`, `Ui.scroll` / `scrollHorizontal` / `scrollBoth`, `Ui.list`, `Ui.text` / `multilineText` / `richText`, `Ui.button`, `Ui.checkbox`, `Ui.slider`, `Ui.textField`, and `Ui.custom`.

### Text input, overlays, and lists

- Forward modifier flags using `runtime.keyDown(key, modifiers)` with `KeyModifiers`, and Unicode input using `runtime.charTyped(codePoint)`. Implement `UiHost.clipboardText()` and `clipboardText(String)` for system clipboard integration. GUIL provides a runtime-local clipboard when the host leaves the default methods in place. For styled text metrics, override `TextMeasurer.measure(TextSpan)` alongside `PaintCanvas.drawSpan`.
- Use `node.tooltip(() -> Ui.text("Help"))` for a delayed tooltip near the cursor. `runtime.showOverlay(content, x, y)` opens an interactive layer in viewport coordinates. `runtime.showModal(content, x, y)` blocks input to lower layers and dismisses on unhandled Escape by default. Use `dismissOnEscape(false)` to keep it open or `dismissOnBackdropClick(true)` to dismiss on an outside primary click. Pass a detached node and close the returned `UiOverlay` to dismiss it programmatically. `showTooltip` opens an input-transparent layer explicitly.
- Custom painters draw within `PaintContext.visibleBounds()`. Use `CustomPainter.clipped(painter)` to have GUIL apply a local clip around a painter that may draw outside those bounds.
- Use `Ui.list(items, key, builder, updater)` to reuse nodes when item order changes. `Ui.virtualList(items, rowHeight, key, builder, updater)` returns a vertical scroll view that mounts a small window of fixed-height rows. Give it a constrained height and use unique, stable keys. State kept only in a row can be discarded when it leaves the window.

### Embedded panels and host rendering

- Set the panel rectangle with `runtime.setViewport(x, y, width, height)`. Drawing, pointer coordinates, and `hitTest` use host logical pixels. Overlay positions are relative to the viewport. Use `capturesPointerAt` when deciding whether to forward a pointer press to the host, and `focus(field)` to focus a control programmatically. HUDs can call `render(canvas)` without a cursor.
- Use `overlay.onClose(listener)` to synchronize application state when any dismissal route closes an overlay. `overlay.isClosed()` is already true when the listener runs.
- Override the shadow-aware `PaintCanvas` methods to draw text shadows, and override `unwrap(Class<T>)` to expose a typed host drawing context. `UiTheme.textShadow` sets the default, `UiStyle.textShadow` overrides it, and painters can read one `PaintContext.nanoTime()` value per frame.
- Use `Ui.hostText(...)` to delegate measurement and drawing of native text to the host. For GUIL text, set per-line paragraph alignment with `TextNode.align(...)`. Call `invalidateTextMetrics()` when the host font changes.
- Use `Ui.grid` for automatic grid placement and `Ui.stack` for overlapping children. `Ui.spacer()` expands in a flex container; `Ui.spacer(size)` and `Ui.divider()` provide fixed space and a one-pixel rule. Buttons accept rich text or child nodes. Use `Slider.onCommit` for actions that should run when a drag finishes or a key adjusts the value.
- Wrap related state updates in `runtime.batch(...)` to defer their notifications until the outermost batch finishes. `scope.derived(source, mapper)` returns a `ReadOnlyState` for one-way bindings. Two-way control bindings use a writable `State`. Standalone layout nodes can carry application metadata through `Node.userData(...)`.

### CSS Styling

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

```java
import dev.aika.guil.ui.CssParser;
import dev.aika.guil.ui.Ui;
import java.nio.file.Path;

var parser = new CssParser().register("fill-color", CssParser::parseColor);
var sheet = parser.parse(Path.of("hud.css"));

var bar = Ui.custom(ctx -> {
    var b = ctx.bounds();
    int fill = ctx.node().style().property("fill-color", Integer.class);
    ctx.canvas().fillRect(b.left(), b.top(), b.left() + b.width() / 2, b.bottom(), fill);
}).style(sheet.styleFor(".health-bar.low"));
```

`CssStyleSheet.styleFor(target)` matches compound selectors (`type`, `#id`, `.class`, `*`, without combinators) in CSS specificity and source order, editing only declared properties. For inline rules, pass `parser.parseDeclarations("gap: 4px; color: #fff")` to `.style(...)`. Built-in properties cover box sizing and spacing, Flexbox, `grid-template-columns` / `grid-template-rows`, and ARGB hex colors (`#rgb`, `#rgba`, `#rrggbb`, `#rrggbbaa`, `transparent`); lengths accept `px`, `%`, `0`, and `auto`.

## Standalone Layout (`guil-layout`)

```java
import dev.aika.guil.AvailableSpace;
import dev.aika.guil.Node;
import dev.aika.guil.Track;

// Flexbox
var first = Node.leaf().size(100, 50);
var second = Node.leaf().size(100, 50);
var row = Node.row(first, second).gap(10);
row.computeLayout(800, 600); // second.layout().x() == 110

// CSS Grid
var sidebar = Node.leaf().height(40);
var content = Node.leaf().height(40);
var grid = Node.grid(sidebar, content)
    .columnTracks(Track.px(240), Track.fr(1))
    .gapX(12)
    .width(600);
grid.computeLayout(600, 400); // content.layout().x() == 252, width() == 348

// Custom leaf measurement & invalidation
var label = Node.leaf(input -> measureText("Hello GUIL", input.resolvedWidthOr(Float.POSITIVE_INFINITY)));
var root = Node.column(label).width(120);
root.computeLayout(AvailableSpace.available(120), AvailableSpace.maxContent());

label.invalidateMeasure();
root.computeLayout(AvailableSpace.available(120), AvailableSpace.maxContent());
```

- `Node.row()`, `Node.flex()`, and `Node.column()` stretch auto-sized items along the cross axis by default. `Ui.row()` and `Ui.column()` use the same default. Set `alignItems(Align.CENTER)` to center items along that axis.
- `computeLayout` runs on a root node (`parent() == null`) and commits immutable `Layout` snapshots across the tree.
- `node.layout()` returns parent-relative border-box geometry; `node.absoluteBounds()` returns root-relative `Rect` bounds. `Node` trees are single-threaded.

## Build & Test

Requires JDK 17:

```bash
./gradlew check
```

## Publish to Maven

Both repositories use the `aikaReleasesAuthHeaderName` and `aikaReleasesAuthHeaderValue` Gradle properties for HTTP header authentication.

```bash
./gradlew publish                                  # 0.1.0-SNAPSHOT → /snapshots
./gradlew publish -PreleaseVersion=0.1.1-SNAPSHOT   # 0.1.1-SNAPSHOT → /snapshots
./gradlew publish -PreleaseVersion=0.1.1            # 0.1.1 → /releases
```

## License

[MIT](LICENSE)
