# Gizmo's UI Library · UI 运行时

[返回首页](../README.zh-CN.md) · [English](ui.md) | 简体中文 · [布局](layout.zh-CN.md) · [Minecraft](minecraft.zh-CN.md)

[无预设样式](#无预设样式的控件) · [接入宿主](#接入宿主) · [列表与滚动](#列表与滚动) · [树形控件](#树形控件) · [分割面板](#分割面板) · [无限画布](#无限画布) · [响应式布局](#响应式布局) · [富文本标签](#富文本标签) · [控件](#控件) · [GCSS](#gcss-样式) · [主题](#应用主题) · [RTL](#从右向左布局) · [弹窗](#弹窗与浮层) · [输入与指针](#输入与指针) · [动态挂载](#动态挂载子树) · [动效偏好](#动效偏好) · [缩放原点](#缩放原点) · [子树渲染](#子树渲染)

## 无预设样式的控件

GUIL 提供布局、命中区域、键盘导航和状态管理，不自带皮肤。`UiTheme.DEFAULT` 的后备文字颜色为黑色，装饰色透明。不设置样式时，按钮可能看起来只是文字；即使滑轨不可见，滑块仍能响应输入。下方插图展示的是应用样式后的效果。

请同时设置前景色和背景色，显式指定间距、尺寸、边框和状态反馈，尤其是 `:focus-visible`、禁用状态、选区与勾选标记。如果宿主通过 `UiHost.theme()` 安装了绘制器，可为原生控件保留它们；希望 GCSS 绘制表面时，请移除接管该表面的绘制器。`runtime.styleSheet(null)` 只移除全局样式表，不会移除局部样式表、Java 样式或绘制器。

[示例样式表](../examples/shared/src/main/resources/guil-demo.gcss)属于应用代码。可将它复制到自己的资源目录，读取一次文本后调用 `runtime.styleSheet(GcssStyleSheet.parse(gcssText))`；也可按 [GCSS 样式](#gcss-样式)中的示例只设置一棵子树。库本身不依赖任何演示资源。

## 接入宿主

将 `guil-ui` 和 `guil-layout` 加入类路径并运行 `Settings.java`。第一帧输出 `Volume: 50`，模拟点击勾选静音后下一帧输出 `Muted`。

![点击 Mute 后，音量滑块保持在中点，状态从 Volume: 50 变为 Muted。](images/ui-settings.svg)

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

- **宿主与画布：** 在 [PaintCanvas](../guil-ui/src/main/java/dev/aika/guil/ui/PaintCanvas.java) 中实现五参数 `drawText`（四参数 `drawText` / `drawSpan` 默认无阴影），窗口宿主需维护裁剪栈（见 [DemoPanel](../examples/java2d/src/main/java/dev/aika/guil/examples/java2d/DemoPanel.java)）。[UiHost](../guil-ui/src/main/java/dev/aika/guil/ui/UiHost.java) 测量、输入和绘制必须使用一致的字体、缩放与逻辑坐标。
- **生命周期：** 在 UI 线程复用同一个 `UiRuntime`。尺寸变化时调用 `resize(w, h)` 或 `viewport(x, y, w, h)`，每帧调用 `render(canvas, mouseX, mouseY)`，关闭时调用 `close()`。

若宿主支持多种字体，实现 `TextMeasurer.measure(TextSpan)`、`wrapLines(TextSpan, float)` 与 `PaintCanvas.drawSpan(...)` 时，请按相同的 `TextSpan.fontFamily()`、`fontWeight()` 和 `italic()` 选择字体。基础字符串接口不会选取字体。缩放字形、平移或缩放子树需要实现 `supportsTransforms()`、`pushTransform(...)` 和 `popTransform()`。若要让重叠内容作为整体应用透明度，请实现 `supportsOpacityLayers()`、`pushOpacityLayer(double)` 和 `popOpacityLayer()`，否则透明度会逐个图元应用。动画以 `UiHost.nanoTime()` 计时。

## 列表与滚动

将上例的 `settings` 换成 `search`。`query` 变化时 `scope.derived` 自动重新计算结果。

![输入 C 后，列表只显示 Compass 和 Clock。](images/ui-search.svg)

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

- **长列表：** 将 `Ui.scroll(Ui.list(...))` 替换为固定行高的 `Ui.virtualList`，并为每项提供稳定唯一的键：

```java
Ui.virtualList(matches, 16, name -> name, Ui::text,
    (name, row) -> ((TextNode) row).text(name)).style(s -> s.height(60))
```

- **变高列表：** 用 `Ui.variableVirtualList` 传入正整数像素预估行高（固定值或按项估算函数，不含间距与内边距）、不可变数据快照和稳定唯一的键。前置插入项时保持当前滚动位置；`.stickToBottom(true)` 在位于底部时跟随新增项：

```java
record Message(long id, String text) { }
var messages = scope.state(List.of(new Message(1, "你好")));
Ui.variableVirtualList(messages, 32, Message::id, m -> Ui.multilineText(m.text()),
    (m, row) -> ((TextNode) row).text(m.text()))
    .stickToBottom(true).style(s -> s.fillWidth().height(240));
```

- **静态数据：** `Ui.variableVirtualList(items, 32, Message::id, m -> Ui.multilineText(m.text()))` 在构建时读取一次普通的 `List<Message>`，无需 `UiScope` 和更新回调。也可以传入按项估算高度的函数。
- **滚动定位：** `scrollView.scrollIntoView(node)` 滚动单个视图；`runtime.focusAndReveal(node[, showFocusRing])` 由内向外滚动所有外层视图并聚焦目标（仅在聚焦成功时返回 `true`，不会切换隐藏标签页或创建未挂载的虚拟行）。
- **横向滚动视图：** 对 `Ui.scrollHorizontal(child)`，`.verticalWheelAsHorizontal(false)` 可将垂直滚轮交给外层视图，`.reserveHorizontalScrollbar(true)` 仅在横向滚动条可见时于内容下方预留轨道空间。隐藏滚动条调用 `view.showScrollbar(false)`。

### 自定义下拉选项

用 `optionContent` 单独设置展开后的选项布局。下面的例子让标题占满剩余宽度，把分类推到行末。

```java
record FileEntry(String name, String category) {}
var files = List.of(new FileEntry("Groceries", "Personal"), new FileEntry("Meeting notes", "Work"));
var picker = Ui.dropdown(files, FileEntry::name)
    .optionContent(file -> Ui.row(
        Ui.text(file.name()).style(s -> s.grow(1).minWidth(0)),
        Ui.text(file.category()).addClass("category").style(s -> s.flexShrink(0))
    ).style(s -> s.grow(1).minWidth(0).alignItems(Align.CENTER).gap(8)));
```

在菜单关闭时设置内容工厂。每次调用都要返回一个新的、未挂载的节点，包括重新打开菜单或虚拟行滚出后再滚回时。点击行内任意位置即可选中该项。键盘交互由菜单处理，行内子节点只负责展示，不会获取焦点。触发按钮仍使用原标签，调用 `label(index, text)` 更新标签不会替换自定义内容。

### 虚拟化下拉菜单

默认情况下，打开下拉菜单时会挂载全部选项并测量内容。若各行高度不同，或菜单需要按最宽的一行（包括自定义内容）自动调整宽度，请保留默认模式。选项较多时，可在打开菜单前设置固定行高：

```java
var cities = Ui.dropdown(cityNames, name -> name).virtualize(20);
```

行高必须为正数，单位为像素，包含选项的内边距和边框，菜单的 `gap` 另计。虚拟化菜单默认与触发按钮等宽，最多显示八行。除可见选项外，视口上下方默认各额外挂载一行（如有）。设置 `overscan(0)` 可只挂载可见选项，增大数值可预加载更多行。内容过大时可能被裁剪，可增大行高或加宽菜单。用 `dropdown::part(menu) { width: 240px; height: 120px; }` 可指定菜单宽高。

两种模式都会保存选项列表的快照，并按索引缓存标签。每个索引仅在首次需要标签时调用一次格式化函数：构造时就需要触发按钮的初始标签，其他标签可能直到切换选项、打开或滚动菜单时才会格式化。用 `dropdown.label(index, text)` 可更新已缓存的标签。[`optionContent` 工厂](#自定义下拉选项)则在每次挂载选项时调用，即使同一索引之前已显示过。

### 树形控件

`Ui.tree(...)` 可接收多个根节点。每个 `Tree.Item` 的首个参数是 `String` 或 `TextContent` 标签，其后依次传入子节点。

`.prefix(node)` 位于箭头与标签之间，`.suffix(node)` 对齐行尾。两者都能传入任意尚未挂载的 `UiNode`，包括自定义绘制节点和可交互的组件树。控件自行处理点击。复用同一个 `Item` 时请传入工厂，为每个位置分别创建节点：

```java
var item = new Tree.Item("音频")
    .prefix(() -> Ui.custom(ctx -> {
        var b = ctx.bounds();
        ctx.canvas().fillRect(b.left(), b.top(), b.right(), b.bottom(), ctx.textColor());
    }).style(s -> s.size(8, 8)))
    .suffix(() -> Ui.checkbox("静音"));
```

用 `tree::part(prefix)` 和 `tree::part(suffix)` 设置插槽容器样式。

`tree.leafIndent(8)` 将叶节点前缀或标签前的空箭头位缩至 8 个逻辑像素，不改变分支位置和层级间距。设为 `0` 取消留白，`-1` 恢复跟随 `UiMetrics.treeIndent()`（默认）。也可绑定 `ReadOnlyState<Integer>`。

```java
var selected = scope.state(-1);
var open = scope.state(true);
var tree = Ui.tree(
    new Tree.Item("设置", new Tree.Item("音频"), new Tree.Item("视频")),
    new Tree.Item("帮助")
).selectedIndex(selected).expanded(0, open);
```

索引从 `0` 开始，按先序遍历编号，隐藏节点也计入其中。即使折叠“设置”，“帮助”的索引仍为 `3`。`selectedIndex()` 默认为 `-1`（未选中），调用 `selectedIndex(-1)` 可清除选择。分支默认折叠，用 `expanded(index)` 查询，`expanded(index, true)` 展开。两种设置方法也可像上例一样绑定可写状态。用 `onChange(index -> ...)` 监听选择变化，`onExpand((index, expanded) -> ...)` 监听展开与折叠。`disabled(...)` 接受布尔值或 `ReadOnlyState<Boolean>`，用于禁用输入。

点击指示器只切换展开状态，点击行的其他区域只选中该行。上下键选中上一行或下一行可见节点，Home/End 选中首行或末行可见节点。向右方向键展开分支，已展开时进入第一个子节点；向左方向键折叠已展开的分支，否则移至父节点。RTL 下左右方向键的作用互换。Enter 选中当前行。

空格键切换当前行直接放在插槽中的第一个可见且可用的 `Checkbox`（前缀优先于后缀），不改变行选择和展开状态。没有这样的复选框时，空格键选中当前行。这些复选框与树共用一个 Tab 停靠点。鼠标点击复选框后，方向键从该行继续导航。同一行的第二个复选框、嵌套控件和其他交互控件仍可单独用 Tab 访问。

每行提供 `treeitem` 角色和 `aria-selected` 属性，分支另有 `aria-expanded`。可用 GCSS 设置 `tree::part(row)`、`tree::part(indicator)` 和 `tree::part(label)` 的样式。自定义行绘制器接收 `(context, index, selected)`，指示符绘制器接收 `(context, expanded)`。分别用 `theme.painter(Tree.RowPainter.class)` 和 `theme.painter(Tree.IndicatorPainter.class)` 读取。`UiMetrics.treeIndent()` 默认每级缩进 24。

连接线默认关闭。用 `tree.showLines(true)` 开启，或用 `tree.showLines(state)` 绑定 `ReadOnlyState<Boolean>`，用 `tree.showLines()` 读取当前设置。竖线从父节点展开箭头下方延伸至最后一个子节点的行中心，横线连接每个分支和叶节点。

```css
tree::part(line) { background-color: #8090a0; width: 2px; }
```

`width` 同时设置横线和竖线的粗细。`background-color` 覆盖 `UiTheme.treeLineColor()`（默认使用不透明度为 20% 的文字颜色）。如需自定义绘制，可将 `Tree.LinePainter` 传给 `builder.painter(Tree.LinePainter.class, p)`。其 `paint(context, line)` 接收的 `Tree.Line` 提供 `bounds()`、`color()`、`vertical()` 和 `index()`（竖线对应父节点索引，横线对应子节点索引）。

#### 虚拟滚动

虚拟滚动默认关闭。请在挂载前开启，并限制树形控件的高度：

```java
var muted = scope.state(false);
var tree = Ui.tree(new Tree.Item("音频").suffix(() -> Ui.checkbox("静音", muted)))
    .virtualize(24).overscan(3)
    .style(s -> s.height(400));
```

只挂载视口内的行及其上下各 `overscan` 行。`overscan` 默认为 1，可设为 0 或更大的整数。传给 `virtualize` 的行高必须为正数，单位为逻辑像素，包含内边距和边框。行间距用树形控件的 GCSS `gap` 设置，不使用行外边距。挂载前读取 `children()` 不会创建行或调用插槽工厂。

调用 `virtualize(...)` 后，`tree.viewport()` 即可获取内置的 `ScrollView`；未启用虚拟化时返回 `null`。用 `scrollY()` 读取纵向滚动位置，用 `scrollTo(0, offset)` 恢复位置。

滚动不改变选中状态、展开状态和先序索引。直接传入的插槽节点会复用，但行重新挂载时会再次调用前后缀工厂。若要保留用户的修改，请像上例中的 `muted` 一样，将控件绑定到外部状态。

## 分割面板

`Ui.split(first, second)` 填满可用空间，默认左右排列两个面板（RTL 下第一个面板在右侧）。用 `.vertical(true)` 改为从上到下排列。在宿主示例中加上 `import dev.aika.guil.Length;`：

```java
Element workspace = scope -> {
    State<Length> sidebar = scope.state(Length.percent(30));
    return Ui.split(Ui.text("Files"), Ui.text("Preview"))
        .size(sidebar).min(Length.px(120)).max(Length.percent(60))
        .dividerSize(6);
};
```

- **尺寸：** 第一个面板默认占扣除分割条实际厚度、主轴外边距和间距后剩余空间的 50%。每个面板的份额包含自身的内边距和边框。容器尺寸变化时，只将显示尺寸限制在允许范围内，不改写绑定状态。拖动或用键盘调整时，按原单位更新状态。
- **分割条：** 聚焦后，按排列方向对应的方向键每次移动 1 个逻辑像素，按住 Shift 则每次移动 10 个。按 Home / End 跳到最小值或最大值。`.disabled(true)` 隐藏分割条，两个面板仍可交互。

`onChange` 只通知用户引起的尺寸变化；拖动改变尺寸后松开时，或每次键盘调整生效后，`onCommit` 触发一次。`onDragStart`、`onDragMove` 和 `onDragEnd` 分别在按下、拖动和松开时报告尺寸，即使尺寸没有变化也会触发。因窗口大小变化、禁用等原因失去捕获时也会触发一次 `onDragEnd`，保留最新尺寸，但不触发 `onCommit`。可以用 `split.divider().add(...)` 自定义分割条内容，也可以在任一面板中嵌套另一个分割面板。

用 `split::part(divider) { flex-basis: 6px; }` 覆盖默认的 3px 或 `.dividerSize(...)` 指定的厚度，无需 `!important`。设置 `flex-basis: auto` 时，横向用 `width` 指定厚度，纵向用 `height`。例如，横向分割面板宽 203px、分割条厚 3px、`gap: 10px` 时，默认 50% 下两栏各宽 90px。

## 无限画布

将 `board` 挂到尺寸明确的父容器中。拖动背景平移，滚动滚轮以指针为中心缩放。`world()` 的子节点随视角移动；要让控件固定在视口内，直接添加到画布即可。视口会裁剪超出边界的内容。

滚轮默认缩放范围为 0.25～3 倍，每格倍率为 1.2。用 `board.wheelZoom(0.05, 8, 1.1)` 设置最小值、最大值和每格倍率。范围须满足 `0.001 <= min <= max <= 1024`，倍率须为大于 1 的有限数。修改配置不会移动当前视角，也不限制直接调用 `camera()` 设置的缩放倍数。达到或超过上限后继续放大，或达到或低于下限后继续缩小，视角保持不变。

```java
var board = Ui.infiniteCanvas();
board.world().add(Ui.text("起点").style(s -> s.absolute().left(120).top(80)));
board.add(Ui.button("重置").onClick(() -> board.camera(0, 0, 1))
    .style(s -> s.absolute().left(8).top(8)));
```

宿主需支持裁剪和变换。`camera(x, y, scale)` 设置以视口像素为单位的平移量和缩放倍数（0.001～1024）。普通和虚拟画布的坐标查询与命中测试都能在下一次绘制前使用新视角。用 `worldX()` / `worldY()` 将宿主坐标转换为世界坐标，反向转换用 `hostFromWorldX()` / `hostFromWorldY()`。虚拟画布会将布局原点移到视口附近以保持精度，数据源仍应提供绝对世界坐标，不要减去 `originX()` / `originY()`。

使用虚拟画布时，世界层的子节点由数据源管理。下例在可见区域四周各预加载 64 个视口像素：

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

按堆叠顺序返回各项，每个稳定键只返回一次。判断相交时要计入溢出绘制范围，并一并返回依赖项和 `pinned` 中仍存在的项（持有焦点、指针捕获或浮层）。如果规则可能判断某项根节点的位置、相邻关系或世界节点的 `:empty` 状态，画布会通过 `CanvasViewport.ALL` 请求所有项。数据源变化后调用 `board.invalidateItems()` 请求重新查询。移出挂载集合后，该项的作用域会被释放，需保留的状态应存入模型。键盘只能遍历已挂载的项。

对于可互换的无状态项，`CanvasItemSource.Recycling` 可在同一次窗口更新中将离开项的根节点和作用域交给新进入的项。让 `reuseGroup` 为兼容的键返回同一个对象，不允许复用时返回 `null`。在 `rebind` 中将内容、输入和释放回调全部切换到新键。`rebind` 期间，GCSS 过渡不会从旧键的样式开始播放。画布随时可能改用 `item` 新建实例，不能依赖一定发生复用。

## 响应式布局

根据容器可用内容尺寸（扣除内边距和边框）动态构建子树：

```java
var card = Ui.responsiveWidth(width -> width < 200
    ? Ui.column(image(), description())
    : Ui.row(image(), description()));

var panel = Ui.responsive(size -> size.width() < 200 || size.height() < 120
    ? compactView()
    : fullView());
```

- **`Ui.responsiveWidth` 与 `Ui.responsive`：** `responsiveWidth` 默认占满宽度、高度由内容撑开，仅在宽度变化时重建（适合放在纵向 `ScrollView` 中）；`responsive` 默认填满父容器，宽高任一变化都会重建。
- **状态与尺寸约束：** 重建会替换子节点，需要跨尺寸保留的状态应放在构建器外部。用于分支判断的维度须由父容器或显式样式确定，避免由子节点撑开导致布局反复切换。

## 富文本标签

按钮、复选框、单选框、开关、折叠标题和标签页均支持字符串或 `TextContent`（`RichText` / `HostText`）：

```java
var title = RichText.of(TextSpan.colored("音频", 0xff55ccff));
var panel = Ui.collapsible(title, Ui.checkbox("静音"));
var tabs = Ui.tabs(new Tabs.Tab(title, panel));
```

- 用 `label(state, fn)` 或 `labelContent(state, fn)` 原地更新/绑定标签（`Tabs` 首个参数为从零开始的页码，如 `tabs.label(0, "声音")`）。
- `Dropdown` / `CycleButton` 可用 `Ui.dropdownContent`、`Ui.cycleButtonContent` 或按索引更新（如 `dropdown.label(0, "自动")`）。字体重载后调用 `runtime.invalidateTextMetrics()`，已打开的菜单会同步调整尺寸。
- `TextField` 和 `TextArea` 的占位文字支持 `String` 或 `TextContent`，`placeholder()` 返回 `TextContent`。
- `Ui.text(content)` 为两种 `TextContent` 创建默认不换行的节点。需要换行并按末端对齐时用 `Ui.text(content, true, TextHorizontalAlign.END)`。
- `TextNode` 和 `HostTextNode` 的文字缩放系数为正且有限的 `float`，例如 `node.scale(1.25f)`，同时影响布局和字形大小。
- 用 `Ui.inlineText(content)` 创建语义文字，或用 `Ui.inlineText(state, formatter)` 绑定状态。`node.inlineContent()` 读取源元素树，`node.inlineContent(next)` 原地替换它。调用 `text(...)` 或 `richText(...)` 后，元素树被清除，读取时返回 `null`。

## 控件

### 单行输入框装饰

`prefix` 和 `suffix` 接受 `String` 或 `TextContent`，传入空字符串可移除文字。装饰固定在输入框的逻辑起始端和结束端，不随正文滚动，也不会被选中、复制或提交。

```java
Ui.textField(price).prefix("￥").suffix("/公斤").clearable(true);
```

`clearable(true)` 在正文和后缀之间预留清除按钮的位置。只有输入框可编辑且内容非空时按钮才显示，空格也算内容。点击清除会保留焦点，更新绑定值并触发 `onChange`，可用 Ctrl+Z 撤销。

只需图标时，用 `partPainter("prefix", painter)` 绘制，并用 `input::part(prefix) { width: 14px; height: 14px; }` 指定尺寸。需要独立按钮或带分隔线的附加文字时，将它们与输入框放在同一个 `Ui.row(...)` 中，参见[示例样式](../examples/shared/src/main/resources/guil-demo.gcss)中的 `.group`。

### 表单状态

`TextField`、`TextArea` 和 `NumberField` 可通过 `readOnly(true)` 或绑定 `ReadOnlyState<Boolean>` 设为只读。用户仍可选择和复制文本，应用也能更新内容。只读数字框还会忽略滚轮步进，并禁用两个步进按钮。可编辑控件匹配 `:read-write`，其余节点匹配 `:read-only`。

在文本编辑器上使用 `validator(text -> !text.isBlank())` 可校验当前文本及后续更改。`valid(boolean)` 或 `valid(state)` 可提供额外条件。两种条件同时设置时，必须全部通过。校验会保留输入的文本。未设置校验条件的编辑器、禁用的编辑器和只读编辑器均不匹配 `:valid` 或 `:invalid`。数字框与内部编辑器共享数值校验结果。

树行等只需要复选框、不需要标签的场景可用 `Ui.checkbox()` 或 `Ui.checkbox(checkedState)`。与 `Ui.checkbox("")` 不同，无标签复选框不占用文字行高和标签间距。之后仍可用 `label(...)` 添加标签。

`checkbox.indeterminate(true)` 显示横线，且不改变 `checked`。`:checked` 和 `:indeterminate` 可以同时匹配。用户激活复选框时会清除混合状态，更新绑定的 `State<Boolean>`，并切换选中状态。

切换选项时，标签页标题保留 `[role=tab]`，下拉选项保留 `[role=option]`，当前选中项带有 `[aria-selected="true"]`，键盘高亮的下拉选项带有 `[data-highlighted]`。用 `[aria-expanded="true"]` 可匹配已展开的下拉框、颜色输入框和折叠区。

### 区间滑块

用 `Ui.rangeSlider(min, max)` 选择一个区间。`.lower()` 和 `.upper()` 分别读取下限和上限，默认值为 `min` 和 `max`。

```java
var range = Ui.rangeSlider(0, 100).values(20, 70).step(1)
    .onChange((lo, hi) -> preview(lo, hi))
    .onCommit((lo, hi) -> save(lo, hi));
```

用 `.values(lower, upper)` 同时设置两端。两个值必须是有限数，且下限不能大于上限。滑块会将它们限制在取值范围内，并按设定的步长对齐，不会触发 `onChange` 或 `onCommit`。

要在滑块下方并排放置两个数字框，将两个端点分别绑定到不同的 `State<Double>`，让每个数字框与对应的端点共享状态：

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

绑定时，用两个状态的初值设置起始区间。挂载后，调用 `.values(80, 95)` 会一次更新两个状态。直接修改状态时，用 `runtime.batch(...)` 同时更新两端，避免新下限被旧上限截断。

- 点击轨道会移动最近的滑块柄。两端可以相等，但不能交叉。重叠时，向较小值拖动可移开下限柄，向较大值拖动可移开上限柄。
- 输入超出另一端的值时，滑块会把正在修改的端点限制在另一端，并写回对应状态。数字框保留输入中的草稿，方便继续键入（例如下限为 20 时输入上限 85）。按 Enter 显示校正后的值。
- 按 Tab 先聚焦下限，再聚焦上限。默认 `.step(0)` 允许连续拖动，方向键每次调整整个取值跨度的 5%。设置正步长后，拖动和按键都按该步长调整。RTL 布局下左右键方向反转。Home 和 End 分别移到该端点允许的最小值和最大值。
- 只有用户操作滑块使值实际改变时才触发 `onChange`。拖动有变化时，松开指针触发 `onCommit`；按键改变值时立即提交。取消拖动会保留实时变化，但不提交。

用 GCSS 将轨道设为深灰色细线，用绿色标出选中区间。两个白色圆柄可以分别设置 `:hover`、`:active` 和 `:focus-visible` 等状态样式：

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

### 单选框

共用同一个 `State<T>` 实例的单选框属于同一组，即使它们位于不同的容器中。每项使用互不相同的非空值。如需初始不选中任何项，可用 `scope.<String>state(null)`。

```java
Element appearance = scope -> {
    var mode = scope.state("system");
    return Ui.row(
        Ui.radio("跟随系统", "system", mode),
        Ui.radio("浅色", "light", mode),
        Ui.radio("深色", "dark", mode)
    ).style(s -> s.gap(12));
};
```

点击或按空格键、回车键选中，再次选择不会取消。用户切换选项时，只有新选中的单选框触发 `onChange`。用代码更新状态不会触发回调。无需标签时用 `Ui.radio(value, state)`。

每组只有一个 Tab 停靠点，优先聚焦已选项，否则聚焦第一个可用项。方向键在组内循环切换并选中，跳过禁用或隐藏的选项。RTL 布局下左右键方向相反。用 `radio::part(indicator)` 设置外环，用 `radio:checked::part(mark)` 设置圆点。用 GCSS 绘制圆形时，给两个部件都设上 `border-radius: 50%`。

### 开关

用 `Ui.toggleSwitch()` 创建开关。标签和 `State<Boolean>` 绑定均可省略。点击开关或在开关获得焦点时按空格键或回车键，会切换 `checked` 并触发 `onChange`。通过代码更新状态不会触发 `onChange`。可用 `disabled(true)` 禁止用户操作。

```java
var switchStyle = GcssStyleSheet.parse("""
    switch { gap: 6px; color: #142230; background: white; }
    switch::part(track) { background: #637382; color: white; border-radius: 8px; transition: background-color 160ms ease; }
    switch:checked::part(track) { background: #127454; }
    switch::part(thumb) { background: white; border-radius: 6px; }
    """);
Element audio = scope -> {
    var muted = scope.state(false);
    return Ui.toggleSwitch("静音", muted).styleSheet(switchStyle)
        .checkedLabel("开").uncheckedLabel("关")
        .thumbMotion(Motion.tween(java.time.Duration.ofMillis(160), Easing.EASE_IN_OUT))
        .partPainter("thumb", ctx -> {
            ctx.paintDefault();
            var b = ctx.bounds();
            ctx.canvas().fillRect(b.left() + 5, b.top() + 3, b.right() - 5, b.bottom() - 3, 0xFF142230);
        });
};
```

`checkedLabel` 和 `uncheckedLabel` 分别设置开、关时的滑轨文字，接受字符串或 `TextContent`，不影响外部标签。要让文字随状态更新，可传入 `ReadOnlyState<Integer>`，例如 `.uncheckedLabel(volume, v -> v + "%")`。若格式化函数返回 `TextContent`，则使用 `checkedLabelContent` 或 `uncheckedLabelContent`。滑轨的 `color` 默认沿用控件文字颜色，`RichText` 中单独指定的文本片段颜色优先。

滑轨默认至少为 28 × 16 px，宽度会自动适应较宽的标签。可在 `switch::part(track)` 上设置 `width` 和 `height` 固定尺寸。滑轨只显示当前状态的文字，位置在滑块目标位置的另一侧。滑块移动时，文字只在未被遮挡的区域内显示。滑块默认向内缩进 2 px。从右向左布局时，滑块和文字的位置左右镜像。

用 `.partPainter("track", p)` 在状态文字下方绘制滑轨，用 `.partPainter("thumb", p)` 绘制随滑块移动的图标。上例先调用 `ctx.paintDefault()` 保留滑块原有外观，再画图标。要为所有开关设置默认值，可在[主题](#绘制器)上注册 `partPainter("switch", "thumb", p)`。

滑块默认瞬时切换。设置 `thumbMotion` 后，初始值直接显示；后续切换时状态立即生效，滑块从当前位置滑向目标。`isAnimating()` 为真时，宿主需逐帧调用 `render`，`thumbBounds()` 会随动画更新。调用 `thumbMotion(null)` 可立即停在目标位置。滑轨颜色过渡由 GCSS 单独控制。

### 颜色控件

`Ui.colorPicker(color)` 内嵌在页面中，编辑时立即双向同步；`Ui.colorField(color)` 在弹窗里编辑草稿，确认后才写回。两者都接受 ARGB 格式的 `int` 或 `State<Integer>`。输入框沿用 GCSS 通道顺序，例如 `0x8032DFCF` 显示为 `#32DFCF80`。

```java
var color = scope.state(0x8032DFCF);
var preview = scope.state(color.get());
return Ui.row(
    Ui.colorField(color).presets(0xFF32DFCF, 0xFFFFB347)
        .onPreview(preview::set),
    Ui.colorSwatch(preview)
);
```

`onPreview` 接收草稿颜色。点击取消、按 Esc 或点击弹窗外部会恢复原色预览，不写入 `color`。保存操作应挂在 `onCommit` 上，只有确认了不同的颜色才会触发。若外部更新 `color`，新值会取代草稿。可用 `.labels("确定", "取消")` 自定义操作按钮的文字。

`ColorPicker` 和 `ColorField` 共用 `ColorEditor` 的配置。内嵌选择器即时更新，弹窗请在打开前配置。默认显示饱和度与明度色板（`showArea`）、色相条（`showHue`）、透明度编辑器（`alpha`）、HEX 输入框（`showHex`）和新旧颜色对比（`showPreview`）。隐藏透明度编辑器后，选择预设色也会保留原透明度。隐藏对比色块不影响 `onPreview` 回调。

精确输入颜色时使用 `#RRGGBB`，开启透明度编辑后也可输入 `#RRGGBBAA`。点击原色色块即可还原。内嵌选择器可用 `.original(argb)` 设置参照色，用 `.onChange(...)` 接收实时变化。

只允许从预设色中选择时，隐藏其他编辑项即可。打开弹窗后，键盘焦点会落在第一个预设色上：

```java
Ui.colorField(color)
    .showArea(false).showHue(false).alpha(false)
    .showPreview(false).showHex(false)
    .presets(0xFF32DFCF, 0xFFFFB347);
```

自定义布局时，用 `Ui.colorSwatch(...)` 在透明棋盘格上显示颜色，用 `Ui.colorArea(...)` 编辑饱和度和明度。拖动或按方向键即可调整，按住 Shift 加大步长。色板在灰色时保留色相，在黑色时还会保留饱和度。宿主可以覆盖 `PaintCanvas.fillGradientRect` 加速两层渐变。建议在主题里给 `color-field::part(popup)` 设置不透明背景，避免透出下方控件。

### 分段标签页

`tabs.tabCount()` 统计所有标签，包括滚动区域外的标签。`tabs.header(index)` 按声明顺序获取标题节点，索引从零开始；`tabs.selectedHeader()` 返回当前选中的标题节点。绘制器可直接读取节点的 `style()` 或 `visibleBounds()`。

`content` 是所有页面共用的容器，`page` 是每个页面各自的内容包装节点。标签页控件高度固定时，用 `tabs::part(content), tabs::part(page) { flex-grow: 1; }` 让页面填满剩余高度。

`indicatorMotion` 让标签页的选中指示条滑向新标签，默认瞬时切换。配合 GCSS 可把指示条做成分段控件的选中块：

```java
var segmented = GcssStyleSheet.parse("""
    tabs { width: 100%; }
    tabs::part(list) { background: #2c2c32; border-radius: 4px; padding: 3px; }
    tabs::part(tab) { flex-grow: 1; flex-basis: 0; justify-content: center; padding: 6px 12px; background: transparent; }
    tabs::part(indicator) { z-index: -1; height: 100%; border-radius: 3px; background: #6b6b73; }
    """);
Element chapters = scope -> Ui.column(
    Ui.tabs(new Tabs.Tab("第一章", Ui.text("1")), new Tabs.Tab("第二章", Ui.text("2")), new Tabs.Tab("第三章", Ui.text("3")))
        .indicatorMotion(Motion.tween(java.time.Duration.ofMillis(200), Easing.EASE_IN_OUT))
).styleSheet(segmented).style(s -> s.fillWidth());
```

- **层级：** 指示条默认画在标签文字上方。设置负的 `z-index` 后，它画在 `list` 背景之上、所有标签之下。标签自身的背景会盖住它，因此选中和悬停状态的标签也要保持透明。
- **等宽：** `flex-grow: 1; flex-basis: 0` 让标签平分宽度，父节点需有确定的宽度，例如上例的 `fillWidth()`。某个标签放不下时会占用所需宽度，其余标签平分剩余空间；总宽仍不够时显示滚动箭头。
- **动画：** 初始选中项直接显示。之后无论由用户还是代码切换，选中项和内容都立即更新，指示条从当前位置滑向目标。`isAnimating()` 为真时，宿主需逐帧调用 `render`。调用 `indicatorMotion(null)` 可立即停在目标位置。滑动期间，`tabs::part(tab)` 上的 `transform`、`opacity` 和 `visibility` 对指示条不生效，请改为设置在 `tabs` 或 `tabs::part(indicator)` 上。

`indicatorMotion` 也适用于普通标签页：用 `tabs::part(indicator) { height: 2px; background: #5b9bd5; }` 设置下划线，切换时下划线同样会滑动。

<a id="css-样式"></a>

## GCSS 样式

**GCSS（GUIL Cascading Style Sheets）** 是 `guil-ui` 的样式语言。它沿用 Web CSS 的选择器、声明和变量写法，但由 GUIL 解析并绘制。即使在 Web 示例中，浏览器也只负责画布所在的网页，画布里的控件由 GCSS 设置样式。

### GCSS 与 Web CSS 的区别

| 场景 | Web CSS | GCSS |
| --- | --- | --- |
| 匹配目标 | 选择器匹配 DOM 元素。 | 匹配已挂载的 `UiNode`。`button` 是控件的样式类型，`slider::part(thumb)` 指向滑块公开的部件，不需要 Shadow DOM。 |
| 作用域与默认外观 | `:root` 通常是 `<html>`，浏览器为表单控件提供默认样式。 | `:root` 匹配样式表的作用域根节点。局部样式表只作用于对应子树，GUIL 不自带控件皮肤。 |
| 选择器与状态 | 可用 `+`、`~`、`:first-child`、`:empty` 和 `:has()`。 | 支持后代、直接子节点 `>` 和相邻兄弟 `+`。支持 `:empty`、`:first-child`、`:last-child`、`:only-child`、`:nth-child()` 和 `:nth-last-child()`，不支持 `~`、`:*-of-type` 或 `:has()`。 |
| 布局与尺寸 | 浏览器按网页布局规则和 CSS 像素排版。 | `px` 是宿主逻辑像素。`guil-layout` 负责 Flex、Grid 和 Block 布局，不解析样式表；可用 `grid-template-areas` 定义区域，用 `grid-area` 按名称放置节点。 |
| 层叠与绘制 | 浏览器合并样式并加载 `@import`、`url()` 等资源。 | 不支持 `@import` 和 `url()`。用 `GcssStyleSheet.combine(...)` 合并样式表，贴图交给宿主绘制。Java 样式优先于普通规则，样式表中的 `!important` 可覆盖 Java 样式。 |
| 动效 | 支持 `transition` 和 `@keyframes` 动画。 | `transition` 和 `@keyframes` 只用于[支持的视觉属性](#gcss-支持范围)，不能改变宽高。 |

### 应用样式表

主题文件推荐使用 `.gcss` 扩展名。`GcssParser.parse(Path)` 按 UTF-8 读取文件，不限制扩展名。

样式表只需解析一次，再挂到子树根节点。将接入宿主示例中的 `settings` 换成 `form`，渲染时通过 `runtime.render(canvas, mouseX, mouseY)` 传入指针坐标即可看到悬停效果。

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
        Ui.textField(name).placeholder("姓名"),
        Ui.checkbox("明亮", bright),
        Ui.button("清空").addClass("primary").onClick(() -> name.set(""))
    ).styleType("panel").id("profile").bindClass("bright", bright)
        .style("padding: 8px;").styleSheet(sheet);
};
```

- **作用域：** 节点样式表可匹配该节点及其后代，不影响兄弟节点。`runtime.styleSheet(sheet)` 设置包含浮层的全局样式表，`runtime.styleSheet(null)` 将其移除。选择器从挂载时开始匹配，挂载后用 `node.style()` 读取计算得到的 `UiStyle`。
- **查询：** `runtime.styleSheet()` 读取全局样式表，`node.styleSheet()` 只读取直接挂在该节点上的样式表，未设置时均返回 `null`。`node.styleType()` 返回实际参与匹配的 GCSS 类型，`node.id()` 返回 ID 或 `null`。用 `node.hasClass(name)` 判断单个类名是否存在，或用 `node.classes()` 获取不可修改的类名快照。
- **选择器：** `panel > button` 只匹配直接子节点，`panel button` 也能匹配嵌在行内的按钮。内置类型包括 `row`、`column`、`button`、`checkbox`、`radio`、`input`（`TextField`）和 `textarea`（`TextArea`）。`styleType("panel")` 替换列的选择器类型，不改变布局。用 `addClass`、`removeClass`、`toggleClass("bright", flag)` 或上例的状态绑定调整类名。[Markdown 块](markdown.zh-CN.md#主题)也有语义类型，如 `markdown h1`。
- **交互：** `:hover` 匹配指针命中的节点及其祖先。按下时用 `:active`，其他状态可用 `:focus`、`:focus-visible`、`:focus-within`、`:enabled`、`:disabled`、`:checked`。`input::placeholder` 仅设置空输入框的占位文字颜色，不影响已输入的文字。悬停时建议只改颜色，改变尺寸可能让指针离开目标。
- **变量：** 自定义属性（如 `--accent`）沿节点树继承。勾选“明亮”即可切换按钮背景，无需替换样式表。变量未定义或存在循环引用时，`var(--hint, #94a8bd)` 使用备用值；备用值也能嵌套，如 `var(--hint, var(--accent))`。变量之间的引用在定义处解析，再将结果传给后代。
- **层叠：** 每个属性独立决定取值。普通样式表规则依次比较 ID 数量、类与伪类数量、类型与伪元素数量，同等优先级下后声明的胜出。悬停规则只改背景，因此保留按钮高度和文字颜色。组件通过 `defaultStyle(s -> s.height(20))` 提供的默认值可被样式表覆盖。内联 GCSS（`style(String)`，只写声明）和 Java 样式（`style(s -> s.height(24))` 或 `style(UiStyle)`）优先于普通样式表声明。样式表中的 `button { height: 30px !important; }` 甚至能覆盖 Java 设置的高度。`inherit`、`initial`、`unset` 分别表示使用父节点值、初始值或按属性本身的继承规则取值。

### 组合样式表与修改变量

`GcssStyleSheet.combine(base, overrides)` 按传入顺序合并已编译的样式表，也可传入列表。层叠优先级相同时，靠后的声明胜出。用 `runtime.applyTheme(theme, GcssStyleSheet.combine(base, overrides))` 在下次布局前同时切换主题和全局样式表，保留已挂载的节点与绑定。

用 `panel.variables(v -> v.set("--accent", "#2266aa").set("--hint", null))` 批量修改内联变量，保留其他声明。传入 `null` 可移除内联覆盖。只有回调正常返回时更改才会生效。用 `panel.computedStyle().variable("--accent")` 读取解析后的值。

### 计算样式与类型化属性

`node.computedStyle()` 和 `part.computedStyle()` 返回不可变快照。用 `values()` 获取 `UiStyle`，查询来源时使用 `background-color` 等规范的长写属性名。

- `origin("color")` 返回当前节点上胜出的声明来源（`COMPONENT_DEFAULT`、`STYLESHEET`、`INLINE`、`JAVA` 或 `NONE`）。`specified("color")` 检查样式表、内联或 Java 声明，不计组件默认值。
- `source("color")` 表示取值方式（`SPECIFIED`、`INHERITED` 或 `INITIAL`）。例如，子节点内联声明 `color: inherit` 时，声明来源为 `INLINE`，取值方式为 `INHERITED`。
- `sameValues(other)` 比较属性值。`layoutDiffers(other)` 比较盒布局和已注册的布局属性。文本测量还取决于字体度量。

变量无需注册。扩展带类型的属性时，请在各解析器上注册同一个 `GcssProperty<T>` 实例。合并样式表时会拒绝冲突的定义。绘制器可用 `ctx.computedStyle().get(accent)` 读取当前节点或部件的类型化属性值，缺省时返回注册时必填的初始值。属性影响测量时选用 `LAYOUT`。

```java
var accent = GcssProperty.builder("accent-color", GcssParser::parseColor)
    .initial(0xff5185ff).inherited(true).affects(GcssProperty.Impact.PAINT).build();
var palette = new GcssParser().register(accent).parse("panel { accent-color: #72d5ff; }");
```

### 控件部件

所属控件的状态写在 `::part(name)` 之前，部件自身的状态写在其后。`slider:hover::part(thumb)` 在指针悬停于滑块任意位置时选中滑块柄，`slider::part(thumb):hover` 则仅在指针悬停于柄上时生效。

| 所属控件 | 部件名 |
| --- | --- |
| `button` | `label` |
| `checkbox` | `label`, `indicator`, `mark` |
| `radio` | `label`, `indicator`, `mark` |
| `switch` | `label`（可选）、`track`、`thumb` |
| `range-slider` | `track`, `fill`, `lower-thumb`, `upper-thumb` |
| `slider` / `progress` | `track`, `fill`；`slider` 另有 `thumb` |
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

用 `textarea::part(selection) { background-color: #ad5ad787; border-radius: 4px; }` 让跨行的纯色选区连成一片，内外拐角都会变圆。选中的换行符占一个空格宽，空行也能看见选区。渐变、边框、阴影、动效和自定义部件绘制器仍按区间绘制。自定义绘制器只接收文字区间。

`TextArea` 默认在文字溢出的方向启用滚动条，用户可点击轨道或拖动滑块。调用 `textArea.showScrollbar(false)` 可关闭两个方向的滚动条。自定义整个编辑器的绘制器会替换内置滚动条，而使用 `surfacePainter` 会保留滚动条。

`ScrollView` 和 `TextArea` 都可用 `scrollbar` 分别匹配两个方向的滚动条，部件状态相互独立。`scrollbarTrack(true)` 和 `scrollbarThumb(true)` 返回垂直滚动条的部件，传入 `false` 获取水平滚动条的部件。默认主题下滚动条为透明色，可设置轨道和滑块的背景色让滚动条可见：

```css
scrollbar::part(track) { background: #202830; }
scrollbar::part(thumb) { background: #637382; }
scrollbar[orientation="vertical"]::part(thumb):hover { background: #77ccff; }
```

用 `child.partOf(owner, "label")` 将真实子节点或浮层公开为 `owner` 的部件，通过 `child.style()` 读取样式。此操作不会改变布局父节点。

对于 `owner` 直接绘制的虚拟部件：

- `owner.registerParts("track", "fill")` 按名称批量注册，重复名称只注册一次，返回 `owner` 以便链式调用。
- `owner.createPart("thumb")` 每次都创建独立实例。同名部件有多个实例时，请分别保存返回的 `StylePart`。
- `owner.partHandle("thumb")` 返回该名称下第一个已注册实例的句柄，名称未知时抛出异常。
- `owner.partStyle("thumb")` 直接读取样式，不创建句柄。名称未知或未设置样式时返回 `UiStyle.DEFAULT`。

直接绘制的部件不独立参与布局。`thumb.resolveBounds(area, 8, 12)` 根据 GCSS 尺寸和传入的自然尺寸将部件居中放在 `area` 内。用 `thumb.bounds(this::thumbBounds)` 自动检测悬停，让绘制和命中检测共用同一套边界计算。非矩形区域可用 `thumb.hitTest((x, y) -> ...)`，坐标系与所属控件的输入回调一致。仅在未启用自动命中检测时才能手动调用 `hovered(boolean)`。

用 `thumb.focused()` 判断部件是否获得焦点，用 `thumb.focusVisible()` 判断是否绘制焦点环。两者读取的都是该部件实例的状态，而非所属控件的状态。

在所属节点的绘制器中，用 `ctx.paintGcssBox(thumb, bounds)` 绘制已注册的虚拟部件，包括其绘制器和当前动画帧。每个实例都有独立的时间线。`transform-origin` 默认为 `bounds` 的中心，百分比按部件自身的宽高计算，而不是所属控件的宽高。

<a id="css-支持范围"></a>

### GCSS 支持范围

GCSS 只实现部分 Web CSS 语法，也有自己的属性（如 `focus-outline-color`）和应用注册的 `GcssProperty<T>`。两者的样式表不能直接互换。移植主题时，用 `new GcssParser().strict(true).parse(gcssText)` 检查语法，不要只看浏览器预览。

- **匹配：** 支持 `*`、类型、ID、类、选择器列表、后代、直接子节点（`>`）和相邻兄弟（`+`）。`A + B` 只匹配与 `A` 具有相同父节点且紧跟在 `A` 后面的 `B`。`:root` 匹配样式表作用域的根节点。`:is()` 和 `:not()` 取参数中最高的优先级，`:where()` 不增加优先级。与 `input::placeholder` 不同，`input:placeholder-shown` 选中的是输入框本身。
- **属性：** `node.attribute("data-kind", "save")` 可匹配 `[data-kind]`（存在）或 `[data-kind="save"]`（精确匹配），传入 `null` 移除属性。`^=`、`$=` 和 `*=` 分别匹配前缀、后缀和子串，`[tags~=rare]` 匹配空白分隔的完整单词，`[lang|=zh]` 匹配 `zh` 或以 `zh-` 开头的值。属性值默认区分大小写（`s`），`[data-kind=SAVE i]` 只忽略 ASCII 字母的大小写。
- **结构：** `:empty` 匹配没有子节点的节点。`:first-child`、`:last-child` 和 `:only-child` 分别匹配首个、末个和唯一的子节点。`:nth-child()` 从头计数，`:nth-last-child()` 从尾计数，均从 1 开始，支持整数、`odd`、`even` 和 `An+B` 公式。例如 `:nth-last-child(-n + 2)` 匹配最后两个子节点。
- **布局：** Flex、Grid 和 Block 使用 [GUIL 布局引擎](layout.zh-CN.md)。可用 `flex: 1 1 0%`、`flex-flow: row wrap`、`place-items: center`、`repeat(2, minmax(0px, 1fr))`，以及水平 LTR/RTL 布局下的逻辑尺寸与边距（如 `inline-size`、`padding-inline-start`）。长度可按属性使用 `px`、`%`、`em`、`rem`、`ch`、`vw`、`vh`、`vmin`、`vmax`、`calc()`、`min()`、`max()` 和 `clamp()`。`@media` 按逻辑像素判断视口宽高，支持 `min-` 和 `max-`；按容器尺寸切换布局请用[响应式构建器](#响应式布局)。
- **命名网格区域：** 每个带引号的字符串代表一行，各行格数须相同。`.` 表示空格，同名格子必须组成矩形，名称区分大小写。可在 `@media` 中重新声明模板。`grid-template-areas: none` 清除模板；要让子项恢复自动放置，另设 `grid-area: auto`。
- **绘制：** 支持命名颜色、`transparent`、十六进制、`rgb()` 和 `hsl()`。GCSS 透明度在末尾，`#33669980` 对应 Java 的 `0x80336699`。可用 `background` 设置纯色或 `linear-gradient(...)`，并设置各边边框、`border-radius`、`outline` 和 `box-shadow`。实际字体和字形绘制取决于宿主。
- **文本：** 分别设置 `font-family`、`font-style`、`font-weight`、`font-size` 和 `line-height`，不使用 `font` 简写。用长度或百分比替代字号关键字，例如将 `medium` 改为 `16px`、`larger` 改为 `1.2em`。文本对齐可用 `text-align: start`、`end`、`left`、`right` 或 `center`。旧式块布局对齐请用 Java 的 `TextAlign.LEGACY_*`，不使用 `-webkit-*` 值。用 `letter-spacing`、`white-space`、`overflow-wrap`、`text-overflow` 和 `text-transform` 控制字距、换行和显示。
- **文字效果：** 用 `text-decoration: none` 关闭装饰，或组合使用 `underline`、`overline` 和 `line-through`。`text-decoration-style` 支持 `solid`（默认）、`double`、`dotted`、`dashed` 和 `wavy`。可分别设置 `text-decoration-line`、`text-decoration-color` 和 `text-decoration-thickness`，或简写为 `text-decoration: underline wavy 1px #fc0`。用 `text-shadow: none` 关闭阴影，或指定一组偏移量和可选颜色，例如 `text-shadow: 1px 1px #0008`。模糊半径即使为零也要省略。
- **交互：** `visibility: hidden` 保留布局空间；`pointer-events: none` 允许指针事件穿透。`cursor` 向宿主请求指针形状，`z-index` 控制兄弟节点的绘制和命中顺序，在 `tabs::part(indicator)` 上设为负值可让指示条画在标签下方。
- **动效：** `transition` 和 `@keyframes` 支持 `opacity`、`background-color`、`translate`、等比 `scale` 及受支持的 `transform` 组合，不支持布局属性或旋转。阶跃函数可用 `steps(4, start)` 或 `steps(4, end)`（默认）。`jump-start` 和 `jump-end` 是对应的别名。`jump-both` 在起点和终点都跳变，`jump-none` 只在区间内部跳变，且步数至少为 2。用 `animation` 或其子属性播放关键帧。例如，让忙碌的按钮反复淡入淡出：

```css
@keyframes pulse { from { opacity: 1; } to { opacity: 0.5; } }
button[data-busy] { animation: pulse 600ms ease-in-out infinite alternate; }
```

例如，窄视口下将侧栏移到正文下方：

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

要让一个控件的状态影响其他控件，在共同的父节点上调用 `bindClass("expanded", expanded)`，再用 `.expanded .details` 选中目标。虚拟列表中的位置只按已挂载的行计算。若要按完整列表中的位置设置样式，请根据数据设置类名。例如，创建、移动或复用行时调用 `row.toggleClass("first", index == 0)`。

遇到不支持的选择器（如 `:only-of-type`）时，解析器默认跳过整条规则，包括同一列表中的其他选择器。声明无效时则只跳过该声明，同一规则中的其他声明仍可生效。用 `new GcssParser().onDiagnostic(d -> System.err.println(d.line() + ":" + d.column() + " " + d.message())).parse(gcssText)` 收集诊断（行列号从 1 开始）。检查自己的样式表时，可用 `new GcssParser().strict(true).parse(gcssText)` 遇错即停。

## 应用主题

给 `inputTextColor`、`disabledTextColor`、`focusOutlineColor` 或 `placeholderColor` 传 `null` 可恢复跟随 `textColor`。`dropdownHighlightedTextColor(null)` 优先跟随控件背景，背景透明时才回退到 `textColor`。颜色值 `0` 表示显式透明。

用 `toBuilder()` 复制当前主题以保留宿主的其他绘制器：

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

- **作用域与尺寸：** `panel.theme(theme)` 为子树设置主题，`panel.theme(null)` 恢复继承（菜单、提示和锚定弹层自动跟随来源节点）。`UiMetrics` 集中管理布局与命中尺寸（`scrollbarThickness`、`dropdownMenuInset`、`dropdownArrow*`、`cycleIndicator*`、`tab*`、`treeIndent`）。为自动定宽的指示符添加或移除绘制器时，控件会调整预留空间。
- **输入框与进度条：** `surfacePainter("input", p)` 和 `surfacePainter("textarea", p)` 只替换表面，保留文字、选区和光标。主题的 `textFieldPainter` / `textAreaPainter` 则接管整个编辑器。`inputTextColor` 设置文字与光标颜色（传 `null` 跟随主题正文色）。`ProgressBar.fillColor()` 和 `NumberField.invalidBorderColor()` 返回显式覆盖色（`null` 表示继承/回退，`0` 表示透明）。
- **指示符与标签页：** 用 `partPainter("dropdown", "arrow", p)` 或 `partPainter("cycle-button", "indicator", p)` 绘制指示符。`IndicatorLayout.INLINE` 随标签居中，`END` 贴靠末尾边缘。`dropdownHighlightedTextColor` 设置键盘高亮项文字色。标签图标用 `new Tabs.Tab("Grid", page, iconPainter)`，溢出箭头用 `painter(Tabs.ArrowPainter.class, (ctx, left) -> ...)`。

### 绘制器

在 `UiTheme.builder()` 上为各绘制位置设置默认值，也可在单个节点上覆盖。`type` 和 `name` 是字符串，`p` 是 `CustomPainter`，传 `null` 清除该项覆盖。在 `UiTheme` 上读取时去掉最后一个参数，例如 `theme.partPainter("slider", "thumb")`。

| 绘制位置 | 主题构建器 | 节点 |
| --- | --- | --- |
| 背景和边框，保留内容 | `surfacePainter(type, p)` | `node.surfacePainter(p)` |
| 单个[控件部件](#控件部件) | `partPainter(type, name, p)` | `node.partPainter(name, p)` |
| 子节点绘制完毕后的装饰 | `overlayPainter(type, p)` | `node.overlayPainter(p)` |

部件名与 GCSS 一致。节点遇到未知部件名会抛出 `IllegalArgumentException`，自定义部件要先声明再设置绘制器。主题可以提前为尚未挂载的控件注册绘制器，因此只检查标识符语法。

表中三类主题绘制器按 `styleType()` 精确匹配，不按 Java 类匹配。按钮背景用 `surfacePainter("button", p)`，若设置了 `.styleType("save")`，则改用 `surfacePainter("save", p)`。用 `panelBackground(true)` 启用主题的 `surfacePainter("panel", p)`。

表面绘制器会保留控件的焦点轮廓。若贴图本身已体现焦点，可用 `style(s -> s.focusOutlineColor(0))` 或 GCSS `focus-outline-color: transparent` 隐藏轮廓。绘制范围裁剪到节点的可见边界，仅在节点自身有 GCSS 外阴影或轮廓时扩大到刚好容纳它们。

要绘制 `dropdown::part(trigger)`，在主题上注册 `partPainter("dropdown", "trigger", p)`，或在所属控件上调用 `dropdown.partPainter("trigger", p)`。`menu` 和 `arrow` 同理。通过 `partOf` 公开的真实节点只替换自身绘制，触发按钮的标签仍独立绘制。`slider::part(thumb)` 等虚拟部件也按所属控件类型和部件名匹配。

使用回调传入的 `PaintContext`，它没有公开构造器。`ctx.part()` 返回当前 `StylePart` 或 `null`。**替换**时直接绘制；**叠加**时先调用 `ctx.paintDefault()`。它只将当前槽位委托给下一层一次，顺序为实例 → 主题 → 内置绘制，跳过未设置的层。`ctx.paintGcssBox()` 则直接绘制 GCSS 盒。

控件的 `.painter(...)` 接管自身绘制，包括表面和虚拟部件，不接管子节点和覆盖层。`Ui.custom(painter)` 和 `CustomNode.painter(...)` 在表面之后绘制内容。滚动条仍用 `scrollbarPainter(p)`。

下拉选项、标签页和树的专用绘制器按接口类型注册，不按 `styleType()` 匹配。例如，用 `builder.painter(Dropdown.OptionPainter.class, p)` 注册选项绘制器，用 `theme.painter(Dropdown.OptionPainter.class)` 读取。其他可用的键有 `Tabs.TabPainter.class`、`Tabs.ArrowPainter.class`、`Tree.RowPainter.class`、`Tree.IndicatorPainter.class` 和 `Tree.LinePainter.class`。

**逐段显示纹理而不拉伸**

`ctx.bounds()` 是当前部件的矩形，`ctx.visibleBounds()` 是其中可见的部分。隐藏或尺寸为零的部件会跳过绘制。普通虚拟部件只受节点可见范围的硬裁剪。若要严格限制在部件可见区域内，用 `CustomPainter.clipped(...)` 包装绘制器。

进度条、单值滑块和[区间滑块](#区间滑块)的 `::part(fill)` 只覆盖填充段。以控件的 `trackBounds()` 为参照绘制纹理，数值变化时图案就不会伸缩。区间滑块默认填充两个柄中心之间的区域，可用 `lowerThumbBounds()` 和 `upperThumbBounds()` 获取两个柄的位置。下例用主题将填充替换为条纹，在覆盖层绘制浮雕框。实例先委托主题绘制，再在填充前沿叠加火星，不受纹理的严格裁剪限制：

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

绘制带外圈的**状态点**时，圆心和半径使用局部逻辑坐标，颜色使用 ARGB。`fillRing` 先传内半径，再传外半径，不会覆盖内圈以内的内容：

```java
node.overlayPainter(ctx -> {
    double cx = ctx.bounds().right() - 8;
    double cy = ctx.bounds().top() + 8;
    ctx.canvas().fillCircle(cx, cy, 3, 0xFF36B37E);
    ctx.canvas().fillRing(cx, cy, 5, 6, 0xFF36B37E);
});
```

绘制**圆角徽标**时，`strokeRoundedRect` 向边界内侧描边，传入与填充相同的边界和圆角半径即可：

```java
node.surfacePainter(ctx -> {
    var b = ctx.bounds();
    ctx.canvas().fillRoundedRect(b.left(), b.top(), b.right(), b.bottom(), 4, 0xFF24313A);
    ctx.canvas().strokeRoundedRect(b.left(), b.top(), b.right(), b.bottom(), 4, 1, 0xFF36B37E);
});
```

`PaintCanvas` 默认用 `fillRect` 绘制以上图形，宿主可覆写这些方法以启用抗锯齿或 GPU 绘制。四角为相同的圆形圆角时，GCSS 纯色背景以及颜色、宽度一致的实线边框和轮廓也会使用覆写后的圆角矩形方法。其他圆角仍用 `fillRect` 绘制。

宿主可覆写 `PaintCanvas.fillBoxShadow(clip, shadow)`，逐层加速 GCSS `box-shadow`。只在局部裁剪范围 `clip` 内绘制。外阴影必须挖空 `shadow.bounds()` 和 `shadow.radius()` 确定的原始圆角矩形，即使背景半透明也不能透出阴影。`shadow.inset()` 为真时，矩形已扣除边框，只在其内部绘制。偏移量只移动阴影，不移动遮罩。正的 `spread()` 会扩大外阴影或缩小内阴影的空心区域。

宿主不支持的阴影层可调用 `PaintCanvas.super.fillBoxShadow(clip, shadow)`。不等圆角、椭圆角、非对称边框形成的复杂内轮廓以及需要软件模拟透明度的情况仍由 CPU 绘制。

宿主可覆写 `PaintCanvas.fillLinearGradient(clip, gradient)`，加速矩形或四角半径相同的圆角矩形上的 GCSS `linear-gradient()` 背景层。`gradient.bounds()` 是裁剪前的完整局部矩形，只在 `clip` 内绘制，不能从裁剪处重新计算渐变。`start()` 是左上角像素中心的采样距离，向右或向下移动一个逻辑像素分别增加 `dx()` 或 `dy()`。`position(i)` 以逻辑像素为单位，`color(i)` 返回已解析 `currentColor` 的非预乘 ARGB。插值时使用预乘 Alpha，同一位置以最后一个色标为准。

对于宿主不支持的渐变层，可调用 `PaintCanvas.super.fillLinearGradient(clip, gradient)`。不等圆角、椭圆角以及需要软件模拟透明度时，GUIL 直接回退到矩形绘制。颜色选择器的双色渐变独立使用 `fillGradientRect`。

宿主可覆写 `PaintCanvas.fillCheckerboard(bounds, tileSize, baseArgb, tileArgb)`，加速色板和透明度滑轨的棋盘格背景。先铺底色，再从 `bounds` 左上角开始交替叠画方格，裁剪时不改变起点。方格半透明时，应与底色混合，而非替换底色。默认实现使用 `fillRect`。

## 从右向左布局

通过 `direction(Direction.RTL)` 或 GCSS `direction: rtl` 设置整个界面或局部子树：

```java
import dev.aika.guil.Direction;
import dev.aika.guil.ui.Ui;

var settings = Ui.column(
    Ui.checkbox("השתק"),
    Ui.text("v2.1").style(s -> s.direction(Direction.LTR))
).style(s -> s.direction(Direction.RTL).fillWidth());
```

- **默认值与继承：** 根节点的 `Direction.INHERIT` 使用 `UiHost.defaultDirection()`（默认 `LTR`）；切换语言后调用 `runtime.invalidateDirection()`（若字体或缩放一并变化，同时调用 `invalidateTextMetrics()`）。子节点与锚定弹层默认继承方向（锚定弹层对齐起始边；`moveTo(x, y)` 仍以视口左上角为原点）。自定义绘制可通过 `ctx.node().direction()` 或 `ctx.node().isRtl()` 查询方向。
- **对齐与滚动：** `TextHorizontalAlign.START` 在 RTL 下靠右、`END` 靠左，而 `LEFT` / `RIGHT` 始终保持物理左右对齐。`ScrollView.scrollX()` 表示距右侧起始边的距离，`0` 显示最右侧内容。
- **宿主文本：** 字符串按逻辑顺序传入，宿主负责片段内的塑形与双向排版；`HostText.paint` 收到的是物理对齐（`START` 表示左侧）。
- **混排文本编辑：** `TextField` 和 `TextArea` 默认按每个硬换行行决定单一方向。若宿主绘制会重排字形，可在 `TextMeasurer.layoutLine(text, direction)` 返回稳定的 `TextLineLayout`（行内 UTF-16 索引与距物理左边缘坐标；返回 `null` 回退默认算法）。返回 `VisualTextLineLayout`（含空行）可进一步支持光标亲和性（`hitTest`、`caretX(TextCaret)`、`editor.caret()`）、按视觉方向左右移动（`moveLeft` / `moveRight`；`Home`/`End`/`Ctrl+方向键` 保持逻辑导航）与多段选区（`selectionRanges` 按从左到右排列）。塑形规则变化时调用 `runtime.invalidateTextMetrics()`。宿主参考实现见 [Java2dText](../examples/java2d/src/main/java/dev/aika/guil/examples/java2d/Java2dText.java) 与 [MinecraftTextLine](../examples/minecraft-fabric/src/main/java/dev/aika/guil/minecraft/fabric/MinecraftTextLine.java)。

## 弹窗与浮层

在输入回调中打开模态窗；按 Esc、点击遮罩或调用 `dialog.close()` 均可关闭：

```java
var close = Ui.button("OK");
var panel = Ui.column(Ui.text("Saved"), close)
    .style(s -> s.padding(8).gap(4).backgroundColor(0xFF202830).textColor(0xFFFFFFFF));
var dialog = runtime.showModal(panel, 24, 16)
    .backdrop(0x80000000).dismissOnBackdropClick(true);
close.onClick(dialog::close);
```

可复用的 `AnimatedOverlay` 用 `overlay.open(true)` / `overlay.open(false)` 切换显隐（退场动画开始时 `isOpen()` 即变为 `false`）。

## 输入与指针

在宿主按键回调中，当 GUIL 消费按键、存在模态层或文本编辑器聚焦时返回 `true` 拦截宿主快捷键：

```java
boolean handleKey(UiRuntime runtime, UiKey key, int keyCode, int scanCode,
                  int modifiers, boolean pressed, boolean repeat) {
    var event = new UiKeyEvent(key, keyCode, scanCode, modifiers, pressed && repeat);
    return (pressed ? runtime.keyDown(event) : runtime.keyUp(event))
        || runtime.capturesKeyboard()
        || runtime.capturesTextInput();
}
```

- **指针捕获丢失：** 宿主取消手势时调用 `runtime.cancelPointerCapture()`，保留键盘焦点并结束手势，不触发提交。正常松开时，即使指针已移出控件，也应将实际坐标传给 `mouseUp`。
- **按键与字符：** `keyDown` 和 `keyUp` 接受 `UiKeyEvent`，也可传入 `UiKey` 和可选的 `KeyModifiers` 位掩码。标准键用 `UiKey` 表示（如 `Q`、`DIGIT_5`、`F8`、`KP_ENTER`、`RIGHT_SHIFT`），未映射的按键传入 `UiKey.UNKNOWN` 并保留宿主键码和扫描码（缺失用 `UiKeyEvent.NO_CODE`，不区分长按重复时传 `false`；`keyUp` 不接受 `repeat() == true`）。自定义控件通过 `CustomInputHandler.onKeyDown(UiNode, UiKeyEvent)` 和 `onKeyUp(UiNode, UiKeyEvent)` 处理按键，其中 `onKeyUp` 投递给当前焦点且不会重复触发 Tab 导航或 Esc 关闭。Unicode 码点交给 `charTyped(int)`，自定义编辑器可覆写 `CustomInputHandler.capturesTextInput(UiNode)`。
- **Tab 导航：** 运行时优先处理 Tab 和 Shift+Tab。嵌入其他界面时，可让 `UiHost.wrapTabFocus()` 返回 `false`，并对未消费的 `UiKey.TAB` 按下跳过 `capturesTextInput()` 兜底，让焦点在到达边界时（即使当前聚焦的是文本框）能交回宿主。模态层内始终循环切换。
- **撤销与重做：** 为 `TextField` 和 `TextArea` 映射 `UiKey.Z` 和 `UiKey.Y`。Ctrl+Z 撤销一次编辑并恢复选区，Ctrl+Y 或 Ctrl+Shift+Z 重做。macOS 上将 Command 映射为 `META`。每个编辑器保留最近 100 次编辑，新编辑会清除重做记录。外部替换文本、改绑其他状态或卸载控件会清空历史。调低 `maxLength` 时，只要当前文本未被截断，就保留历史；撤销或重做会在超长编辑前停止。
- **数字框：** 输入区聚焦时，还可撤销回车格式化、按钮和滚轮步进，同时恢复草稿及当时已提交的数值。
- **指针形状：** 将 `runtime.cursorAt(mouseX, mouseY)` 映射为系统指针（见 [DemoPanel](../examples/java2d/src/main/java/dev/aika/guil/examples/java2d/DemoPanel.java)）。单节点覆盖用 `node.cursor(CursorShape.GRAB).dragCursor(CursorShape.GRABBING)`，按坐标动态返回用 `node.cursorResolver((x, y) -> ...)`（返回或传入 `null` 回退/清除）。
- **文字命中：** `runIndexAt(x, y)` 接收布局坐标，返回与 `onRunClick` 一致的源 run 下标，未命中时返回 `-1`。行内文字对应 `InlineContent.runs()`，普通富文本对应 `RichText.spans()`。
- **焦点框：** 绘制键盘焦点框看 `ctx.focusVisible()`，编辑态看 `ctx.focused()`。Tab/方向键导航与 `runtime.focus(node, true)` 显示焦点框，鼠标聚焦与 `runtime.focus(node)` 默认隐藏。

## 动态挂载子树

`mount` 挂载带独立状态作用域的 `Element` 并返回实际子节点：

```java
var parent = runtime.root();
var extra = parent.mount(settings);
var remove = Ui.button("Remove").onClick(() -> parent.remove(extra));
extra.add(remove);
```

- 在测量和绘制之外对已挂载容器调用 `mount`。移除子树或关闭运行时会自动释放绑定、停止动画并触发 `scope.onDispose`。
- `parent.replaceChildren(...)` 替换子节点列表并保持保留项挂载；`runtime.isMounted(node)` 检查节点归属。
- `scope.animated(initialValue, motion)` 创建随子树释放的动画，用 `animateTo(target)` 或 `snapTo(target)` 驱动（动画类型均位于 `dev.aika.guil.ui`）。

## 动效偏好

`UiHost.motionPreference()` 默认为 `MotionPreference.FULL`。宿主设置变化时，调用 `runtime.invalidateMotionPreference()`。也可以只为一个运行时及其浮层指定偏好，无需重新挂载：

```java
runtime.motionPreference(MotionPreference.REDUCED);
// 稍后恢复跟随宿主的当前设置。
runtime.motionPreference(null);
```

- `FULL` 按原配置播放动画。`REDUCED` 保留有限的透明度和背景色补间，包括弹窗淡入淡出；变换和控件指示器直接到位，停用弹簧动画和重复播放的 GCSS 动画。
- `OFF` 连淡入淡出也跳过，聚焦时光标常亮。静态变换和工具提示延迟仍然生效。
- 后两档下，`AnimatedDouble.animateTo` 和 `play` 只在下一次 `render` 发布目标值或末帧值。需要立即更新时用 `snapTo`。自绘动效或循环播放时，先读 `runtime.motionPreference()` 或 `node.motionPreference()`，再决定是否继续驱动动画。

GCSS 的 `@media (prefers-reduced-motion: reduce)` 匹配 `REDUCED` 和 `OFF`，`no-preference` 匹配 `FULL`。媒体查询可以提供替代样式，但不能重新开启被禁用的动效：

```css
@media (prefers-reduced-motion: reduce) {
    button { transition: none; }
}
```

## 缩放原点

缩放节点时固定底边中心不动：

```java
var marker = Ui.column(Ui.text("20 / 20"))
    .transformOrigin(0.5, 1)
    .visual(v -> v.scale(0.75));
```

`transformOrigin(x, y)` 取值 `[0, 1]`（以布局盒左上角为原点，默认 `(0.5, 0.5)`），不触发布局重算、先于平移生效，需要 `PaintCanvas.supportsTransforms()` 返回 `true`。

### 组合视觉绑定

用经过的秒数驱动同一节点上的波浪、震动和弹跳。点击按钮只解除震动：

```java
UiNode effects(ReadOnlyState<Double> seconds) {
    var marker = Ui.column(Ui.text("20 / 20"))
        .transformOrigin(0.5, 1)
        .bindVisual("wave", seconds, (t, v) -> v.translateY(4 * Math.sin(3 * t)))
        .bindVisual("shake", seconds, (t, v) -> v.translateX(2 * Math.sin(60 * t)))
        .bindVisual("bounce", seconds, (t, v) -> v.scale(1 + 0.1 * Math.abs(Math.sin(6 * t))));
    return Ui.column(marker, Ui.button("停止震动").onClick(() -> marker.unbindVisual("shake")));
}
```

- 通道名不能为 `null`、空串或纯空白，按原名精确匹配。解绑不存在的通道没有影响。绑定随节点释放；挂载后，状态变化在下一次渲染时生效。
- `bindVisual(state, updater)` 仍只替换默认通道。所有通道（包括默认通道）按首次注册顺序合成。同名重绑保留原位置，解绑后再添加则排到末尾。
- 平移量相加，缩放系数和不透明度分别相乘，背景色以最后指定它的通道为准。同一节点的通道共用一个 `transformOrigin`，不逐层叠加变换矩阵。需要不同缩放原点时请嵌套节点。

## 子树渲染

在 `PaintCanvas` 中覆写 `interceptsSubtree` 和 `paintSubtree` 包装指定节点的绘制（GUIL 会跳过场景根和弹层根）：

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

同步调用一次 `paint.run()` 并在 `finally` 中恢复宿主状态（兼顾[嵌套调用](../guil-ui/src/test/java/dev/aika/guil/ui/SubtreePaintingTest.java)）。宿主特效不影响布局与命中测试。
