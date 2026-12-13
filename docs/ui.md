# Gizmo's UI Library · UI runtime

[Back to README](../README.md) · English | [简体中文](ui.zh-CN.md) · [Layout](layout.md) · [Minecraft](minecraft.md)

[Lists](#filter-a-list-as-you-type) · [CSS](#reuse-css-styles) · [Modals](#show-a-modal) · [Input](#route-keyboard-shortcuts) · [Themes](#apply-a-theme) · [Mounting](#mount-a-subtree) · [Scaling](#set-the-scale-origin) · [Painting](#wrap-subtree-painting)

## Connect a host

Run `Settings.java` with `guil-ui` and `guil-layout` on the classpath. The first frame prints `Volume: 50`. The simulated click checks the box and the next frame prints `Muted`.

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
                Ui.slider(0, 100, volume).step(1),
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

    public void drawText(String text, int x, int y, int color) { System.out.println(text); }
    public void fillRect(int left, int top, int right, int bottom, int color) {}
    public void pushClip(int left, int top, int right, int bottom) {}
    public void popClip() {}
}
```

This console host skips fills and clipping. For a window, implement [PaintCanvas](../guil-ui/src/main/java/dev/aika/guil/ui/PaintCanvas.java) with a clip stack. Use the same font and scale for [UiHost](../guil-ui/src/main/java/dev/aika/guil/ui/UiHost.java) measurements and drawing. See [DemoPanel](../examples/java2d/src/main/java/dev/aika/guil/examples/java2d/DemoPanel.java) for Java2D.

Keep one `UiRuntime` on the UI thread. Call `runtime.resize(width, height)` on resize, `runtime.render(canvas, mouseX, mouseY)` each frame and `runtime.close()` on removal. Use the same logical coordinates for input and drawing.

## Filter a list as you type

Use `search` in place of `settings` in the example above. `scope.derived` recomputes the results whenever the query changes.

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

For long lists, replace the `Ui.scroll` line with a fixed-height `Ui.virtualList`. Use a unique, stable key per row. Here the names are unique and each row is 16 pixels tall.

```java
Ui.virtualList(matches, 16, name -> name, Ui::text,
    (name, row) -> ((TextNode) row).text(name)).style(s -> s.height(60)),
```

## Reuse CSS styles

Parse the rules once. Pass a selector to `styleFor` for each node you want to style.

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

## Show a modal

Run this in a click handler. The button, Escape and a click outside the panel all close the modal.

```java
var close = Ui.button("OK");
var panel = Ui.column(Ui.text("Saved"), close)
    .style(s -> s.padding(8).gap(4).backgroundColor(0xFF202830));
var dialog = runtime.showModal(panel, 24, 16)
    .backdrop(0x80000000).dismissOnBackdropClick(true);
close.onClick(dialog::close);
```

> The next five examples require `guil-ui` 0.3.0 or later.

## Route keyboard shortcuts

In the host’s key handler, return `true` to block the host shortcut if GUIL consumed the key, a modal is open or a text editor has focus.

```java
boolean handleKey(UiRuntime runtime, UiKey key, int modifiers) {
    return runtime.keyDown(key, modifiers)
        || runtime.capturesKeyboard()
        || runtime.capturesTextInput();
}
```

Always forward character events to `runtime.charTyped(codePoint)`. `TextField` and `TextArea` report text capture automatically. A focusable custom editor can override `CustomInputHandler.capturesTextInput(UiNode)` to return `true` while editing.

## Apply a theme

Copy the current theme to preserve other host painters. This paints a field background, a full-height slider thumb and a checkbox indicator.

```java
var theme = runtime.theme().toBuilder()
    .buttonHoverBackground(0xFF345578)
    .inputTextColor(0xFFF0F4F8)
    .scrollbarThickness(8)
    .tabArrowWidth(22)
    .tabArrowPainter((ctx, left) -> {
        var b = ctx.bounds();
        int bg = ctx.pressed() ? 0xFF256997 : ctx.hovered() ? 0xFF345578 : 0xFF202830;
        ctx.canvas().fillRect(b.left(), b.top(), b.right(), b.bottom(), bg);
        int x = b.left() + b.width() / 2, y = b.top() + b.height() / 2;
        int dx = left ? -2 : 2;
        ctx.canvas().strokePolyline(new double[]{x - dx, y - 4, x + dx, y, x - dx, y + 4},
            3, 2, ctx.disabled() ? 0xFF627080 : 0xFF77CCFF);
    })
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

- `textFieldSurfacePainter` keeps the placeholder, text, selection and caret. Full painters take priority, first `TextField.painter`, then `textFieldPainter`. `textAreaPainter` already paints only the surface.
- Both control rectangles are unclipped and share the untransformed coordinates of `PaintContext.bounds()`.
- `inputTextColor` sets the text and caret color in `TextField`, `TextArea` and the editor inside `NumberField`. Explicit text styles on the control or its ancestors take priority. Pass `null` to follow the theme text color again. Disabled text and placeholders keep their own colors.
- `tabArrowWidth` sets the width of each `Tabs` overflow button. It defaults to 16 logical pixels and is capped at a quarter of the strip. `tabArrowPainter` draws the entire button. `left` is true for the left button, and `ctx.disabled()` is true at the scroll limit or when the control is disabled. Pass `null` to restore the default painter.
- `scrollbarThickness` takes a positive integer and defaults to 4 logical pixels. The horizontal scrollbar paints last and receives clicks in the shared corner. Use `view.showScrollbar(false)` to hide the bars.
- In `progressBarPainter`, read `Integer fill = ((ProgressBar) ctx.node()).fillColor()` and fall back to `ctx.theme().accentColor()` only when `fill == null`. A value of `0` means transparent.
- Use `panel.theme(theme)` for one subtree and `panel.theme(null)` to inherit again. Menus, tooltips and anchored overlays follow their source node.

## Mount a subtree

Append a second settings panel with its own state. `mount` returns the actual child, so you can remove it directly.

```java
var parent = runtime.root();
var extra = parent.mount(settings);
var remove = Ui.button("Remove").onClick(() -> parent.remove(extra));
extra.add(remove);
```

Call `mount` on a mounted container outside measurement and painting. Detaching the subtree or closing the runtime releases bindings, stops animations and runs `scope.onDispose` callbacks. If creation or initial binding fails, GUIL discards the candidate and its scope. Other callback changes remain.

## Set the scale origin

Keep the bottom center of a marker fixed while scaling it.

```java
var marker = Ui.column(Ui.text("20 / 20"))
    .transformOrigin(0.5, 1)
    .visual(v -> v.scale(0.75));
```

`transformOrigin(x, y)` measures fractions of the layout box from its top left. Both coordinates must be in `[0, 1]` and default to `(0.5, 0.5)`. The origin follows the box as it resizes. Translation applies after scaling. Changing the origin skips layout and takes effect without interpolation, even during a transition. The backend must return `true` from `PaintCanvas.supportsTransforms()`.

## Wrap subtree painting

Add these methods to a `PaintCanvas` implementation to log painting of direct children of the root. GUIL skips scene and overlay roots and asks about each child before checking opacity.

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

The parent’s clip and transform are active. Call `paint.run()` synchronously once to apply the local transform and draw the subtree. Restore host state in `finally`, including for [nested calls](../guil-ui/src/test/java/dev/aika/guil/ui/SubtreePaintingTest.java). Host effects leave layout and hit testing unchanged.
