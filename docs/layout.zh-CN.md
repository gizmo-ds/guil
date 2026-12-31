# Gizmo's UI Library · 布局

[返回首页](../README.zh-CN.md) · [English](layout.md) | 简体中文 · [UI 运行时](ui.zh-CN.md)

[侧栏](#固定侧栏宽度) · [网格](#让标题横跨两列) · [轨道限宽](#限制轨道的最小和最大宽度) · [区块](#让区块上下排列) · [角标](#把角标固定在右上角) · [测量](#内容变化后重新测量) · [取整](#避免居中内容偏移)

只需 `guil-layout`。导入 `dev.aika.guil.*` 后，把各节示例放进方法中运行。

## 固定侧栏宽度

在根节点上调用 `computeLayout`。子节点的 `layout()` 返回相对于父节点的位置和自身尺寸。

![总宽从 320 增至 480 时，侧栏保持 80 像素，内容区从 232 增至 392 像素。](images/layout-sidebar.svg)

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

## 让标题横跨两列

标题占满第一行。第二行的标签宽 80 像素，值占剩余宽度。

![标题横跨 300 像素。下方标签宽 80 像素，间距 8 像素，值宽 212 像素。](images/layout-grid.svg)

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

## 限制轨道的最小和最大宽度

侧栏占网格宽度的 30%，但不小于 120 像素，也不大于 240 像素。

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

`Length` 还支持 `plus` 和 `times`。`Track.calc` 只接受计算长度，结果为纯像素或纯百分比时，请改用 `Track.px` 或 `Track.percent`。

## 让区块上下排列

宽度为自动的区块会填满父节点内边距之间的空间。

![标题和正文上下排列，相隔 4 像素，外围留出 8 像素内边距。](images/layout-block.svg)

```java
var title = Node.leaf().height(20);
var body = Node.leaf().height(60).marginTop(4);
var panel = Node.block(title, body).width(200).padding(8);

panel.computeLayout();
assert body.layout().y() == 32;
assert body.layout().width() == 184;
```

## 把角标固定在右上角

绝对定位的角标不占用其他子节点的空间。

![16 × 16 的角标距图片上边和右边各 4 像素，图片仍占满 120 × 80。](images/layout-badge.svg)

```java
var image = Node.leaf().fill();
var badge = Node.leaf().size(16, 16).absolute().top(4).right(4);
var card = Node.column(image, badge).size(120, 80);

card.computeLayout();
assert image.layout().height() == 80;
assert badge.layout().x() == 100;
assert badge.layout().y() == 4;
```

## 内容变化后重新测量

叶节点的测量回调返回内容尺寸。这里按每个字符 8 像素计算。外部数据改变后，在下次布局前调用 `invalidateMeasure()`。

![文字由 Map 变成 Maps 后，含内边距的行宽从 32 增至 40 像素。](images/layout-measure.svg)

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

修改样式或子节点会自动使布局失效。重新计算后，再调用 `layout()` 获取新快照。

## 避免居中内容偏移

默认从根节点开始累积取整，祖先的小数偏移可能让固定尺寸盒子里的内容移动一个像素。`LayoutOptions.SNAPPED` 改为从每个整像素盒子取整后的边缘开始计算内容位置。

```java
var label = Node.leaf().size(30, 9);
var button = Node.row(label).size(60, 20).center();
var root = Node.column(button).padding(0.5f);
var max = AvailableSpace.maxContent();

root.computeLayout(max, max, LayoutOptions.DEFAULT);
assert label.layout().y() == 5;

root.computeLayout(max, max, LayoutOptions.SNAPPED);
assert label.layout().y() == 6; // 与没有 0.5 像素偏移时相同
```

`UiRuntime` 已默认使用 `SNAPPED`。需要小数结果时，使用 `LayoutOptions.UNROUNDED`。
