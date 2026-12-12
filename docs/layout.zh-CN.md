# Gizmo's UI Library · 布局

[返回首页](../README.zh-CN.md) · [English](layout.md) | 简体中文 · [UI 运行时](ui.zh-CN.md)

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
