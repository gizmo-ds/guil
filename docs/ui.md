# Gizmo's UI Library · UI runtime

[Back to README](../README.md) · English | [简体中文](ui.zh-CN.md) · [Layout](layout.md) · [Minecraft](minecraft.md)

[Lists](#filter-a-list-as-you-type) · [CSS](#reuse-css-styles) · [Modals](#show-a-modal) · [Input](#route-keyboard-shortcuts) · [Themes](#apply-a-theme) · [Mounting](#mount-a-subtree) · [Scaling](#set-the-scale-origin) · [Painting](#wrap-subtree-painting)

## Connect a host

> These examples use the current development build. For a published version, open this guide at the matching Git tag.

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

Implement the five-argument `drawText` once. Call `canvas.drawText("OK", x, y, color)` or `canvas.drawSpan(span, x, y, color)` without a shadow. Pass `true` as the last argument to request one.

This console host skips fills and clipping. For a window, implement [PaintCanvas](../guil-ui/src/main/java/dev/aika/guil/ui/PaintCanvas.java) with a clip stack. Use the same font and scale for [UiHost](../guil-ui/src/main/java/dev/aika/guil/ui/UiHost.java) measurements and drawing. See [DemoPanel](../examples/java2d/src/main/java/dev/aika/guil/examples/java2d/DemoPanel.java) for Java2D.

Keep one `UiRuntime` on the UI thread. Call `runtime.resize(width, height)` on resize or `runtime.viewport(x, y, width, height)` to move the origin as well. Call `runtime.render(canvas, mouseX, mouseY)` each frame and `runtime.close()` on removal. Use the same logical coordinates for input and drawing.

## Share styled labels

Buttons, checkboxes, collapsible headers and tabs accept a string or `TextContent` (`RichText` or the host's `HostText`). Each control owns its label node.

```java
var title = RichText.of(TextSpan.colored("Audio", 0xff55ccff));
var panel = Ui.collapsible(title, Ui.checkbox("Mute"));
var tabs = Ui.tabs(new Tabs.Tab(title, panel));
```

Use `label(state, formatter)` for strings or `labelContent(state, formatter)` for rich or host text. Rebinding updates just that label. Tabs take the page index first, as in `tabs.label(0, "Sound")`.

Use `Ui.dropdownContent(options, formatter)` or `Ui.cycleButtonContent(options, formatter)` for `TextContent` options. The formatter runs once per option. Update or bind individual options by index, for example `dropdown.label(0, "Auto")` or `dropdown.labelContent(0, title, t -> t)`. Call `runtime.invalidateTextMetrics()` after a font reload to resize open menus.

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

For a reusable `AnimatedOverlay`, call `overlay.open(true)` to show it and `overlay.open(false)` to dismiss it. `overlay.isOpen()` becomes false as soon as the exit animation starts.

## Route keyboard shortcuts

In the host’s key handler, return `true` to block the host shortcut if GUIL consumed the key, a modal is open or a text editor has focus.

```java
boolean handleKey(UiRuntime runtime, UiKey key, int modifiers) {
    return runtime.keyDown(key, modifiers)
        || runtime.capturesKeyboard()
        || runtime.capturesTextInput();
}
```

Use `runtime.keyDown(key)` for an unmodified key or `runtime.keyDown(key, shift)` for a boolean Shift flag. Combine multiple `KeyModifiers` flags with `|`, as in `KeyModifiers.CONTROL | KeyModifiers.SHIFT`.

Forward each Unicode code point as an `int` to `runtime.charTyped(codePoint)`. `TextField` and `TextArea` report text capture automatically. A focusable custom editor can override `CustomInputHandler.capturesTextInput(UiNode)` to return `true` while editing.

Map `runtime.cursorAt(mouseX, mouseY)` to a native cursor in the host. It respects modal layers and clipping and ignores tooltips. Hosts can give `CursorShape.DISABLED` a distinct shape and fall back to `DEFAULT` for unsupported hints. See the [Java2D example](../examples/java2d/src/main/java/dev/aika/guil/examples/java2d/DemoPanel.java).

On a node with a drag handler, use `node.cursor(CursorShape.GRAB).dragCursor(CursorShape.GRABBING)`. Once dragging starts, the drag cursor follows capture until release or cancellation. Pass `null` to clear either override. Setting a cursor alone leaves click and drag handling unchanged.

Read `ctx.focusVisible()` for keyboard focus rings and `ctx.focused()` for editing state. Tab navigation and handled arrow keys show the indicator. Pointer focus and `runtime.focus(node)` hide it. Use `runtime.focus(node, true)` to request it explicitly.

## Scroll to a control

Mount `form` below, then call `runtime.focusAndReveal(name)` from an input handler to scroll every enclosing view and focus the editor.
For arrow-key navigation, call `runtime.focusAndReveal(row, true)` to show the keyboard focus outline after scrolling. The one-argument call hides it.

```java
var name = Ui.textField().placeholder("Name");
var form = Ui.scroll(Ui.textField().placeholder("Email"),
    Ui.textField().placeholder("Phone"), Ui.textField().placeholder("Address"), name)
    .style(s -> s.height(60));
```

`form.scrollIntoView(name)` stops at `form` without requesting focus. It returns `true` when at least part of the target is visible within that view. Both methods scroll from the inside out using measured bounds, including rows of different heights. `focusAndReveal` returns `true` only when focus succeeds. It leaves hidden tabs alone and cannot create unmounted virtual rows.

`runtime.isMounted(node)` checks ownership. Hidden, disabled and clipped nodes still count, including overlay content retained for an exit animation.

## Apply a theme

Copy the current theme to preserve other host painters. This paints a field background, a full-height slider thumb and a checkbox indicator.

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
    .dropdownArrowPainter(ctx -> {
        var b = ctx.bounds();
        ctx.canvas().fillRect(b.left(), b.top(), b.left() + 1, b.bottom(), ctx.textColor());
        int x = b.left() + b.width() / 2, y = b.top() + b.height() / 2;
        ctx.canvas().strokePolyline(new double[]{x - 3, y - 2, x, y + 2, x + 3, y - 2},
            3, 1, ctx.textColor());
    })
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

`UiMetrics` holds layout, clipping and hit-testing settings. Use `metrics(m -> ...)` to edit individual settings or `metrics(existingMetrics)` to share them between themes. Changing only colors or painters preserves control bounds.

- `textFieldSurfacePainter` keeps the placeholder, text, selection and caret. Full painters take priority, first `TextField.painter`, then `textFieldPainter`. `textAreaPainter` already paints only the surface.
- Both control rectangles are unclipped and share the untransformed coordinates of `PaintContext.bounds()`.
- `inputTextColor` sets the text and caret color in `TextField`, `TextArea` and the editor inside `NumberField`. Explicit text styles on the control or its ancestors take priority. Pass `null` to follow the theme text color again. Disabled text and placeholders keep their own colors.
- `NumberField.invalidBorderColor` overrides the theme. Pass `null` to inherit again or `0` for transparent.
- `dropdownArrowPainter` and `cycleIndicatorPainter` replace the default `▾` and `↻`. Each receives the trigger button as `ctx.node()` and a clipped slot. On `UiMetrics`, `dropdownArrowWidth` and `cycleIndicatorWidth` default to `-1` for the measured glyph and leading space; use `0` to hide the slot or a positive width to reserve space. Remove any duplicate arrow from your button surface painter.
- In a trigger's surface painter, use `((IndicatorButton) ctx.node()).indicatorBounds()` to keep the focus ring clear of the slot. The rectangle uses the same coordinates as `ctx.bounds()` and is empty when the slot is hidden.
- On `UiMetrics`, `dropdownMenuInset(1)` reserves one logical pixel on each side for a frame drawn by `dropdownMenuPainter`. Options and the scrollbar stay inside that frame while scrolling. Clicks on the frame keep the menu open without selecting an option. The default inset is `0`.
- `dropdownHighlightedTextColor` sets the text color of the keyboard-highlighted option, which can differ from the selected option. Pass `null` to follow `controlBackground` again or `0` for transparent.
- On `UiMetrics`, `dropdownArrowLayout` and `cycleIndicatorLayout` default to `IndicatorLayout.INLINE`, which centers the label and indicator together. `END` pins the slot to the right edge of the content area and uses its full height. The label is centered in the remaining space and clips before the slot. With the theme above, `dropdown.button().style(s -> s.size(120, 20).padding(3, 0))` gives the painter a 19 × 14 slot starting at (101, 3) relative to the button.
- Add a `CustomPainter` with `new Tabs.Tab("Grid", page, iconPainter)`. On `UiMetrics`, `tabIconSize` defaults to `12` and `tabIconGap` to `4` (omit the icon or set its size to `0` to reserve no space), and `tabGap(2)`, `tabPadding(6, 10)` (vertical, horizontal) and `tabContentGap(6)` set the strip spacing. Changing global or subtree theme dimensions reflows the controls while retaining selection and page state.
- On `UiMetrics`, `tabArrowWidth` sets the width of each `Tabs` overflow button. It defaults to 16 logical pixels and is capped at a quarter of the strip. `tabArrowPainter` draws the entire button. `left` is true for the left button, and `ctx.disabled()` is true at the scroll limit or when the control is disabled. Pass `null` to restore the default painter.
- On `UiMetrics`, `scrollbarThickness` takes a positive integer and defaults to 4 logical pixels. The horizontal scrollbar paints last and receives clicks in the shared corner. Use `view.showScrollbar(false)` to hide the bars.
- `Ui.scrollHorizontal(child)` converts vertical wheel input to horizontal scrolling by default. Use `.verticalWheelAsHorizontal(false)` to let an enclosing page handle the vertical wheel. Horizontal input and scrollbar dragging still work.
- On `Ui.scrollHorizontal(child)`, `.reserveHorizontalScrollbar(true)` reserves the current theme's track thickness below the content only while the scrollbar is visible. This overrides a fixed `scrollbarWidth` on the view.
- `ProgressBar.fillColor()` and `NumberField.invalidBorderColor()` return the explicit override. Pass `null` to clear it. In `progressBarPainter`, fall back to `ctx.theme().accentColor()` only when `fillColor()` returns `null`. A value of `0` means transparent.
- Each `UiStyle` color can be cleared independently. For example, `hoverBackgroundColor(null)` clears only the hover override. `noBackground()` clears all four background colors.
- Use `Ui.custom(painter)` for custom-drawn nodes, and update or clear the callback with `CustomNode.painter(...)`.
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

Use `parent.replaceChildren(first, second)` to replace the child list. Children included again stay mounted.

Call `scope.animated(initialValue, motion)` to create an `AnimatedDouble` tied to the subtree. Use `value.animateTo(target)` to start moving or `value.snapTo(target)` to jump immediately. Import animation types from `dev.aika.guil.ui`.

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
