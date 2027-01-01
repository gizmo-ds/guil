# Gizmo's UI Library · UI runtime

[Back to README](../README.md) · English | [简体中文](ui.zh-CN.md) · [Layout](layout.md) · [Minecraft](minecraft.md)

[Unstyled controls](#unstyled-controls) · [Host](#connect-a-host) · [Lists & scrolling](#lists-and-scrolling) · [Trees](#trees) · [Split panes](#split-panes) · [Infinite canvas](#infinite-canvas) · [Responsive](#responsive-layout) · [Labels](#styled-labels) · [Controls](#controls) · [GCSS](#gcss-styles) · [Themes](#apply-a-theme) · [RTL](#right-to-left-layout) · [Modals](#modals-and-overlays) · [Input](#input-and-cursors) · [Mounting](#mount-a-subtree) · [Motion](#motion-preferences) · [Transforms](#scale-origin) · [Painting](#wrap-subtree-painting)

## Unstyled controls

GUIL supplies layout, hit targets, keyboard navigation and state, not a skin. `UiTheme.DEFAULT` has a black text fallback and transparent decorative colors. An unstyled button can look like plain text; a slider can still accept input even if its track is invisible. The illustrations below show styled controls.

Choose foreground and background colors together. Set spacing, sizes, borders and state feedback explicitly, including `:focus-visible`, disabled controls, selections and checked marks. If your host installs painters via `UiHost.theme()`, keep them for native controls or remove them where GCSS should draw the surface. `runtime.styleSheet(null)` removes the global sheet, not local sheets, Java styles or painters.

The [example stylesheet](../examples/shared/src/main/resources/guil-demo.gcss) is application code. Copy it into your own resources if desired, load its text once, then call `runtime.styleSheet(GcssStyleSheet.parse(gcssText))`. You can instead style a single subtree as in [GCSS styles](#gcss-styles). No demo resource is required by the library.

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

For font-aware hosts, use the same `TextSpan.fontFamily()`, `fontWeight()` and `italic()` when implementing `TextMeasurer.measure(TextSpan)`, `wrapLines(TextSpan, float)` and `PaintCanvas.drawSpan(...)`. The basic string methods do not choose fonts. For scaled glyphs and translated or scaled subtrees, implement `supportsTransforms()`, `pushTransform(...)` and `popTransform()`. To composite overlapping content as a group, implement `supportsOpacityLayers()`, `pushOpacityLayer(double)` and `popOpacityLayer()`; otherwise opacity is applied per primitive. Frame timing uses `UiHost.nanoTime()`.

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

### Custom dropdown options

Use `optionContent` to lay out the open menu independently of the trigger. Here the title grows to push the category to the far edge.

```java
record FileEntry(String name, String category) {}
var files = List.of(new FileEntry("Groceries", "Personal"), new FileEntry("Meeting notes", "Work"));
var picker = Ui.dropdown(files, FileEntry::name)
    .optionContent(file -> Ui.row(
        Ui.text(file.name()).style(s -> s.grow(1).minWidth(0)),
        Ui.text(file.category()).addClass("category").style(s -> s.flexShrink(0))
    ).style(s -> s.grow(1).minWidth(0).alignItems(Align.CENTER).gap(8)));
```

Set the factory while the menu is closed. Return a fresh, detached node for each call, including when the menu reopens or a virtual row scrolls back into view. Click anywhere in the row to select it. The menu handles keyboard input; the row’s children are display-only and cannot take focus. The trigger still uses the original label. `label(index, text)` updates that label without replacing custom content.

### Virtualized dropdowns

By default, opening a dropdown mounts every option and measures its content. Keep this mode for variable row heights or menus that need to fit the widest row, including custom content. For long lists, set a fixed row height before opening the menu:

```java
var cities = Ui.dropdown(cityNames, name -> name).virtualize(20);
```

The height must be positive, in pixels, including option padding and borders. The menu `gap` is separate. By default the virtual menu matches the trigger width and shows up to eight rows. It mounts visible options plus one extra on each side where available. Set `overscan(0)` to mount only visible options, or increase the count to preload more rows. Oversized content can be clipped; increase the row height or set a wider menu. Use `dropdown::part(menu) { width: 240px; height: 120px; }` to override the menu dimensions.

Both modes snapshot the option list and cache labels by index. The formatter runs once per index on first use: the initial trigger label is needed at construction, but other labels may not be formatted until selection, opening or scrolling. Use `dropdown.label(index, text)` to update a cached label. The [`optionContent` factory](#custom-dropdown-options) runs on each mount, not just the first time an index appears.

### Trees

`Ui.tree(...)` accepts one or more roots. Each `Tree.Item` takes a `String` or `TextContent` label followed by its children.

Use `.prefix(node)` between the indicator and label and `.suffix(node)` at the inline end. Both accept any detached `UiNode`, including a custom painter or interactive subtree. Controls handle their own clicks. For repeated items, supply factories that create fresh nodes for each occurrence:

```java
var item = new Tree.Item("Audio")
    .prefix(() -> Ui.custom(ctx -> {
        var b = ctx.bounds();
        ctx.canvas().fillRect(b.left(), b.top(), b.right(), b.bottom(), ctx.textColor());
    }).style(s -> s.size(8, 8)))
    .suffix(() -> Ui.checkbox("Mute"));
```

Style the slot containers with `tree::part(prefix)` and `tree::part(suffix)`.

`tree.leafIndent(8)` reserves 8 logical pixels before a leaf's prefix or label without moving branches or changing the depth step. Use `0` for no extra space, `-1` to follow `UiMetrics.treeIndent()` (the default), or bind a `ReadOnlyState<Integer>`.

```java
var selected = scope.state(-1);
var open = scope.state(true);
var tree = Ui.tree(
    new Tree.Item("Settings", new Tree.Item("Audio"), new Tree.Item("Video")),
    new Tree.Item("Help")
).selectedIndex(selected).expanded(0, open);
```

Indices follow zero-based preorder, including hidden items. Help stays at index `3` even when Settings is collapsed. `selectedIndex()` defaults to `-1` (no selection); `selectedIndex(-1)` clears it. Branches start collapsed. Read `expanded(index)` or set `expanded(index, true)`. Both setters also accept writable state as above. Use `onChange(index -> ...)` for selection, `onExpand((index, expanded) -> ...)` for expansion and `disabled(...)` with a boolean or `ReadOnlyState<Boolean>` to block input.

Click the indicator to toggle a branch without selecting it, or the row to select without toggling. Up/Down select the previous/next visible row; Home/End select the first/last. Right expands a branch or enters its first child if already open. Left collapses an open branch or moves to the parent. In RTL, Left and Right swap roles. Enter selects the current row.

Space toggles the current row’s first visible, enabled `Checkbox` placed directly in a slot (prefix before suffix), without changing selection or expansion. If there is none, Space selects the row. These checkboxes share the tree’s Tab stop. After clicking one, use the arrow keys to navigate from its row. A second checkbox, nested controls and other interactive slots keep their own Tab stops.

Rows expose role `treeitem`, `aria-selected` and, for branches, `aria-expanded`. Style `tree::part(row)`, `tree::part(indicator)` and `tree::part(label)` with GCSS. Custom row painters receive `(context, index, selected)` and indicator painters receive `(context, expanded)`. Read them with `theme.painter(Tree.RowPainter.class)` and `theme.painter(Tree.IndicatorPainter.class)`, respectively. `UiMetrics.treeIndent()` defaults to 24 per level.

Connector lines are off by default. Use `tree.showLines(true)` or bind a `ReadOnlyState<Boolean>` with `tree.showLines(state)`. Read the current setting with `tree.showLines()`. A vertical line runs below each expanded arrow to the center of its last child. Horizontal lines connect both branches and leaves.

```css
tree::part(line) { background-color: #8090a0; width: 2px; }
```

`width` sets the thickness in both directions. `background-color` overrides `UiTheme.treeLineColor()` (by default, the text color at 20% opacity). For custom drawing, pass a `Tree.LinePainter` to `builder.painter(Tree.LinePainter.class, p)`. Its `paint(context, line)` receives a `Tree.Line` with `bounds()`, `color()`, `vertical()` and `index()` (the parent for a vertical line, the child for a horizontal line).

#### Virtual scrolling

Virtual scrolling is off by default. Enable it before mounting and give the tree a bounded height:

```java
var muted = scope.state(false);
var tree = Ui.tree(new Tree.Item("Audio").suffix(() -> Ui.checkbox("Mute", muted)))
    .virtualize(24).overscan(3)
    .style(s -> s.height(400));
```

Only rows in the viewport and `overscan` extra rows on each side are mounted. `overscan` defaults to 1 and can be 0 or more. Pass a positive row height in logical pixels to `virtualize`, including padding and borders. Set the tree’s GCSS `gap` for spacing between rows instead of using row margins. Reading `children()` before mounting does not create rows or run slot factories.

`tree.viewport()` returns the built-in `ScrollView` as soon as you call `virtualize(...)`, or `null` for a non-virtual tree. Use `scrollY()` to read the vertical offset and `scrollTo(0, offset)` to restore it.

Selection, expansion and preorder indices survive scrolling. Direct slot nodes are reused, but prefix and suffix factories run again when a row remounts. Bind controls to external state like `muted` above to preserve edits.

## Split panes

`Ui.split(first, second)` fills the available space and places two panes side by side (first on the right in RTL). Use `.vertical(true)` to stack them top to bottom. Add `import dev.aika.guil.Length;` to the host example:

```java
Element workspace = scope -> {
    State<Length> sidebar = scope.state(Length.percent(30));
    return Ui.split(Ui.text("Files"), Ui.text("Preview"))
        .size(sidebar).min(Length.px(120)).max(Length.percent(60))
        .dividerSize(6);
};
```

- **Sizing:** The first pane defaults to 50% of the space left after the divider, margins and gaps along the split axis. Each pane’s share includes its padding and borders. Resizing the container clamps the displayed size without changing the bound state. Dragging or using the keyboard updates the state in its original unit.
- **Divider:** Focus the divider and use the arrow keys along the split axis to move one logical pixel, or hold Shift to move ten. Home/End jumps to the minimum/maximum. `.disabled(true)` hides the divider but leaves both panes interactive.

`onChange` reports user edits; `onCommit` fires once on release after a change, or after each keyboard adjustment. `onDragStart`, `onDragMove` and `onDragEnd` report the size on press, movement and release, including gestures that never change the size. Losing capture (for example, on resize or disable) also fires `onDragEnd` once, preserving the latest size without firing `onCommit`. Use `split.divider().add(...)` for custom divider content, or nest another split in either pane.

Use `split::part(divider) { flex-basis: 6px; }` to override the 3px default or `.dividerSize(...)` without `!important`. With `flex-basis: auto`, set `width` for a horizontal split or `height` for a vertical split. For example, a 203px horizontal split with a 3px divider and `gap: 10px` gives each pane 90px at 50%.

## Infinite canvas

Mount `board` in a sized parent. Drag the background to pan and turn the wheel to zoom around the pointer. Children of `world()` move with the camera; add fixed controls directly to the clipped viewport.

The wheel defaults to 0.25–3× with a multiplier of 1.2 per notch. Use `board.wheelZoom(0.05, 8, 1.1)` to change the minimum, maximum and multiplier. Bounds must satisfy `0.001 <= min <= max <= 1024`, and the multiplier must be finite and greater than 1. Changing these settings neither moves nor restricts the programmatic camera. At or beyond a wheel limit, scrolling farther out of range leaves the camera unchanged.

```java
var board = Ui.infiniteCanvas();
board.world().add(Ui.text("Start").style(s -> s.absolute().left(120).top(80)));
board.add(Ui.button("Reset").onClick(() -> board.camera(0, 0, 1))
    .style(s -> s.absolute().left(8).top(8)));
```

The host must support clipping and transforms. `camera(x, y, scale)` sets translation in viewport pixels and zoom (0.001–1024). Coordinate queries and hit tests see camera changes before the next paint in both modes. Convert host coordinates with `worldX()` / `worldY()` and back with `hostFromWorldX()` / `hostFromWorldY()`. Virtual canvases rebase layout near the camera for precision: supply absolute world coordinates, not offsets from `originX()` / `originY()`.

For a virtual board, let the source own the world children. This example preloads 64 viewport pixels around the visible area:

```java
record Tile(String id, double x, double y) {}
var tiles = java.util.List.of(new Tile("A", 20, 40), new Tile("B", 900, 40));
var board = Ui.infiniteCanvas(64, new CanvasItemSource<String>() {
    public void query(CanvasViewport area, java.util.Set<String> pinned, Sink<String> items) {
        for (var t : tiles)
            if (pinned.contains(t.id()) || area.intersects(t.x(), t.y(), 80, 40))
                items.add(t.id(), t.x(), t.y());
    }
    public Element item(String id) {
        return scope -> Ui.button(id).style(s -> s.width(80).height(40));
    }
});
```

Emit each stable key once in stacking order. Include visual overflow, dependencies and all surviving pinned keys (focus, pointer capture or overlay ownership). The canvas requests every item via `CanvasViewport.ALL` when a rule can test an item root’s position or adjacency, or the world’s `:empty` state. Call `board.invalidateItems()` after source changes to request a new query. Eviction disposes the item's scope, so keep persistent state in the model. Keyboard traversal reaches only mounted items.

For interchangeable, stateless items, `CanvasItemSource.Recycling` can transfer an outgoing root and its scope to an entering key in the same update. Return the same object from `reuseGroup` for compatible keys, or `null` to opt out. In `rebind`, switch all content, input and cleanup handlers to the new key. GCSS transitions do not animate from the previous key during `rebind`. Never rely on a transfer: the canvas can always request a fresh `item` instead.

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

Buttons, checkboxes, radio buttons, switches, collapsible headers, and tabs accept plain strings or `TextContent` (`RichText` / `HostText`):

```java
var title = RichText.of(TextSpan.colored("Audio", 0xff55ccff));
var panel = Ui.collapsible(title, Ui.checkbox("Mute"));
var tabs = Ui.tabs(new Tabs.Tab(title, panel));
```

- Update or bind labels in place via `label(state, fn)` or `labelContent(state, fn)` (tabs take the zero-based index first, e.g. `tabs.label(0, "Sound")`).
- For `Dropdown` / `CycleButton` options, use `Ui.dropdownContent` or `Ui.cycleButtonContent`, or update by index (`dropdown.label(0, "Auto")`). Call `runtime.invalidateTextMetrics()` after a font reload to resize open menus.
- `TextField` and `TextArea` accept `String` or `TextContent` placeholders. `placeholder()` returns `TextContent`.
- `Ui.text(content)` creates an unwrapped node for either kind of `TextContent`. Use `Ui.text(content, true, TextHorizontalAlign.END)` for wrapping and end alignment.
- `TextNode` and `HostTextNode` use a positive, finite `float` for text scale, e.g. `node.scale(1.25f)`. This changes both layout and glyph size.
- Use `Ui.inlineText(content)` or `Ui.inlineText(state, formatter)` for semantic text. `node.inlineContent()` reads the source tree; `node.inlineContent(next)` replaces it in place. Setting `text(...)` or `richText(...)` clears the tree and the getter returns `null`.

## Controls

### Single-line input decorations

`prefix` and `suffix` accept a `String` or `TextContent`. Pass an empty string to remove the text. Decorations stay at the inline start and end as the value scrolls. They are never selected, copied or submitted.

```java
Ui.textField(price).prefix("$").suffix("/kg").clearable(true);
```

`clearable(true)` reserves space between the value and suffix. The clear button appears only when the field is editable and nonempty, including whitespace. Clearing keeps focus, updates the bound value and fires `onChange`. Press Ctrl+Z to undo it.

For an icon alone, use `partPainter("prefix", painter)` with `input::part(prefix) { width: 14px; height: 14px; }`. For independent buttons or labels with dividers, place them next to the field in a `Ui.row(...)` instead. See `.group` in the [example stylesheet](../examples/shared/src/main/resources/guil-demo.gcss).

### Form states

`TextField`, `TextArea` and `NumberField` accept `readOnly(true)` or a bound `ReadOnlyState<Boolean>`. Users can select and copy text, and the application can still update it. Read-only number fields also ignore wheel steps and disable both step buttons. Editable controls match `:read-write`. Other nodes match `:read-only`.

Use `validator(text -> !text.isBlank())` on a text editor to check the current text and later changes. `valid(boolean)` or `valid(state)` supplies an additional condition. Both conditions must pass when combined. Validation leaves the text intact. Editors without constraints, disabled editors and read-only editors match neither `:valid` nor `:invalid`. A number field and its inner editor share numeric validity.

Use `Ui.checkbox()` or `Ui.checkbox(checkedState)` for a standalone indicator, for example in a tree row. Unlike `Ui.checkbox("")`, it reserves no text line or label gap. You can add a label later with `label(...)`.

`checkbox.indeterminate(true)` displays a dash independently of `checked`. Both `:checked` and `:indeterminate` can match. User activation clears the mixed state, updates its bound `State<Boolean>` and toggles the checked value.

Tab headers retain `[role=tab]` and dropdown options retain `[role=option]` across selection changes, with `[aria-selected="true"]` on the selected item and `[data-highlighted]` on the keyboard-highlighted dropdown option. Use `[aria-expanded="true"]` to match open dropdowns, color fields and collapsible sections.

### Range sliders

Use `Ui.rangeSlider(min, max)` to select an interval. Read its endpoints with `.lower()` and `.upper()`, which default to `min` and `max` respectively.

```java
var range = Ui.rangeSlider(0, 100).values(20, 70).step(1)
    .onChange((lo, hi) -> preview(lo, hi))
    .onCommit((lo, hi) -> save(lo, hi));
```

Use `.values(lower, upper)` to set both endpoints together. Both values must be finite, with `lower <= upper`. The slider clamps them to its range and snaps them to the configured step without firing `onChange` or `onCommit`.

To put two number fields side by side below the slider, bind the endpoints to two distinct `State<Double>` instances. Share each state with its corresponding field:

```java
Element limits = scope -> {
    var lower = scope.state(20.0);
    var upper = scope.state(70.0);
    return Ui.column(
        Ui.rangeSlider(0, 100, lower, upper).step(1),
        Ui.row(
            Ui.numberField(0, 100, lower).step(1).style(s -> s.grow(1).flexBasis(0)),
            Ui.numberField(0, 100, upper).step(1).style(s -> s.grow(1).flexBasis(0))
        ).style(s -> s.gap(12))
    ).style(s -> s.fillWidth().gap(10));
};
```

For a bound slider, the two states supply the initial values. After mounting, `.values(80, 95)` updates both states together. If you write to the states directly, use `runtime.batch(...)` so the old upper bound does not constrain the new lower bound.

- Clicking the track moves the nearest thumb. The endpoints can meet but cannot cross. When the thumbs overlap, drag toward smaller values to move the lower thumb or toward larger values to move the upper thumb.
- An edit past the other endpoint clamps the edited value to that endpoint and writes it back to its state. The number field keeps the draft editable so you can finish typing, for example entering 85 when the lower value is 20. Press Enter to show the corrected value.
- Tab focuses the lower thumb first, then the upper thumb. With the default `.step(0)`, dragging is continuous and arrow keys move by 5% of the full range. A positive step applies to both dragging and arrow keys. Left and Right reverse in RTL. Home and End move to the smallest and largest values allowed for that thumb.
- `onChange` fires only when user input on the slider actually changes a value. `onCommit` fires on release after a change or immediately when a key changes a value. Cancelling a drag keeps live changes without committing them.

This GCSS highlights the selected interval in green on a thin dark gray track. Each round white thumb can have its own `:hover`, `:active` and `:focus-visible` styles:

```css
range-slider::part(track) { height: 4px; background: #333; }
range-slider::part(fill) { height: 4px; background: #359984; }
range-slider::part(lower-thumb), range-slider::part(upper-thumb) {
    width: 18px;
    height: 18px;
    border-radius: 50%;
    background: #fff;
}
range-slider::part(lower-thumb):focus-visible,
range-slider::part(upper-thumb):focus-visible { border: 2px solid #359984; }
```

### Radio buttons

Radio buttons that share the same `State<T>` instance form a group, even across separate containers. Give each option a distinct, non-null value. Use `scope.<String>state(null)` to start with no selection.

```java
Element appearance = scope -> {
    var mode = scope.state("system");
    return Ui.row(
        Ui.radio("System", "system", mode),
        Ui.radio("Light", "light", mode),
        Ui.radio("Dark", "dark", mode)
    ).style(s -> s.gap(12));
};
```

Click an option or press Space or Enter to select it. Selecting it again does not clear it. Only the newly selected radio fires `onChange` for user input. Updating the state in code does not fire it. `Ui.radio(value, state)` omits the label.

Tab stops on the selected radio or the first available option. Arrow keys move and select within the group, wrapping past the ends and skipping disabled or hidden options. Left and Right reverse in RTL. Style the ring with `radio::part(indicator)` and the dot with `radio:checked::part(mark)`. Set `border-radius: 50%` on both parts for a round GCSS skin.

### Switches

Use `Ui.toggleSwitch()` for an on/off setting. The label and `State<Boolean>` binding are both optional. A click or pressing Space or Enter while focused toggles `checked` and fires `onChange`. Updating the state in code does not fire `onChange`. Use `disabled(true)` to prevent user changes.

```java
var switchStyle = GcssStyleSheet.parse("""
    switch { gap: 6px; color: #142230; background: white; }
    switch::part(track) { background: #637382; color: white; border-radius: 8px; transition: background-color 160ms ease; }
    switch:checked::part(track) { background: #127454; }
    switch::part(thumb) { background: white; border-radius: 6px; }
    """);
Element audio = scope -> {
    var muted = scope.state(false);
    return Ui.toggleSwitch("Mute", muted).styleSheet(switchStyle)
        .checkedLabel("On").uncheckedLabel("Off")
        .thumbMotion(Motion.tween(java.time.Duration.ofMillis(160), Easing.EASE_IN_OUT))
        .partPainter("thumb", ctx -> {
            ctx.paintDefault();
            var b = ctx.bounds();
            ctx.canvas().fillRect(b.left() + 5, b.top() + 3, b.right() - 5, b.bottom() - 3, 0xFF142230);
        });
};
```

`checkedLabel` and `uncheckedLabel` accept a string or `TextContent` independently of the outer label. For reactive text, use `.uncheckedLabel(volume, v -> v + "%")` with a `ReadOnlyState<Integer>` or use `checkedLabelContent` / `uncheckedLabelContent` with a formatter returning `TextContent`. The track’s `color` defaults to the control’s text color. Explicit `RichText` span colors take precedence.

The track starts at 28 × 16 px and widens to fit the longer label. Set `width` and `height` on `switch::part(track)` to fix its size. Only the current label appears, opposite the thumb’s destination. As the thumb moves, the text clips to the uncovered area. The thumb defaults to a 2 px inset. Both positions mirror in RTL.

Use `.partPainter("track", p)` to paint beneath the state text and `.partPainter("thumb", p)` for an icon that moves with the thumb. The example calls `ctx.paintDefault()` first to keep the thumb under the icon. Register `partPainter("switch", "thumb", p)` on the [theme](#painters) to set a default for all switches.

The thumb moves instantly unless you supply a `Motion`. The initial value appears without animation. Later changes take effect immediately and the thumb slides from its current position. Render each frame while `isAnimating()` is true; `thumbBounds()` follows the animation. Use `thumbMotion(null)` to snap to the current state. The GCSS transition controls the track color separately.

### Color controls

Use `Ui.colorPicker(color)` for immediate two-way editing, or `Ui.colorField(color)` to keep a draft until the user confirms. Both accept a packed ARGB `int` or a `State<Integer>`. The text editor uses GCSS channel order: `0x8032DFCF` is `#32DFCF80`.

```java
var color = scope.state(0x8032DFCF);
var preview = scope.state(color.get());
return Ui.row(
    Ui.colorField(color).presets(0xFF32DFCF, 0xFFFFB347)
        .onPreview(preview::set),
    Ui.colorSwatch(preview)
);
```

`onPreview` receives draft changes. Cancel, Escape and outside clicks restore the previous preview without writing to `color`. Attach a save operation to `onCommit`: it runs only when the user accepts a changed color. An external change to `color` supersedes the draft. Use `.labels("Apply", "Cancel")` to localize the actions.

`ColorPicker` and `ColorField` share the `ColorEditor` options. The picker updates immediately; configure a field before opening its popup. The saturation/brightness area (`showArea`), hue slider (`showHue`), alpha editor (`alpha`), HEX input (`showHex`) and comparison swatches (`showPreview`) are all visible by default. Hiding alpha preserves it, even when applying a preset. Hiding the swatches does not disable `onPreview`.

For an exact color, enter `#RRGGBB` or, with alpha editing enabled, `#RRGGBBAA`. Click the original swatch to restore it. On an inline picker, `.original(argb)` sets this reference color and `.onChange(...)` reports live edits.

To offer only preset colors, hide the other editors. Keyboard focus starts on the first preset:

```java
Ui.colorField(color)
    .showArea(false).showHue(false).alpha(false)
    .showPreview(false).showHex(false)
    .presets(0xFF32DFCF, 0xFFFFB347);
```

For custom layouts, `Ui.colorSwatch(...)` displays a color over a transparency grid and `Ui.colorArea(...)` edits saturation and brightness. Drag or use the arrow keys (Shift for larger steps). The area keeps its hue through gray and its saturation through black. Hosts can override `PaintCanvas.fillGradientRect` to accelerate the two gradient passes. Give `color-field::part(popup)` an opaque background in your theme so the underlying controls do not show through.

### Segmented tabs

`tabs.tabCount()` includes offscreen tabs. `tabs.header(index)` returns the header node in declaration order, starting at zero, and `tabs.selectedHeader()` returns the current one. A painter can read the header’s `style()` or `visibleBounds()` directly.

`content` is the shared container; `page` wraps each tab’s content. To fill the remaining height of a fixed-height tab control, use `tabs::part(content), tabs::part(page) { flex-grow: 1; }`.

`indicatorMotion` slides the tabs' selection indicator to each newly selected tab. It moves instantly by default. With GCSS, the indicator can become the filled surface of a segmented control:

```java
var segmented = GcssStyleSheet.parse("""
    tabs { width: 100%; }
    tabs::part(list) { background: #2c2c32; border-radius: 4px; padding: 3px; }
    tabs::part(tab) { flex-grow: 1; flex-basis: 0; justify-content: center; padding: 6px 12px; background: transparent; }
    tabs::part(indicator) { z-index: -1; height: 100%; border-radius: 3px; background: #6b6b73; }
    """);
Element chapters = scope -> Ui.column(
    Ui.tabs(new Tabs.Tab("One", Ui.text("1")), new Tabs.Tab("Two", Ui.text("2")), new Tabs.Tab("Three", Ui.text("3")))
        .indicatorMotion(Motion.tween(java.time.Duration.ofMillis(200), Easing.EASE_IN_OUT))
).styleSheet(segmented).style(s -> s.fillWidth());
```

- **Layering:** The indicator paints over the tab labels by default. With a negative `z-index`, it paints above the `list` background and beneath every tab. A tab's own background covers it, so keep selected and hovered tabs transparent too.
- **Equal widths:** `flex-grow: 1; flex-basis: 0` shares the width equally. The parent needs a definite width, such as `fillWidth()` above. A label that doesn't fit its share takes the width it needs and the other tabs split the rest. Scroll arrows appear once the labels no longer fit at all.
- **Motion:** The initial selection appears without animation. Later changes from the user or from code update the selection and content immediately while the indicator slides from its current position. Render each frame while `isAnimating()` is true. Use `indicatorMotion(null)` to snap to the selected tab. While sliding, the indicator ignores `transform`, `opacity` and `visibility` set on `tabs::part(tab)`. Set them on `tabs` or `tabs::part(indicator)` instead.

`indicatorMotion` works for ordinary tabs too. Style an underline with `tabs::part(indicator) { height: 2px; background: #5b9bd5; }` and it slides the same way.

<a id="css-styles"></a>

## GCSS styles

**GCSS (GUIL Cascading Style Sheets)** is the styling language of `guil-ui`. It borrows selectors, declarations and variables from Web CSS, but GUIL parses and paints the result. Even in the Web demo, browser CSS styles the page around the canvas; GCSS styles the controls inside it.

### How GCSS differs from Web CSS

| Area | Web CSS | GCSS |
| --- | --- | --- |
| Targets | Selectors match DOM elements. | Selectors match mounted `UiNode` instances. `button` is a control’s style type. `slider::part(thumb)` targets an exposed slider part without a shadow DOM. |
| Scope and defaults | `:root` is typically `<html>` and browsers supply default form styles. | `:root` is the sheet’s scope root. A local sheet applies only to its subtree. GUIL supplies no default skin. |
| Selectors and state | Supports `+`, `~`, `:first-child`, `:empty` and `:has()`. | Use descendants, direct children (`>`) and adjacent siblings (`+`). Supports `:empty`, `:first-child`, `:last-child`, `:only-child`, `:nth-child()` and `:nth-last-child()`, but not `~`, `:*-of-type` or `:has()`. |
| Layout and units | Browsers lay out documents in CSS pixels. | `px` means a host logical pixel. `guil-layout` handles Flex, Grid and Block, not stylesheet parsing. Use `grid-template-areas` and `grid-area` to place items by name. |
| Cascade and painting | Browsers combine styles and fetch resources via `@import` and `url()`. | No `@import` or `url()`. Use `GcssStyleSheet.combine(...)` for sheets and host painters for textures. Java styles override normal rules; `!important` in a sheet can override Java styles. |
| Motion | Supports transitions and `@keyframes` animations. | `transition` and `@keyframes` animate [selected visual properties](#supported-gcss-syntax), not width or height. |

### Apply a stylesheet

Use `.gcss` for theme files. `GcssParser.parse(Path)` reads UTF-8 files regardless of their extension.

Parse a sheet once and attach it to a subtree. Replace `settings` in the host example with `form` and pass the pointer coordinates to `runtime.render(canvas, mouseX, mouseY)` to see hover styles.

```java
var sheet = GcssStyleSheet.parse("""
    #profile { --accent: #345578; gap: 6px; color: #142230; background: white; }
    input { border: 1px solid #637382; padding: 4px; }
    checkbox::part(indicator) { border: 1px solid #637382; }
    checkbox:checked::part(mark) { background: var(--accent); }
    :focus-visible { outline: 2px solid var(--accent); }
    #profile.bright { --accent: #2266aa; }
    panel > button { height: 22px; }
    button.primary { background-color: var(--accent); color: #ffffff;
        border-radius: 4px; transition: background-color 120ms ease; }
    @media (max-width: 320px) { #profile { gap: 3px; } }
    button.primary:hover { background-color: #487fa8; }
    input::placeholder, textarea::placeholder { color: var(--hint, #94a8bd); }
    """);
Element form = scope -> {
    var name = scope.state("");
    var bright = scope.state(false);
    return Ui.column(
        Ui.textField(name).placeholder("Name"),
        Ui.checkbox("Bright", bright),
        Ui.button("Clear").addClass("primary").onClick(() -> name.set(""))
    ).styleType("panel").id("profile").bindClass("bright", bright)
        .style("padding: 8px;").styleSheet(sheet);
};
```

- **Scope:** A node sheet matches that node and its descendants, not its siblings. Use `runtime.styleSheet(sheet)` to include the whole UI and overlays, or `runtime.styleSheet(null)` to remove the global sheet. Matching starts on mount; read `node.style()` on the mounted node for its computed `UiStyle`.
- **Inspection:** `runtime.styleSheet()` reads the global sheet; `node.styleSheet()` reads only the sheet attached directly to that node. Both return `null` when unset. `node.styleType()` returns the effective GCSS type and `node.id()` the ID or `null`. Use `node.hasClass(name)` for a membership check or `node.classes()` for an immutable snapshot.
- **Selectors:** `panel > button` requires a direct child; `panel button` also reaches buttons inside a row. Built-in types include `row`, `column`, `button`, `checkbox`, `radio`, `input` (`TextField`) and `textarea` (`TextArea`). `styleType("panel")` replaces the column's selector type, not its layout. Change classes with `addClass`, `removeClass`, `toggleClass("bright", flag)` or a state binding as above. [Markdown blocks](markdown.md#themes) also have types, e.g. `markdown h1`.
- **Interaction:** `:hover` matches the pointer target and its ancestors. Use `:active` while pressed, `:focus`, `:focus-visible`, `:focus-within`, `:enabled`, `:disabled` or `:checked` for other states. `input::placeholder` colors the empty field's hint, not typed text. Prefer color changes on hover: resizing the target can move it out from under the pointer.
- **Variables:** Custom properties (`--accent`) inherit down the tree. Checking Bright changes the button's background without replacing the sheet. `var(--hint, #94a8bd)` uses the fallback for a missing or cyclic variable; fallbacks can nest, e.g. `var(--hint, var(--accent))`. A variable referencing another variable resolves where it is defined, before inheritance.
- **Cascade:** Each property has its own winner. Among normal sheet rules, compare IDs, then classes and pseudo-classes, then types and pseudo-elements; later declarations win ties. A hover rule changing only the background leaves the button's height and text color intact. Component defaults from `defaultStyle(s -> s.height(20))` yield to the sheet. Inline GCSS (`style(String)` with declarations only) and Java styles (`style(s -> s.height(24))` or `style(UiStyle)`) override normal sheet declarations. A sheet rule `button { height: 30px !important; }` beats even the Java height. Use `inherit`, `initial` or `unset` to request the parent value, initial value or normal inheritance behavior respectively.

### Compose stylesheets and edit variables

`GcssStyleSheet.combine(base, overrides)` accepts compiled sheets in source order, either as arguments or as a list. Later sheets win ties under the usual cascade. Use `runtime.applyTheme(theme, GcssStyleSheet.combine(base, overrides))` to switch the theme and global sheet together before the next layout. Mounted nodes and bindings survive the switch.

Use `panel.variables(v -> v.set("--accent", "#2266aa").set("--hint", null))` to update inline variables together while keeping other declarations. `null` removes the inline override. Changes take effect only if the callback returns normally. Read the resolved value with `panel.computedStyle().variable("--accent")`.

### Computed styles and typed properties

`node.computedStyle()` and `part.computedStyle()` return immutable snapshots. Use `values()` for the `UiStyle` and query canonical longhands such as `background-color` for provenance.

- `origin("color")` identifies the winning local declaration (`COMPONENT_DEFAULT`, `STYLESHEET`, `INLINE`, `JAVA` or `NONE`). `specified("color")` checks for a sheet, inline or Java declaration, excluding component defaults.
- `source("color")` reports how the value was obtained (`SPECIFIED`, `INHERITED` or `INITIAL`). For example, inline `color: inherit` on a child has origin `INLINE` and source `INHERITED`.
- `sameValues(other)` compares values. `layoutDiffers(other)` checks box layout and registered layout properties. Text measurement also depends on font metrics.

Variables need no registration. For a typed extension, register the same `GcssProperty<T>` instance with every parser that uses it. Combining sheets rejects conflicting definitions. Read `ctx.computedStyle().get(accent)` in a painter to get the current node’s or part’s typed value or its required initial value. Choose `LAYOUT` when the property affects measurement.

```java
var accent = GcssProperty.builder("accent-color", GcssParser::parseColor)
    .initial(0xff5185ff).inherited(true).affects(GcssProperty.Impact.PAINT).build();
var palette = new GcssParser().register(accent).parse("panel { accent-color: #72d5ff; }");
```

### Control parts

Put the owner's state before `::part(name)` and the part's own state after it. `slider:hover::part(thumb)` targets the thumb anywhere the slider is hovered. `slider::part(thumb):hover` targets just the hovered thumb.

| Owner | Part names |
| --- | --- |
| `button` | `label` |
| `checkbox` | `label`, `indicator`, `mark` |
| `radio` | `label`, `indicator`, `mark` |
| `switch` | `label` (optional), `track`, `thumb` |
| `range-slider` | `track`, `fill`, `lower-thumb`, `upper-thumb` |
| `slider` / `progress` | `track`, `fill`; `slider` also has `thumb` |
| `color-area` | `cursor` |
| `color-picker` | `area`, `hue`, `alpha`, `summary`, `current`, `original`, `hex`, `presets`, `preset` |
| `color-field` | `trigger`, `swatch`, `label`, `popup`, `accept`, `cancel` |
| `scrollbar` | `track`, `thumb` |
| `split` | `first`, `divider`, `second` |
| `input` | `selection`, `caret`, `prefix`, `suffix`, `clear` |
| `textarea` | `selection`, `caret` |
| `number` | `input`, `decrement`, `increment` |
| `dropdown` | `trigger`, `arrow`, `menu`, `option` |
| `cycle-button` | `trigger`, `indicator` |
| `collapsible` | `header`, `indicator`, `content` |
| `tree` | `row`, `indicator`, `prefix`, `label`, `suffix`, `line` |
| `tabs` | `list`, `tab`, `icon`, `label`, `indicator`, `arrow`, `content`, `page` |

Use `textarea::part(selection) { background-color: #ad5ad787; border-radius: 4px; }` to join solid highlights across lines, rounding both inside and outside corners. A selected line break takes one space of highlight, even on an empty line. Gradients, borders, shadows, effects and custom part painters retain per-range rendering. Custom painters receive character ranges only.

`TextArea` enables scrollbars by default on each axis where text overflows. Users can click the track or drag the thumb. Call `textArea.showScrollbar(false)` to turn off both bars. A custom painter for the entire editor replaces the built-in scrollbars, while a `surfacePainter` keeps them.

On both `ScrollView` and `TextArea`, each axis has its own `scrollbar` selector and part state. `scrollbarTrack(true)` and `scrollbarThumb(true)` return the vertical handles. Pass `false` for horizontal. The default theme uses transparent colors, so set the track and thumb backgrounds to make the bars visible:

```css
scrollbar::part(track) { background: #202830; }
scrollbar::part(thumb) { background: #637382; }
scrollbar[orientation="vertical"]::part(thumb):hover { background: #77ccff; }
```

Expose a real child or overlay with `child.partOf(owner, "label")` and read `child.style()`. This does not change the layout parent.

For virtual parts painted by the owner:

- `owner.registerParts("track", "fill")` registers names once and returns the owner for chaining.
- `owner.createPart("thumb")` creates a distinct instance on every call. Keep the returned `StylePart` for repeated names.
- `owner.partHandle("thumb")` returns the first registered instance and throws for an unknown name.
- `owner.partStyle("thumb")` reads the style without creating a handle. Unknown or unstyled parts return `UiStyle.DEFAULT`.

A painted part has no independent layout. `thumb.resolveBounds(area, 8, 12)` centers it in `area` using GCSS sizing and the supplied natural dimensions. Share the same bounds calculation between drawing and `thumb.bounds(this::thumbBounds)` for automatic hover. For a nonrectangular region use `thumb.hitTest((x, y) -> ...)` in the owner's input coordinates. Manual `hovered(boolean)` requires a part without automatic hit testing.

Use `thumb.focused()` to check whether the part has focus and `thumb.focusVisible()` to decide whether to draw its focus ring. Both refer to this instance, not its owner.

In the owner’s painter, `ctx.paintGcssBox(thumb, bounds)` draws a registered virtual part with its painters and current animation. Each instance has its own timeline. `transform-origin` defaults to the center of `bounds`; percentages use the part's dimensions, not the owner's.

<a id="css-subset"></a>

### Supported GCSS syntax

GCSS implements selected Web CSS features and adds properties such as `focus-outline-color` and application-defined `GcssProperty<T>` extensions. The two languages are not interchangeable. When porting a theme, check the syntax with `new GcssParser().strict(true).parse(gcssText)` rather than relying on a browser preview.

- **Matching:** Use `*`, type, ID, class, selector lists, descendants, direct children (`>`) and adjacent siblings (`+`). `A + B` matches `B` only when `A` immediately precedes it under the same parent. `:root` matches the sheet’s scope root. `:is()` and `:not()` use the most specific argument; `:where()` adds no specificity. `input:placeholder-shown` targets the field, unlike `input::placeholder`.
- **Attributes:** Set `node.attribute("data-kind", "save")` to match `[data-kind]` (presence) or `[data-kind="save"]` (equality). Pass `null` to remove the attribute. Use `^=`, `$=` and `*=` for a prefix, suffix or substring. `[tags~=rare]` matches a whole whitespace-separated word; `[lang|=zh]` matches `zh` or a value starting with `zh-`. Values are case-sensitive by default (`s`); `[data-kind=SAVE i]` ignores case for ASCII letters only.
- **Structure:** `:empty` matches nodes without children. Use `:first-child`, `:last-child` or `:only-child` for the first, last or sole child. `:nth-child()` counts from the start and `:nth-last-child()` from the end, both starting at 1. Both accept integers, `odd`, `even` and `An+B` formulas. For example, `:nth-last-child(-n + 2)` matches the last two children.
- **Layout:** Flex, Grid and Block use [GUIL layout](layout.md). Examples include `flex: 1 1 0%`, `flex-flow: row wrap`, `place-items: center`, `repeat(2, minmax(0px, 1fr))` and logical sizes and edges such as `inline-size` and `padding-inline-start` in horizontal LTR/RTL layout. Lengths include `px`, `%`, `em`, `rem`, `ch`, `vw`, `vh`, `vmin`, `vmax`, `calc()`, `min()`, `max()` and `clamp()` where the property allows them. `@media` checks viewport width/height in logical pixels, including `min-` and `max-`; use [responsive builders](#responsive-layout) to branch on a container instead.
- **Named grid areas:** Each quoted row must have the same number of cells. Use `.` for an empty cell. Names are case-sensitive and each area must form a rectangle. Redefine the template in `@media` to move items. `grid-template-areas: none` clears the template; set `grid-area: auto` separately to restore automatic item placement.
- **Paint:** Use named colors, `transparent`, hex, `rgb()` or `hsl()`. Hex alpha comes last: `#33669980` in GCSS is `0x80336699` in Java. Use `background` with a color or `linear-gradient(...)`, per-side borders, `border-radius`, `outline` and `box-shadow` for surfaces. The host supplies fonts and draws glyphs.
- **Text:** Set `font-family`, `font-style`, `font-weight`, `font-size` and `line-height` separately instead of using `font`. Replace size keywords with lengths or percentages, e.g. `16px` for `medium` and `1.2em` for `larger`. Use `text-align: start`, `end`, `left`, `right` or `center` for text. For legacy block alignment use Java `TextAlign.LEGACY_*`, not `-webkit-*` values. `letter-spacing`, `white-space`, `overflow-wrap`, `text-overflow` and `text-transform` control spacing, wrapping and display.
- **Text effects:** Use `text-decoration: none` or combine `underline`, `overline` and `line-through`. `text-decoration-style` accepts `solid` (default), `double`, `dotted`, `dashed` and `wavy`. Set `text-decoration-line`, `text-decoration-color` and `text-decoration-thickness` separately or use `text-decoration: underline wavy 1px #fc0`. Set `text-shadow: none` or supply one offset pair and an optional color, e.g. `text-shadow: 1px 1px #0008`. Omit the blur radius, even when zero.
- **Interaction:** `visibility: hidden` retains layout space; use `pointer-events: none` to let pointer input pass through. `cursor` supplies a host cursor request; `z-index` orders siblings for painting and picking. A negative value on `tabs::part(indicator)` paints the indicator beneath the tabs.
- **Motion:** `transition` and `@keyframes` animate `opacity`, `background-color`, `translate`, uniform `scale` and supported `transform` combinations, not layout properties or rotation. For stepped timing, choose `steps(4, start)` or `steps(4, end)` (the default). `jump-start` and `jump-end` are aliases for `start` and `end`. `jump-both` jumps at both endpoints; `jump-none` jumps only between them and requires at least two steps. Use `animation` or its longhands to play keyframes. For example, pulse a busy button:

```css
@keyframes pulse { from { opacity: 1; } to { opacity: 0.5; } }
button[data-busy] { animation: pulse 600ms ease-in-out infinite alternate; }
```

For example, move the sidebar below the content on narrow viewports:

```css
.page {
    display: grid;
    grid-template-columns: 160px 1fr;
    grid-template-areas: "title title" "sidebar content";
}
.title { grid-area: title; }
.sidebar { grid-area: sidebar; }
.content { grid-area: content; }
@media (max-width: 480px) {
    .page { grid-template-columns: 1fr; grid-template-areas: "title" "content" "sidebar"; }
}
```

To style one control in response to another, call `bindClass("expanded", expanded)` on their common parent and target `.expanded .details`. In virtual lists, positions reflect the mounted rows. For a stable position in the full list, set classes from the data. For example, call `row.toggleClass("first", index == 0)` when creating, moving or reusing a row.

By default, an unsupported selector such as `:only-of-type` skips the whole rule, including other selectors in the same list. An invalid declaration skips only that declaration, not the rest of the rule. To collect diagnostics, use `new GcssParser().onDiagnostic(d -> System.err.println(d.line() + ":" + d.column() + " " + d.message())).parse(gcssText)` (one-based positions). Use `new GcssParser().strict(true).parse(gcssText)` to fail fast when checking your own stylesheet.

## Apply a theme

Pass `null` to `inputTextColor`, `disabledTextColor`, `focusOutlineColor` or `placeholderColor` to follow `textColor` again. `dropdownHighlightedTextColor(null)` follows the control background unless it is transparent, then falls back to `textColor`. A color of `0` explicitly sets transparency.

Copy the active theme with `toBuilder()` to preserve host painters:

```java
var theme = runtime.theme().toBuilder()
    .inputTextColor(0xFFF0F4F8)
    .invalidBorderColor(0xFFFF7755)
    .accentColor(0xFF77CCFF)
    .metrics(m -> m.scrollbarThickness(8)
        .dropdownArrowWidth(19).dropdownArrowLayout(IndicatorLayout.END)
        .dropdownMenuInset(1)
        .tabGap(4).tabPadding(5, 8).tabContentGap(8)
        .tabIconSize(14).tabIconGap(4).tabArrowWidth(22))
    .surfacePainter("input", ctx -> {
        var b = ctx.bounds();
        ctx.canvas().fillRect(b.left(), b.top(), b.right(), b.bottom(), 0xFF202830);
    })
    .partPainter("checkbox", "indicator", ctx -> {
        var b = ctx.bounds();
        ctx.canvas().fillRect(b.left(), b.top(), b.right(), b.bottom(), 0xFF303840);
    }).build();
runtime.theme(theme);
```

- **Scope & metrics:** Use `panel.theme(theme)` for a subtree and `panel.theme(null)` to inherit (menus, tooltips, and anchored overlays follow their source node). `UiMetrics` holds layout and hit-testing dimensions (`scrollbarThickness`, `dropdownMenuInset`, `dropdownArrow*`, `cycleIndicator*`, `tab*`, `treeIndent`); adding or removing a painter for an auto-sized indicator can change the space it reserves.
- **Editors & bars:** `surfacePainter("input", p)` and `surfacePainter("textarea", p)` replace only the surface, preserving text, selection and caret. The theme’s `textFieldPainter` / `textAreaPainter` take over the entire editor. `inputTextColor` styles editor text and caret (`null` restores theme text color). `ProgressBar.fillColor()` and `NumberField.invalidBorderColor()` return explicit overrides (`null` = inherit/fallback, `0` = transparent).
- **Indicators & tabs:** Use `partPainter("dropdown", "arrow", p)` or `partPainter("cycle-button", "indicator", p)` for the indicator. `IndicatorLayout.INLINE` centers it with the label; `END` pins it to the trailing edge. `dropdownHighlightedTextColor` styles the keyboard-highlighted option. Add tab icons via `new Tabs.Tab("Grid", page, iconPainter)` and customize overflow arrows with `painter(Tabs.ArrowPainter.class, (ctx, left) -> ...)`.

### Painters

Choose a slot on `UiTheme.builder()` or override it on one node. `type` and `name` are strings; `p` is a `CustomPainter`. Pass `null` to clear that override. To read a registration on `UiTheme`, omit the last argument, e.g. `theme.partPainter("slider", "thumb")`.

| Slot | Theme builder | Node |
| --- | --- | --- |
| Background and border, keeping content | `surfacePainter(type, p)` | `node.surfacePainter(p)` |
| One [control part](#control-parts) | `partPainter(type, name, p)` | `node.partPainter(name, p)` |
| Decoration after the children | `overlayPainter(type, p)` | `node.overlayPainter(p)` |

Use the same names as in GCSS. An unknown part on a node throws `IllegalArgumentException`; declare custom parts before registering their painters. A theme can target types not yet mounted, so it validates identifier syntax only.

The three slots above match `styleType()` exactly, not the Java class. Use `surfacePainter("button", p)` for a button background, or `surfacePainter("save", p)` after `.styleType("save")`. `panelBackground(true)` opts into `surfacePainter("panel", p)`.

A surface painter keeps the control’s focus outline. If your artwork already shows focus, hide the outline with `style(s -> s.focusOutlineColor(0))` or GCSS `focus-outline-color: transparent`. Drawing is clipped to the node’s visible bounds, extended only to fit its own GCSS outer shadows and outline.

For `dropdown::part(trigger)`, register `partPainter("dropdown", "trigger", p)` on the theme or `dropdown.partPainter("trigger", p)` on the owner. The same rule applies to `menu` and `arrow`. A real node exposed via `partOf` replaces only its own drawing: the trigger’s label still paints independently. Virtual parts such as `slider::part(thumb)` use the same keys.

Use the `PaintContext` supplied to the callback; it has no public constructor. `ctx.part()` returns the current `StylePart` or `null`. **To replace** the current slot, draw without delegating. **To decorate**, call `ctx.paintDefault()` first. It delegates the current slot once to the next layer (instance → theme → built-in), skipping missing painters. `ctx.paintGcssBox()` draws the GCSS box directly instead.

A control’s `.painter(...)` takes over its own drawing, including the surface and virtual parts, but not children or the overlay. `Ui.custom(painter)` and `CustomNode.painter(...)` supply content after the surface. Scrollbars still use `scrollbarPainter(p)`.

For dropdown options, tabs and trees, register callbacks by interface rather than `styleType()`. For example, use `builder.painter(Dropdown.OptionPainter.class, p)` to register an option painter and `theme.painter(Dropdown.OptionPainter.class)` to read it. The other keys are `Tabs.TabPainter.class`, `Tabs.ArrowPainter.class`, `Tree.RowPainter.class`, `Tree.IndicatorPainter.class` and `Tree.LinePainter.class`.

**Reveal a texture without stretching it**

`ctx.bounds()` is the current part’s rectangle; `ctx.visibleBounds()` is its visible portion. Hidden or zero-sized parts are skipped. Ordinary virtual parts are hard-clipped only to the node’s visible area. Wrap a painter in `CustomPainter.clipped(...)` to clip strictly to the visible part.

On progress bars, sliders and [range sliders](#range-sliders), `::part(fill)` covers only the filled segment. Lay out the texture across the control’s `trackBounds()` so the pattern stays fixed as values change. A range slider fills the interval between the thumb centers by default. Use `lowerThumbBounds()` and `upperThumbBounds()` to locate the two thumbs. Here the theme replaces the fill with stripes and draws a beveled frame above the bar. The instance delegates to the theme, then adds a spark at the leading edge, outside the texture’s strict clip:

```java
var striped = UiTheme.builder()
    .partPainter("progress", "fill", CustomPainter.clipped(ctx -> {
        var t = ((ProgressBar) ctx.node()).trackBounds();
        var c = ctx.canvas();
        c.fillRect(t.left(), t.top(), t.right(), t.bottom(), 0xFFB54A12);
        for (int x = t.left(); x < t.right(); x += 8) {
            c.fillRect(x, t.top(), Math.min(x + 4, t.right()), t.bottom(), 0xFFFF9828);
        }
    }))
    .overlayPainter("progress", ctx -> {
        var b = ctx.bounds();
        var c = ctx.canvas();
        c.fillRect(b.left(), b.top(), b.right(), b.top() + 1, 0xFFFFDB99);
        c.fillRect(b.left(), b.top(), b.left() + 1, b.bottom(), 0xFFFFDB99);
        c.fillRect(b.left(), b.bottom() - 1, b.right(), b.bottom(), 0xFF552A19);
        c.fillRect(b.right() - 1, b.top(), b.right(), b.bottom(), 0xFF552A19);
    }).build();

var bar = Ui.progressBar().value(0.65).theme(striped);
bar.partPainter("fill", ctx -> {
    ctx.paintDefault();
    var f = ctx.bounds();
    int x = ctx.node().isRtl() ? f.left() : f.right();
    ctx.canvas().fillCircle(x, f.top() + f.height() / 2.0, 2, 0xFFFFF4C2);
});
```

For a **status dot** with a separate outline, pass the center and radii in local logical coordinates and the color in ARGB. `fillRing` takes the inner radius first and leaves the center untouched:

```java
node.overlayPainter(ctx -> {
    double cx = ctx.bounds().right() - 8;
    double cy = ctx.bounds().top() + 8;
    ctx.canvas().fillCircle(cx, cy, 3, 0xFF36B37E);
    ctx.canvas().fillRing(cx, cy, 5, 6, 0xFF36B37E);
});
```

For a **rounded badge**, `strokeRoundedRect` draws inside the bounds, so pass the same bounds and radius as the fill:

```java
node.surfacePainter(ctx -> {
    var b = ctx.bounds();
    ctx.canvas().fillRoundedRect(b.left(), b.top(), b.right(), b.bottom(), 4, 0xFF24313A);
    ctx.canvas().strokeRoundedRect(b.left(), b.top(), b.right(), b.bottom(), 4, 1, 0xFF36B37E);
});
```

`PaintCanvas` draws all these shapes with `fillRect` by default. Hosts can override them for antialiasing or GPU rendering. The rounded rectangle overrides also apply to GCSS solid backgrounds, and to solid borders and outlines with one color and width, when all four corners share one circular radius. Other corner shapes still use `fillRect`.

Override `PaintCanvas.fillBoxShadow(clip, shadow)` to accelerate individual GCSS `box-shadow` layers. Draw only inside the local `clip`. For outer shadows, leave the original rounded box (`shadow.bounds()` and `shadow.radius()`) clear even under translucent backgrounds. For `shadow.inset()`, the box already excludes the border; draw only inside it. Offsets move the shadow, not the mask. A positive `spread()` enlarges an outer shadow or shrinks the inset hole.

Call `PaintCanvas.super.fillBoxShadow(clip, shadow)` for unsupported layers. GUIL keeps unequal or elliptical corners, complex inner contours from asymmetric borders and software opacity on the CPU.

Override `PaintCanvas.fillLinearGradient(clip, gradient)` to accelerate GCSS `linear-gradient()` layers on rectangles and boxes with one circular corner radius. `gradient.bounds()` is the full local box; draw only inside `clip` without restarting the gradient. `start()` gives the distance at the top-left pixel center. Moving one logical pixel right or down adds `dx()` or `dy()`. Each `position(i)` is a distance in logical pixels and `color(i)` is straight ARGB with `currentColor` resolved. Interpolate with premultiplied alpha; at equal positions the last stop wins.

Call `PaintCanvas.super.fillLinearGradient(clip, gradient)` for unsupported layers. Unequal or elliptical corners and software opacity use the rectangle fallback. The color picker's two-color gradients use `fillGradientRect` independently.

Override `PaintCanvas.fillCheckerboard(bounds, tileSize, baseArgb, tileArgb)` to accelerate transparency previews on color swatches and the alpha track. Fill the base first, then overlay alternating squares starting at the top-left corner of `bounds`. Keep this origin when clipping. With translucent colors, composite the squares over the base rather than replacing it. The default implementation uses `fillRect`.

## Right-to-left layout

Set `direction(Direction.RTL)` or GCSS `direction: rtl` on the root or any subtree:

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
    .style(s -> s.padding(8).gap(4).backgroundColor(0xFF202830).textColor(0xFFFFFFFF));
var dialog = runtime.showModal(panel, 24, 16)
    .backdrop(0x80000000).dismissOnBackdropClick(true);
close.onClick(dialog::close);
```

For reusable `AnimatedOverlay`, toggle visibility with `overlay.open(true)` / `overlay.open(false)` (`isOpen()` turns `false` as soon as the exit animation starts).

## Input and cursors

Return `true` in the host key handler when GUIL consumes the key, a modal is open, or a text editor has focus:

```java
boolean handleKey(UiRuntime runtime, UiKey key, int keyCode, int scanCode,
                  int modifiers, boolean pressed, boolean repeat) {
    var event = new UiKeyEvent(key, keyCode, scanCode, modifiers, pressed && repeat);
    return (pressed ? runtime.keyDown(event) : runtime.keyUp(event))
        || runtime.capturesKeyboard()
        || runtime.capturesTextInput();
}
```

- **Lost pointer capture:** Call `runtime.cancelPointerCapture()` when the host cancels a gesture. This preserves keyboard focus and ends the gesture without committing. For an actual release, call `mouseUp` with the pointer coordinates even if they are outside the control.
- **Keys & text:** `keyDown` and `keyUp` accept a `UiKeyEvent` or a `UiKey` with an optional `KeyModifiers` bitmask. Map standard keys such as `Q`, `DIGIT_5`, `F8`, `KP_ENTER` or `RIGHT_SHIFT`, and forward unmapped keys as `UiKey.UNKNOWN` with host-specific codes (`UiKeyEvent.NO_CODE` when unavailable, `false` when repeats are not distinguished; `keyUp` rejects `repeat() == true`). Override `CustomInputHandler.onKeyDown(UiNode, UiKeyEvent)` or `onKeyUp(UiNode, UiKeyEvent)` to handle keys; `onKeyUp` runs on the current focus without repeating Tab traversal or Escape dismissal. Forward Unicode code points via `charTyped(int)`, and override `CustomInputHandler.capturesTextInput(UiNode)` for custom text editors.
- **Tab navigation:** Tab and Shift+Tab move focus before control callbacks. For an embedded UI, return `false` from `UiHost.wrapTabFocus()` and skip the `capturesTextInput()` fallback for unhandled `UiKey.TAB` presses so focus can leave the UI even from a text editor. Modals always wrap.
- **Undo & redo:** Map `UiKey.Z` and `UiKey.Y` for `TextField` and `TextArea`. Ctrl+Z undoes one edit and restores the selection; Ctrl+Y or Ctrl+Shift+Z redoes it. Use `META` for Command on macOS. Each editor keeps up to 100 edits. New edits discard redo history. Replacing text externally, rebinding to a different state or unmounting clears history. Lowering `maxLength` preserves history if the current text still fits; undo and redo stop before an edit that would exceed the limit.
- **Number fields:** With the editor focused, undo also reverses Enter formatting and button or wheel steps, restoring the draft and its last committed value.
- **Cursors:** Map `runtime.cursorAt(mouseX, mouseY)` to native cursors (see [DemoPanel](../examples/java2d/src/main/java/dev/aika/guil/examples/java2d/DemoPanel.java)). Override per node with `node.cursor(CursorShape.GRAB).dragCursor(CursorShape.GRABBING)` or per coordinate with `node.cursorResolver((x, y) -> ...)` (`null` falls back / clears).
- **Text hits:** `runIndexAt(x, y)` takes layout coordinates and returns the source index used by `onRunClick`, or `-1` for a miss. For inline text it indexes `InlineContent.runs()`; for `RichText` it indexes `RichText.spans()`.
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

## Motion preferences

`UiHost.motionPreference()` defaults to `MotionPreference.FULL`. When the host setting changes, call `runtime.invalidateMotionPreference()`. You can also override it for one runtime, including its overlays, without remounting:

```java
runtime.motionPreference(MotionPreference.REDUCED);
// Later, follow the current host setting again.
runtime.motionPreference(null);
```

- `FULL` plays configured animations. `REDUCED` keeps finite opacity and background color tweens, including modal fades. Transforms and control indicators jump to their targets; springs and repeating GCSS animations stop.
- `OFF` also skips fades and keeps the focused caret steady. Static transforms and tooltip delays still apply.
- In both modes, `AnimatedDouble.animateTo` and `play` publish only the target or final keyframe on the next `render`. Call `snapTo` for an immediate change. For custom painting and loops, check `runtime.motionPreference()` or `node.motionPreference()` before scheduling more motion.

GCSS matches `@media (prefers-reduced-motion: reduce)` in both `REDUCED` and `OFF`, and `no-preference` in `FULL`. Media rules can supply alternatives but cannot re-enable skipped motion:

```css
@media (prefers-reduced-motion: reduce) {
    button { transition: none; }
}
```

## Scale origin

Pin the bottom center of a node while scaling it:

```java
var marker = Ui.column(Ui.text("20 / 20"))
    .transformOrigin(0.5, 1)
    .visual(v -> v.scale(0.75));
```

`transformOrigin(x, y)` takes fractions in `[0, 1]` from the box's top-left (default `(0.5, 0.5)`), skips layout, applies before translation, and requires `PaintCanvas.supportsTransforms()` to return `true`.

### Combine visual bindings

Drive three effects on one node from elapsed seconds. Clicking the button stops only the shake:

```java
UiNode effects(ReadOnlyState<Double> seconds) {
    var marker = Ui.column(Ui.text("20 / 20"))
        .transformOrigin(0.5, 1)
        .bindVisual("wave", seconds, (t, v) -> v.translateY(4 * Math.sin(3 * t)))
        .bindVisual("shake", seconds, (t, v) -> v.translateX(2 * Math.sin(60 * t)))
        .bindVisual("bounce", seconds, (t, v) -> v.scale(1 + 0.1 * Math.abs(Math.sin(6 * t))));
    return Ui.column(marker, Ui.button("Stop shake").onClick(() -> marker.unbindVisual("shake")));
}
```

- Channel names must be non-null and nonblank and match exactly. Removing an unknown channel does nothing. Bindings follow the node's lifetime; once mounted, state changes appear on the next render.
- `bindVisual(state, updater)` still replaces only the default channel. All channels, including the default, combine in first-registration order. Rebinding keeps the channel's position; removing and adding it again puts it last.
- Translations add, scales and opacities multiply, and the last channel to specify a background wins. Channels share one `transformOrigin`, not a stack of transforms. Use nested nodes for separate scale origins.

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
