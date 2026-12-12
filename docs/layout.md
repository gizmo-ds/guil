# Gizmo's UI Library · Layout

[Back to README](../README.md) · English | [简体中文](layout.zh-CN.md) · [UI runtime](ui.md)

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
