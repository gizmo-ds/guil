# Gizmo's UI Library · UI runtime

[Back to README](../README.md) · English | [简体中文](ui.zh-CN.md) · [Layout](layout.md) · [Minecraft](minecraft.md)

[Host](#connect-a-host) · [Lists & scrolling](#lists-and-scrolling) · [Responsive](#responsive-layout) · [Labels](#styled-labels) · [CSS](#css-styles) · [Themes](#apply-a-theme) · [RTL](#right-to-left-layout) · [Modals](#modals-and-overlays) · [Input](#input-and-cursors) · [Mounting](#mount-a-subtree) · [Transforms](#scale-origin) · [Painting](#wrap-subtree-painting)

## Connect a host

Run `Settings.java` with `guil-ui` and `guil-layout` on the classpath. Frame 1 prints `Volume: 50`; clicking the checkbox prints `Muted`.

![Clicking Mute changes Volume: 50 to Muted and leaves the slider halfway.](images/ui-settings.svg)

```java
import dev.aika.guil.Size;
import dev.aika.guil.ui.*;

public class Settings implements PaintCanvas {
    public static void main(String[] args) {
        UiHost host = () -> text -> new Size(text.length() * 6, 10);
        var canvas = new Settings();
        Element settings = scope -> {
            var mute = scope.state(false);
            var volume = scope.state(50.0);
            var status = scope.derived(mute, volume,
                (off, level) -> off ? "Muted" : "Volume: " + level.intValue());
            return Ui.column(
                Ui.checkbox("Mute", mute),
                Ui.slider(0, 100, volume).tooltip(() -> Ui.text("Volume")).step(1),
                Ui.text(status, value -> value)
            ).style(s -> s.fillWidth().gap(4));
        };

        try (var runtime = new UiRuntime(settings, host, 240, 120)) {
            runtime.render(canvas);
            runtime.mouseDown(8, 8, 0);
            runtime.mouseUp(8, 8, 0);
            runtime.render(canvas);
        }
    }

    public void drawText(String text, int x, int y, int color, boolean shadow) { System.out.println(text); }
    public void fillRect(int left, int top, int right, int bottom, int color) {}
    public void pushClip(int left, int top, int right, int bottom) {}
    public void popClip() {}
}
```

- **Host & canvas:** Implement 5-arg `drawText` on [PaintCanvas](../guil-ui/src/main/java/dev/aika/guil/ui/PaintCanvas.java) (4-arg `drawText` / `drawSpan` omit shadow) and maintain a clip stack for windowed hosts — see [DemoPanel](../examples/java2d/src/main/java/dev/aika/guil/examples/java2d/DemoPanel.java). Use the same font, scale, and logical coordinates for [UiHost](../guil-ui/src/main/java/dev/aika/guil/ui/UiHost.java), input, and drawing.
- **Lifecycle:** Keep one `UiRuntime` on the UI thread. Call `resize(w, h)` or `viewport(x, y, w, h)` on resize, `render(canvas, mouseX, mouseY)` each frame, and `close()` on teardown.

## Lists and scrolling

Replace `settings` above with `search`. `scope.derived` recomputes whenever `query` changes.

![Typing C leaves only Compass and Clock in the list.](images/ui-search.svg)

```java
Element search = scope -> {
    var items = java.util.List.of("Compass", "Clock", "Map", "Torch");
    var query = scope.state("");
    var matches = scope.derived(query, q -> items.stream()
        .filter(name -> name.startsWith(q)).toList());
    return Ui.column(
        Ui.textField(query).placeholder("Search"),
        Ui.scroll(Ui.list(matches, Ui::text)).style(s -> s.height(60)),
        Ui.button("Clear").onClick(() -> query.set(""))
    ).style(s -> s.gap(4));
};
```

- **Long lists:** Swap `Ui.scroll(Ui.list(...))` for fixed-height `Ui.virtualList` with a stable unique key per item:

```java
Ui.virtualList(matches, 16, name -> name, Ui::text,
    (name, row) -> ((TextNode) row).text(name)).style(s -> s.height(60))
```

- **Variable-height lists:** Use `Ui.variableVirtualList` with a positive pixel height estimate (constant or per-item function, excluding gaps and padding), immutable snapshots, and stable unique keys. Prepended items keep the scroll position anchored; `.stickToBottom(true)` follows new items while scrolled to the bottom:

```java
record Message(long id, String text) { }
var messages = scope.state(List.of(new Message(1, "Hello")));
Ui.variableVirtualList(messages, 32, Message::id, m -> Ui.multilineText(m.text()),
    (m, row) -> ((TextNode) row).text(m.text()))
    .stickToBottom(true).style(s -> s.fillWidth().height(240));
```

- **Fixed data:** `Ui.variableVirtualList(items, 32, Message::id, m -> Ui.multilineText(m.text()))` reads a plain `List<Message>` once at construction. It needs no `UiScope` or update callback. You can also pass a per-item estimate function.
- **Reveal a control:** Call `scrollView.scrollIntoView(node)` to scroll one view, or `runtime.focusAndReveal(node[, showFocusRing])` to scroll all enclosing views and focus the target (returns `true` only if focus succeeds; does not switch hidden tabs or create unmounted virtual rows).
- **Horizontal scroll views:** On `Ui.scrollHorizontal(child)`, `.verticalWheelAsHorizontal(false)` lets an outer scroll view handle vertical wheel input, and `.reserveHorizontalScrollbar(true)` reserves track space below the content only while the bar is visible. Hide bars with `view.showScrollbar(false)`.

## Responsive layout

Build different subtrees from the container's available content size (excluding padding and borders):

```java
var card = Ui.responsiveWidth(width -> width < 200
    ? Ui.column(image(), description())
    : Ui.row(image(), description()));

var panel = Ui.responsive(size -> size.width() < 200 || size.height() < 120
    ? compactView()
    : fullView());
```

- **`Ui.responsiveWidth` vs. `Ui.responsive`:** `responsiveWidth` fills width, sizes height to its child, and rebuilds only on width changes (use inside vertical `ScrollView`s). `responsive` fills its parent and rebuilds on width or height changes.
- **State & sizing:** Rebuilds replace the child, so keep state that should survive resizes outside the builder. Keep the branched dimension constrained by the parent or an explicit style—if the returned child determines it, layout can oscillate.

## Styled labels

Buttons, checkboxes, collapsible headers, and tabs accept plain strings or `TextContent` (`RichText` / `HostText`):

```java
var title = RichText.of(TextSpan.colored("Audio", 0xff55ccff));
var panel = Ui.collapsible(title, Ui.checkbox("Mute"));
var tabs = Ui.tabs(new Tabs.Tab(title, panel));
```

- Update or bind labels in place via `label(state, fn)` or `labelContent(state, fn)` (tabs take the zero-based index first, e.g. `tabs.label(0, "Sound")`).
- For `Dropdown` / `CycleButton` options, use `Ui.dropdownContent` or `Ui.cycleButtonContent`, or update by index (`dropdown.label(0, "Auto")`). Call `runtime.invalidateTextMetrics()` after a font reload to resize open menus.
- `TextField` and `TextArea` accept `String` or `TextContent` placeholders. `placeholder()` returns `TextContent`.
- `Ui.text(content)` creates an unwrapped node for either kind of `TextContent`. Use `Ui.text(content, true, TextHorizontalAlign.END)` for wrapping and end alignment.

## CSS styles

Parse once and apply selectors explicitly via `styleFor`:

```java
var sheet = new CssParser().parse("""
    button { height: 22px; }
    .primary { background-color: #345578; color: #ffffff; }
    """);
var actions = Ui.row(
    Ui.button("Cancel").style(sheet.styleFor("button")),
    Ui.button("Save").style(sheet.styleFor("button.primary"))
).style(s -> s.gap(6));
```

Clear individual `UiStyle` color overrides by passing `null` (e.g. `hoverBackgroundColor(null)`), or call `noBackground()` to clear all four background states.

## Apply a theme

Copy the active theme with `toBuilder()` to preserve host painters:

```java
var theme = runtime.theme().toBuilder()
    .buttonHoverBackground(0xFF345578)
    .inputTextColor(0xFFF0F4F8)
    .invalidBorderColor(0xFFFF7755)
    .metrics(m -> m.scrollbarThickness(8)
        .dropdownArrowWidth(19).dropdownArrowLayout(IndicatorLayout.END)
        .dropdownMenuInset(1)
        .tabGap(4).tabPadding(5, 8).tabContentGap(8)
        .tabIconSize(14).tabIconGap(4).tabArrowWidth(22))
    .textFieldSurfacePainter(ctx -> {
        var b = ctx.bounds();
        ctx.canvas().fillRect(b.left(), b.top(), b.right(), b.bottom(), 0xFF202830);
    })
    .sliderPainter(ctx -> {
        var b = ctx.bounds();
        var thumb = ((Slider) ctx.node()).thumbBounds();
        ctx.canvas().fillRect(b.left(), b.top(), b.right(), b.bottom(), 0xFF303840);
        ctx.canvas().fillRect(thumb.left(), b.top(), thumb.right(), b.bottom(), 0xFF77CCFF);
    })
    .checkboxPainter(ctx -> {
        var box = (Checkbox) ctx.node();
        var b = box.indicatorBounds();
        ctx.canvas().fillRect(b.left(), b.top(), b.right(), b.bottom(),
            box.checked() ? 0xFF77CCFF : 0xFF303840);
    }).build();
runtime.theme(theme);
```

- **Scope & metrics:** Use `panel.theme(theme)` for a subtree and `panel.theme(null)` to inherit (menus, tooltips, and anchored overlays follow their source node). `UiMetrics` holds layout and hit-testing dimensions (`scrollbarThickness`, `dropdownMenuInset`, `dropdownArrow*`, `cycleIndicator*`, `tab*`); color- or painter-only theme changes skip relayout.
- **Editors & bars:** `textFieldSurfacePainter` and `textAreaSurfacePainter` keep text, selection, and caret (`painter(...)` on the control and `textFieldPainter` / `textAreaPainter` take full control). `inputTextColor` styles editor text and caret (`null` restores theme text color). `ProgressBar.fillColor()` and `NumberField.invalidBorderColor()` return explicit overrides (`null` = inherit/fallback, `0` = transparent).
- **Indicators & tabs:** `dropdownArrowPainter` and `cycleIndicatorPainter` paint the indicator slot (`IndicatorLayout.INLINE` centers with the label; `END` pins to the trailing edge; read `((IndicatorButton) ctx.node()).indicatorBounds()` in button surface painters). `dropdownHighlightedTextColor` styles the keyboard-highlighted option. Add tab icons via `new Tabs.Tab("Grid", page, iconPainter)` and customize overflow arrows with `tabArrowPainter((ctx, left) -> ...)`.
- **Custom nodes:** Use `Ui.custom(painter)` and update or clear it via `CustomNode.painter(...)`.

## Right-to-left layout

Set `direction(Direction.RTL)` or CSS `direction: rtl` on the root or any subtree:

```java
import dev.aika.guil.Direction;
import dev.aika.guil.ui.Ui;

var settings = Ui.column(
    Ui.checkbox("השתק"),
    Ui.text("v2.1").style(s -> s.direction(Direction.LTR))
).style(s -> s.direction(Direction.RTL).fillWidth());
```

- **Default & inheritance:** Inheriting roots use `UiHost.defaultDirection()` (default `LTR`); call `runtime.invalidateDirection()` when switching languages (and `invalidateTextMetrics()` if the font or scale also changes). Children and anchored overlays inherit direction (anchored overlays align to the start edge; `moveTo(x, y)` still uses viewport top-left). Custom painters can query `ctx.node().direction()` or `ctx.node().isRtl()`.
- **Alignment & scrolling:** `TextHorizontalAlign.START` aligns right and `END` aligns left in RTL, while `LEFT` and `RIGHT` stay physical. `ScrollView.scrollX()` measures distance from the right (start) edge, so `0` shows the rightmost content.
- **Host text:** Pass strings in logical order; the host handles shaping/bidi within each span, and `HostText.paint` receives physical alignment (`START` = left).
- **Mixed-direction editing:** `TextField` and `TextArea` default to one direction per hard line. If your renderer reorders glyphs, return a stable `TextLineLayout` from `TextMeasurer.layoutLine(text, direction)` (line-local UTF-16 offsets, physical left-edge coordinates, or `null` to fall back). Return `VisualTextLineLayout` (including for empty lines) to also support caret affinity (`hitTest`, `caretX(TextCaret)`, `editor.caret()`), physical arrow stepping (`moveLeft` / `moveRight`; `Home`/`End`/`Ctrl+Arrow` stay logical), and disjoint selections (`selectionRanges` in left-to-right order). Call `runtime.invalidateTextMetrics()` when shaping rules change. See [Java2dText](../examples/java2d/src/main/java/dev/aika/guil/examples/java2d/Java2dText.java) and [MinecraftTextLine](../examples/minecraft-fabric/src/main/java/dev/aika/guil/minecraft/fabric/MinecraftTextLine.java) for host implementations.

## Modals and overlays

Run inside an input callback; Escape, clicking the backdrop, or calling `dialog.close()` dismisses the modal:

```java
var close = Ui.button("OK");
var panel = Ui.column(Ui.text("Saved"), close)
    .style(s -> s.padding(8).gap(4).backgroundColor(0xFF202830));
var dialog = runtime.showModal(panel, 24, 16)
    .backdrop(0x80000000).dismissOnBackdropClick(true);
close.onClick(dialog::close);
```

For reusable `AnimatedOverlay`, toggle visibility with `overlay.open(true)` / `overlay.open(false)` (`isOpen()` turns `false` as soon as the exit animation starts).

## Input and cursors

Return `true` in the host key handler when GUIL consumes the key, a modal is open, or a text editor has focus:

```java
boolean handleKey(UiRuntime runtime, UiKey key, int modifiers) {
    return runtime.keyDown(key, modifiers)
        || runtime.capturesKeyboard()
        || runtime.capturesTextInput();
}
```

- **Keys & text:** Use `keyDown(key)`, `keyDown(key, shift)`, or a `KeyModifiers` bitmask (`CONTROL | SHIFT`), and forward Unicode code points via `charTyped(int)`. Custom focusable editors can override `CustomInputHandler.capturesTextInput(UiNode)`.
- **Cursors:** Map `runtime.cursorAt(mouseX, mouseY)` to native cursors (see [DemoPanel](../examples/java2d/src/main/java/dev/aika/guil/examples/java2d/DemoPanel.java)). Override per node with `node.cursor(CursorShape.GRAB).dragCursor(CursorShape.GRABBING)` or per coordinate with `node.cursorResolver((x, y) -> ...)` (`null` falls back / clears). On `TextNode`, call `spanIndexAt(x, y)` to hit-test `RichText.spans()`.
- **Focus ring:** Check `ctx.focusVisible()` for keyboard focus rings and `ctx.focused()` for edit state. Tab/arrow navigation and `runtime.focus(node, true)` show the indicator; pointer focus and `runtime.focus(node)` hide it.

## Mount a subtree

`mount` attaches an `Element` with its own state scope and returns the mounted child:

```java
var parent = runtime.root();
var extra = parent.mount(settings);
var remove = Ui.button("Remove").onClick(() -> parent.remove(extra));
extra.add(remove);
```

- Call `mount` on a mounted container outside measurement and painting. Removing a subtree or closing the runtime disposes bindings, stops animations, and runs `scope.onDispose`.
- Use `parent.replaceChildren(...)` to replace children while keeping retained ones mounted, and `runtime.isMounted(node)` to check ownership.
- Create subtree-scoped animations with `scope.animated(initialValue, motion)`, then call `animateTo(target)` or `snapTo(target)` (all animation types live in `dev.aika.guil.ui`).

## Scale origin

Pin the bottom center of a node while scaling it:

```java
var marker = Ui.column(Ui.text("20 / 20"))
    .transformOrigin(0.5, 1)
    .visual(v -> v.scale(0.75));
```

`transformOrigin(x, y)` takes fractions in `[0, 1]` from the box's top-left (default `(0.5, 0.5)`), skips layout, applies before translation, and requires `PaintCanvas.supportsTransforms()` to return `true`.

## Wrap subtree painting

Override `interceptsSubtree` and `paintSubtree` on `PaintCanvas` to wrap rendering of selected nodes (GUIL skips scene and overlay roots):

```java
@Override
public boolean interceptsSubtree(UiNode node) {
    return node.parent().parent() == null;
}

@Override
public void paintSubtree(UiNode node, Runnable paint) {
    System.out.println("Begin " + node.bounds());
    try {
        paint.run();
    } finally {
        System.out.println("End " + node.bounds());
    }
}
```

Call `paint.run()` synchronously once and restore host state in `finally` (including for [nested calls](../guil-ui/src/test/java/dev/aika/guil/ui/SubtreePaintingTest.java)). Host effects do not affect layout or hit-testing.
