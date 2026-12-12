# Gizmo's UI Library · UI runtime

[Back to README](../README.md) · English | [简体中文](ui.zh-CN.md)

The [counter example](../README.md#ui) defines an `Element`. Each time GUIL mounts it, the element receives a fresh `UiScope` and builds a tree of `UiNode` objects. Keep the `UiRuntime` alive across frames so the counter retains its value.

> `guil-ui` 0.2.0 lacks the text capture query, control bounds helpers, text field surface painter, `UiNode.mount` and subtree rendering hooks described below. These APIs are available on this branch.

## Connect a host

The host supplies two objects to the counter example.

- [`UiHost`](../guil-ui/src/main/java/dev/aika/guil/ui/UiHost.java) measures text. Use the same font and scale for measurement and drawing. You can also provide a theme, clipboard access and interaction feedback.
- [`PaintCanvas`](../guil-ui/src/main/java/dev/aika/guil/ui/PaintCanvas.java) draws rectangles and text and manages the clip stack. Use the same logical coordinates for drawing and input.

Create the runtime on the UI thread. On that thread, call `runtime.resize(width, height)` when the viewport changes and `runtime.render(canvas, mouseX, mouseY)` each frame. Forward input events such as `mouseDown`, `mouseUp`, `keyDown` and `charTyped`. When the UI goes away, call `runtime.close()`.

See [DemoPanel](../examples/java2d/src/main/java/dev/aika/guil/examples/java2d/DemoPanel.java) for a complete Java2D implementation or follow the [Minecraft guide](minecraft.md).

Before running a host shortcut for an unhandled key, check `runtime.capturesKeyboard() || runtime.capturesTextInput()`. The first query detects a modal layer. The second detects a focused `TextField`, `TextArea` or custom editor. For a focusable custom node, override `CustomInputHandler.capturesTextInput(UiNode)` to return `true` while editing. The default is `false`. Keep forwarding `charTyped` regardless of this setting.

## Apply a theme

Start with `UiTheme.DEFAULT.toBuilder()` or copy the active theme to preserve the host's custom painters. This example gives buttons a different hover color throughout the UI.

```java
var theme = runtime.theme().toBuilder()
    .buttonHoverBackground(0xFF345578)
    .build();
runtime.theme(theme);
```

To limit the change to a panel, use `panel.theme(theme)` instead. The nearest override wins. Call `panel.theme(null)` to resume inheritance. Dropdown menus, GUIL hover tooltips and anchored overlays inherit the theme of their source node.

In a custom painter, use `Slider.thumbBounds()` and `Checkbox.indicatorBounds()` to position artwork. Both return unclipped rectangles in the same untransformed coordinates as `PaintContext.bounds()`. For a full-height slider texture, use the thumb's horizontal edges and the slider's vertical edges.

Use `textFieldSurfacePainter` on the theme builder to replace just the background and border. GUIL still draws the placeholder, text, selection and caret. A full painter set with `TextField.painter` takes precedence over the theme's `textFieldPainter`. Either full painter replaces both the surface and the editor content. For multiline fields, `textAreaPainter` already paints just the surface.

## Mount a subtree

To display a second independent counter, reuse the `counter` element from the [quick start](../README.md#ui). Its root is a column that accepts children.

```java
var parent = runtime.root();
var secondCounter = parent.mount(counter);

// When the second counter is no longer needed
parent.remove(secondCounter);
```

`mount` appends the element's root as a direct child and returns it. Call it on a mounted container outside measurement and painting. Detaching the subtree or closing the runtime releases its bindings, stops its animations and runs its `onDispose` callbacks.

If construction or initial binding throws, GUIL removes the failed child and disposes its scope. Other changes made by your callbacks remain in effect.

## Wrap subtree painting

For effects such as rendering a panel into an offscreen surface, override two methods on the host's `PaintCanvas`.

1. In `interceptsSubtree(node)`, return `true` for the panels to capture. GUIL asks about each child before checking its opacity. Scene and overlay roots are excluded.
2. In `paintSubtree(node, paint)`, save the current surface and select the target. The parent's clip and transform are already active.
3. Call `paint.run()` exactly once before returning. GUIL applies the node's local transform and draws the node, its descendants and its foreground. Descendants can trigger nested captures, so restore the previous surface in `finally`.

These effects leave layout and hit testing unchanged. [SubtreePaintingTest](../guil-ui/src/test/java/dev/aika/guil/ui/SubtreePaintingTest.java) shows the order of nested calls and how to restore state after a drawing error.
