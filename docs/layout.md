# Gizmo's UI Library · Layout

[Back to README](../README.md) · English | [简体中文](layout.zh-CN.md) · [UI runtime](ui.md)

[Sidebar](#keep-a-sidebar-fixed) · [Grid](#span-two-grid-columns) · [Clamped track](#clamp-a-track-between-two-sizes) · [Blocks](#stack-blocks-vertically) · [Badge](#pin-a-badge-to-a-corner) · [Measuring](#remeasure-changed-content) · [Rounding](#keep-centered-content-still)

These snippets need only `guil-layout`. Import `dev.aika.guil.*` and run each example inside a method.

## Keep a sidebar fixed

Call `computeLayout` on the root. Each child’s `layout()` gives its position relative to its parent.

![At widths 320 and 480 the sidebar stays 80 pixels wide while content grows from 232 to 392.](images/layout-sidebar.svg)

```java
var sidebar = Node.leaf().width(80).flexShrink(0);
var content = Node.leaf().grow(1);
var row = Node.row(sidebar, content).gap(8).fill();

row.computeLayout(320, 180);
assert content.layout().x() == 88;
assert content.layout().width() == 232;

row.computeLayout(480, 180);
assert content.layout().width() == 392;
```

## Span two grid columns

The heading fills the first row. The label uses 80 pixels and the value takes the remaining width.

![A 300-pixel heading spans an 80-pixel label, an 8-pixel gap and a 212-pixel value.](images/layout-grid.svg)

```java
var heading = Node.leaf().height(24).gridColumnSpan(2);
var label = Node.leaf().height(16);
var value = Node.leaf().height(16);
var grid = Node.grid(heading, label, value)
    .columnTracks(Track.px(80), Track.fr(1))
    .gap(8).width(300);

grid.computeLayout();
assert heading.layout().width() == 300;
assert value.layout().x() == 88;
assert value.layout().y() == 32;
assert value.layout().width() == 212;
```

## Clamp a track between two sizes

The sidebar takes 30% of the grid, but never less than 120 or more than 240 pixels.

```java
var sidebar = Length.percent(30).max(Length.px(120)).min(Length.px(240));
var nav = Node.leaf();
var content = Node.leaf();
var grid = Node.grid(nav, content)
    .columnTracks(Track.calc(sidebar), Track.fr(1)).fill();

grid.computeLayout(300, 180);
assert nav.layout().width() == 120;

grid.computeLayout(600, 180);
assert nav.layout().width() == 180;

grid.computeLayout(1000, 180);
assert nav.layout().width() == 240;
```

`Length` values also support `plus` and `times`. `Track.calc` accepts only calculated lengths. If the result is plain pixels or a plain percentage, use `Track.px` or `Track.percent`.

## Stack blocks vertically

A block with automatic width fills the space inside its parent’s padding.

![Title and body stack with a 4-pixel gap and 8 pixels of padding around both.](images/layout-block.svg)

```java
var title = Node.leaf().height(20);
var body = Node.leaf().height(60).marginTop(4);
var panel = Node.block(title, body).width(200).padding(8);

panel.computeLayout();
assert body.layout().y() == 32;
assert body.layout().width() == 184;
```

## Pin a badge to a corner

An absolute child leaves the other children’s space intact.

![A 16 × 16 badge sits 4 pixels from the top and right of a 120 × 80 image.](images/layout-badge.svg)

```java
var image = Node.leaf().fill();
var badge = Node.leaf().size(16, 16).absolute().top(4).right(4);
var card = Node.column(image, badge).size(120, 80);

card.computeLayout();
assert image.layout().height() == 80;
assert badge.layout().x() == 100;
assert badge.layout().y() == 4;
```

## Remeasure changed content

Return the content size from the leaf callback. This example uses 8 pixels per character. When external data changes, call `invalidateMeasure()` before the next layout.

![Changing Map to Maps increases the padded row width from 32 to 40.](images/layout-measure.svg)

```java
var text = new StringBuilder("Map");
var label = Node.leaf(input -> new Size(text.length() * 8, 12));
var row = Node.row(label).padding(4);

row.computeLayout();
assert row.layout().width() == 32;

text.append("s");
label.invalidateMeasure();
row.computeLayout();
assert row.layout().width() == 40;
```

Style and child changes invalidate layout automatically. Read `layout()` again after recomputing to get the new snapshot.

## Keep centered content still

By default, positions round cumulatively from the root, so a fractional ancestor offset can shift content by a pixel inside a box of unchanged size. `LayoutOptions.SNAPPED` rounds content relative to the snapped edge of each whole-pixel box instead.

```java
var label = Node.leaf().size(30, 9);
var button = Node.row(label).size(60, 20).center();
var root = Node.column(button).padding(0.5f);
var max = AvailableSpace.maxContent();

root.computeLayout(max, max, LayoutOptions.DEFAULT);
assert label.layout().y() == 5;

root.computeLayout(max, max, LayoutOptions.SNAPPED);
assert label.layout().y() == 6; // same as without the 0.5 px offset
```

`UiRuntime` already uses `SNAPPED`. Use `LayoutOptions.UNROUNDED` to read fractional results.
