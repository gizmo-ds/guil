# Gizmo's UI Library · Node editor

[Back to README](../README.md) · English | [简体中文](graph.zh-CN.md) · [UI runtime](ui.md)

Open **GUIL Example → UI → Node Graph** in the Fabric example. Right-click the blue input on **Above limit** and choose **Disconnect**. The input switches from the connected value of 75 to its local value of 10 and the indicator changes to `false`. [GraphDemo.java](../examples/graph/src/main/java/dev/aika/guil/examples/GraphDemo.java) implements the entire comparison.

![The number 75 exceeds the limit of 50 and the Boolean output feeds the indicator](images/graph.svg)

## Create and mount

Add `implementation("dev.aika.guil:guil-graph:<version>")` to bring in matching `guil-ui` and `guil-layout` versions. Use a [UI host](ui.md#connect-a-host) for `host` below. Call `runtime.close()` when the page closes.

```java
import dev.aika.guil.graph.*;
import dev.aika.guil.graph.NodeType.*;
import dev.aika.guil.ui.*;

var number = new PortType("number", 0xFF54CAFF);
var local = new Parameter<>("limit", "Threshold", 50.0, value -> scope -> Ui.slider(0, 100, value));
var source = NodeType.builder("source").title("Source").output("out", number).build();
var target = NodeType.builder("target").title("Target").color(0xFF86DAA5)
    .input("in", "Limit", number, local).build();

Graph graph = new Graph();
long a = graph.add(source, 12, 12);
long b = graph.add(target, 260, 48);
graph.connect(graph.node(a).port("out"), graph.node(b).port("in"));
var runtime = new UiRuntime(GraphEditor.create(graph), host, 640, 300);
```

`title`, `input`, `output` and `Parameter` accept `String` or [`TextContent`](ui.md#styled-labels) for display. `type.title()`, `port.label()` and `parameter.label()` return `TextContent`. Pass it directly to `Ui.button(type.title())` or `Ui.text(type.title())` to preserve native rendering in menus.

When embedding in a page, give the parent a definite size. For example, use `GraphEditor.create(graph).mount(scope).style(s -> s.grow(1).flexBasis(0))` to take the remaining height in a `Ui.column`. Each mount keeps its own pan, zoom, stacking order and collapsed state. Node positions are shared.

- Drag the background to pan and scroll to zoom around the pointer. Press a header or port to bring the card forward. Drag the header to move it.
- `GraphEditor.builder(graph).wheelZoom(0.5, 4, 1.1).build()` limits wheel zoom to 50–400% and multiplies the scale by 1.1 per positive scroll unit. Use `.wheelZoom(canvas.wheelZoom())` to share an existing canvas’s settings. Defaults are 25–300% and 1.2 in both regular and virtualized views.
- The default `NodeType.CollapseMode.PORTS` keeps every port active when collapsed. Set `.collapseMode(NodeType.CollapseMode.TITLE_ONLY)` on a node type to keep just the header, as in the **Indicator** demo node. Existing wires meet the header on the left for inputs and the right for outputs. Expand to access the ports and retained parameter values again.
- Drag between opposite ports in either direction. To replace a source, drag a connected input to a new output. Validation runs on release. Invalid drops, Escape and lost capture preserve the original edge.
- By default, right-click an input to disconnect. With multiple incoming edges, replacement and removal target the most recent one. Removing the last edge restores the local editor and its value.

## Virtualize cards

The editor keeps every card mounted by default. Use `GraphEditor.builder(graph).virtualize(maxWidth, maxHeight).build()` to enable virtualization. Both limits must be positive, finite upper bounds in world units, measured from each node's origin. They must cover every parameter-free card, including socket anchors, in every theme and GCSS state. If you cannot guarantee these bounds, keep the default.

Cards with parameters stay mounted. A wire crossing the viewport may require both endpoints even when both are offscreen. Selectors that can test card position or siblings, such as `graph-node:nth-child(2)`, or the world’s `:empty` state fall back to mounting all cards. Unrelated selectors such as `h1 + p` do not. Keyboard traversal reaches only mounted controls.

Reuse a `NodeType` instance for similar nodes so stateless cards can be reused when panning. Keep references to graph IDs, not to the UI nodes of virtual cards. Collapse and stacking order belong to each view.

## Theme an editor

Open **UI → Themed Graph** to see the same demo with [BeveledGraphTheme.java](../examples/graph/src/main/java/dev/aika/guil/examples/BeveledGraphTheme.java). The example uses only `PaintCanvas` rectangles for the panels and sockets.

![Light beveled panels with outlined orthogonal wires](images/graph-theme.svg)

Use `themed` in place of `GraphEditor.create(graph)` above. The editor supplies geometry and interaction, not the skin in these illustrations. Set colors or painters explicitly for each editor, even when editors share a graph. Style embedded controls separately with [UI styles](ui.md#gcss-styles).

```java
var wire = WireStyle.builder().path(WirePath.ORTHOGONAL)
    .width(2).outline(1, 0xFF202020).build();
var theme = GraphTheme.builder()
    .metrics(GraphMetrics.builder().nodeWidth(224).socketSize(18).build())
    .titleColor(0xFFFFFFFF).labelColor(0xFFE7EDF4)
    .canvasPainter((ctx, view) -> {
        var r = ctx.visibleBounds();
        ctx.canvas().fillRect(r.left(), r.top(), r.right(), r.bottom(), 0xFF383838);
    })
    .wire(wire).previewWire(wire.toBuilder().color(0xFFFFDD85).build())
    .build();
Element themed = GraphEditor.builder(graph).theme(theme).build();
```

For GCSS, target `graph-editor`, `graph-canvas`, `graph-node` and `graph-port`. Each card exposes `::part(header)`, `::part(title)`, `::part(toggle)`, `::part(body)`, `::part(parameters)`, `::part(port)` and `::part(label)`. For example, `graph-node::part(header) { background: #304860; color: white; }` styles the header; `graph-port[direction="input"]` selects input sockets (nodes also expose `[collapsed="true"]` and ports `[connected="true"]`). Unset `GraphTheme.titleColor()`, `labelColor()` and `textShadow()` return `null` to inherit.

- `canvasPainter` paints the canvas underneath all wires. The graph origin is at `ctx.bounds()`’s top left plus `view.panX()` and `view.panY()`. Multiply world distances by `view.zoom()` here. Card painters already have the transform applied.
- `nodePainter`, `headerPainter`, `parametersPainter` and `togglePainter` replace individual surfaces. The header spans the full row. The toggle painter draws its own arrow and focus indication. Each receives the current node snapshot and collapsed state. Paint within `bounds()` using `visibleBounds()` to limit work. Keep graph edits in input handlers.
- `runtime.cursorAt(x, y)` reports `GRAB` over the draggable title, `GRABBING` during a drag and `POINTER` over the separate toggle. Use `GraphPaintContext.focusVisible()` for a keyboard focus ring in a custom toggle painter.
- `titleColor`, `labelColor` and `textShadow` style the card text. Pass `null` to restore inheritance, e.g. `theme.toBuilder().textShadow(null).build()`. `GraphMetrics` controls actual layout, including border space, hit areas and spacing. Embedded controls keep their `UiTheme`.
- `portPainter((ctx, node, port, connected) -> ...)` receives the current node, the port declaration and whether any edge touches it. `node.port(port.id())` identifies the socket even when several nodes share a type. An explicit `PortType` painter takes priority.
- `BEZIER` is the default. `ORTHOGONAL` draws axis-aligned segments without obstacle detection. Width and outline thickness per side scale with zoom. The inner stroke is at least one logical pixel wide. Colors inherit the output port (the dragged port during preview). Omit `previewWire` to reuse `wire`.

## Animate a wire

Add this to the theme builder to move a marker from output to input once per second. Render each frame in the host. To animate only active connections, filter by `edge` in the callback.

```java
.wireDecorator((ctx, edge, route) -> {
    var p = route.pointAt(Math.floorMod(ctx.nanoTime(), 1_000_000_000L) / 1e9);
    if (!ctx.visibleBounds().contains(p.x(), p.y())) return;
    int x = (int) Math.round(p.x()), y = (int) Math.round(p.y());
    ctx.canvas().fillRect(x - 2, y - 2, x + 2, y + 2, 0xFFFFDD85);
})
```

`wireDecorator` runs once just after each drawn edge, below the cards. Drag previews skip it. `route.pointAt(0.5)` is halfway along the full polyline, including offscreen segments. For custom effects, read `pointCount()`, `x(i)`, `y(i)` and `length()` in viewport units. Pan and zoom are already applied. Use `route.zoom()` to scale the marker if desired. The editor reuses the route, so read it only during the callback.

## Header icons

Pass a `CustomPainter` for a fixed icon. Use `(node, ctx)` to read the current `Graph.Node` on each paint. The meter uses the `local` slider above, with values from 0 to 100.

```java
var fixed = NodeType.builder("fixed").icon(ctx -> {
    var r = ctx.bounds();
    ctx.canvas().fillRect(r.left() + 3, r.top() + 3, r.right() - 3, r.bottom() - 3, 0xFF54CAFF);
}).build();

var meter = NodeType.builder("meter").parameter(local).icon((node, ctx) -> {
    var r = ctx.bounds();
    int width = (int) Math.round(r.width() * node.value(local) / 100);
    ctx.canvas().fillRect(r.left(), r.top() + 5, r.left() + width, r.bottom() - 5, 0xFF86DAA5);
}).build();
```

By default the editor clips icons to 16 × 16 logical pixels and leaves a 4-pixel gap before the title. Omitting the icon reserves no space. Icons stay visible when collapsed and share the header’s drag and context menu gestures.

## Context menus and input

Use `editor` below in place of `GraphEditor.create(graph)` above. A secondary press opens a menu for the target, and dragging with the middle button also pans. In the demo, right-click the background and choose **Add number**, then right-click its header and choose **Remove number**.

```java
Element editor = GraphEditor.builder(graph)
    .onCanvasContextMenu(ctx -> ctx.showMenu(scope -> Ui.button("Add source").onClick(() -> {
        ctx.closeMenu();
        graph.add(source, ctx.worldX(), ctx.worldY());
    })))
    .onNodeContextMenu(ctx -> ctx.showMenu(scope -> Ui.button("Delete").onClick(() -> {
        graph.remove(ctx.node().id());
    })))
    .onPortContextMenu(ctx -> ctx.showMenu(scope -> Ui.text(ctx.port().port())
        .style(s -> s.padding(6).backgroundColor(0xFF202733).textColor(0xFFFFFFFF))))
    .onInput(new GraphInput() {
        @Override public boolean onMouseDown(GraphEditor.Context ctx, int button) {
            return button == 2;
        }
        @Override public boolean onMouseDrag(GraphEditor.Context ctx, int button, double dx, double dy) {
            if (button != 2) return false;
            ctx.panBy(dx, dy);
            return true;
        }
    }).build();
```

`ctx.part()` distinguishes `CANVAS`, `NODE`, `HEADER` and `PORT`. The body and header share the node menu. `node()` gives the node snapshot at dispatch time or `null` on the canvas. Only a port supplies a `Graph.Endpoint` through `port()`. Place nodes at `worldX()` and `worldY()`. Use `hostX()` and `hostY()` for host coordinates.

`showMenu` mounts any `Element` at the pointer and adjusts placement near viewport edges. Escape, a primary click outside, removing the target node or unmounting the editor dismisses the menu and disposes its scope. In virtualized views, a node or port menu keeps its card mounted until dismissal. The next layout then releases offscreen cards that are no longer needed. Registering `onPortContextMenu` replaces right-click disconnection.

Embedded controls handle their own input first. Return `true` from `GraphInput` to consume an event. Consuming a pointer press claims subsequent drags and release. Unconsumed events retain their default behavior. `onDoubleClick` runs on a second primary press on the same surface within 350 ms and four host pixels of a click. Registering `onInput` makes graph surfaces focusable. `onKeyDown` and `onKeyUp` receive a `UiKeyEvent` and a context centered on the currently focused surface. Focused text fields keep their shortcuts.

## Extend nodes and connection rules

A `Parameter` factory receives a two-way `State<T>` binding and can return any `Element`. Use `.parameter(local)` for a standalone field (using its own label, or its ID if omitted) or let `.input` register it under the port label as above. Use immutable, non-null values because snapshots copy only the collections. Pass a `CustomPainter` as the third argument to `PortType` for a custom socket like the orange diamond in the demo.

The default policy matches type IDs, allows one edge per input and multiple edges per output, and permits cycles between distinct nodes. Self-links are rejected. To also limit each output to one edge, use the following policy.

```java
var limited = new Graph((view, edge) -> Graph.DEFAULT.allows(view, edge)
    && view.edges().stream().noneMatch(e -> e.output().equals(edge.output())));
```

A policy can decide type compatibility, capacity, self-links and cycles. The graph first checks endpoints, direction and duplicates. `reconnect(old, out, in)` excludes `old` from the policy snapshot and publishes one change on success. `disconnect(edge)` removes a specific edge. `remove(id)` also removes the node’s incident edges.

```java
Runnable unsubscribe = graph.onChange(snapshot -> System.out.println(snapshot.edges()));
graph.set(b, local, 25.0);
graph.move(b, 280, 60);
unsubscribe.run(); // Inside an Element, register scope.onDispose(unsubscribe) instead.
```

Read the current state with `graph.snapshot()`. Node IDs are stable within the graph. A node ID and port ID identify a socket. Reuse the original `Parameter` instance to read or write a value. Once mounted, mutate the graph on the UI thread outside measurement, painting, policy and change callbacks. Changes are committed before notification and survive listener exceptions.

## Host requirements

Implement transforms and clipping on `PaintCanvas` and forward presses, drags, releases, wheel and keyboard input. Render a frame to apply its visual transforms before hit testing. `strokePolyline` defaults to `fillRect` strokes. Native implementations can override it and must only borrow the coordinate array for the call. The existing Java2D and Web examples lack full interaction support.
