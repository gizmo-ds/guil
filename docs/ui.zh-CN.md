# Gizmo's UI Library · UI 运行时

[返回首页](../README.zh-CN.md) · [English](ui.md) | 简体中文 · [布局](layout.zh-CN.md) · [Minecraft](minecraft.zh-CN.md)

[接入宿主](#接入宿主) · [列表与滚动](#列表与滚动) · [响应式布局](#响应式布局) · [富文本标签](#富文本标签) · [CSS](#css-样式) · [主题](#应用主题) · [RTL](#从右向左布局) · [弹窗](#弹窗与浮层) · [输入与指针](#输入与指针) · [挂载与动画](#动态挂载子树) · [缩放原点](#缩放原点) · [子树渲染](#子树渲染)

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

按钮、复选框、折叠标题和标签页均支持字符串或 `TextContent`（`RichText` / `HostText`）：

```java
var title = RichText.of(TextSpan.colored("音频", 0xff55ccff));
var panel = Ui.collapsible(title, Ui.checkbox("静音"));
var tabs = Ui.tabs(new Tabs.Tab(title, panel));
```

- 用 `label(state, fn)` 或 `labelContent(state, fn)` 原地更新/绑定标签（`Tabs` 首个参数为从零开始的页码，如 `tabs.label(0, "声音")`）。
- `Dropdown` / `CycleButton` 可用 `Ui.dropdownContent`、`Ui.cycleButtonContent` 或按索引更新（如 `dropdown.label(0, "自动")`）。字体重载后调用 `runtime.invalidateTextMetrics()`，已打开的菜单会同步调整尺寸。
- `TextField` 和 `TextArea` 的占位文字支持 `String` 或 `TextContent`，`placeholder()` 返回 `TextContent`。
- `Ui.text(content)` 为两种 `TextContent` 创建默认不换行的节点。需要换行并按末端对齐时用 `Ui.text(content, true, TextHorizontalAlign.END)`。

## CSS 样式

解析一次样式表，再按需通过 `styleFor` 应用到节点：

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

`UiStyle` 的单项颜色可通过传 `null` 清除（如 `hoverBackgroundColor(null)`），`noBackground()` 一次清除四种状态的背景色。

## 应用主题

用 `toBuilder()` 复制当前主题以保留宿主的其他绘制器：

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

- **作用域与尺寸：** `panel.theme(theme)` 为子树设置主题，`panel.theme(null)` 恢复继承（菜单、提示和锚定弹层自动跟随来源节点）。`UiMetrics` 集中管理布局与命中尺寸（`scrollbarThickness`、`dropdownMenuInset`、`dropdownArrow*`、`cycleIndicator*`、`tab*`），仅改颜色或绘制器时不触发布局重算。
- **输入框与进度条：** `textFieldSurfacePainter` 和 `textAreaSurfacePainter` 保留文字、选区与光标（控件自身的 `painter(...)` 以及主题的 `textFieldPainter` / `textAreaPainter` 为整框替换）。`inputTextColor` 设置输入框文字与光标颜色（传 `null` 跟随主题正文色）。`ProgressBar.fillColor()` 和 `NumberField.invalidBorderColor()` 返回显式覆盖色（`null` 表示继承/回退，`0` 表示透明）。
- **指示符与标签页：** `dropdownArrowPainter` 和 `cycleIndicatorPainter` 替换装饰槽绘制（`IndicatorLayout.INLINE` 随标签居中，`END` 贴靠末尾边缘；按钮表面绘制器可用 `((IndicatorButton) ctx.node()).indicatorBounds()` 避让装饰槽）。`dropdownHighlightedTextColor` 设置键盘高亮项文字色。标签图标用 `new Tabs.Tab("Grid", page, iconPainter)`，溢出箭头用 `tabArrowPainter((ctx, left) -> ...)`。
- **自定义节点：** `Ui.custom(painter)` 创建自绘节点，通过 `CustomNode.painter(...)` 更新或清除回调。

## 从右向左布局

通过 `direction(Direction.RTL)` 或 CSS `direction: rtl` 设置整个界面或局部子树：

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
    .style(s -> s.padding(8).gap(4).backgroundColor(0xFF202830));
var dialog = runtime.showModal(panel, 24, 16)
    .backdrop(0x80000000).dismissOnBackdropClick(true);
close.onClick(dialog::close);
```

可复用的 `AnimatedOverlay` 用 `overlay.open(true)` / `overlay.open(false)` 切换显隐（退场动画开始时 `isOpen()` 即变为 `false`）。

## 输入与指针

在宿主按键回调中，当 GUIL 消费按键、存在模态层或文本编辑器聚焦时返回 `true` 拦截宿主快捷键：

```java
boolean handleKey(UiRuntime runtime, UiKey key, int modifiers) {
    return runtime.keyDown(key, modifiers)
        || runtime.capturesKeyboard()
        || runtime.capturesTextInput();
}
```

- **按键与字符：** 使用 `keyDown(key)`、`keyDown(key, shift)` 或 `KeyModifiers` 位掩码（如 `CONTROL | SHIFT`），并将 Unicode 码点以 `int` 传给 `charTyped(int)`。可聚焦的自定义编辑器可覆写 `CustomInputHandler.capturesTextInput(UiNode)`。
- **指针形状：** 将 `runtime.cursorAt(mouseX, mouseY)` 映射为系统指针（见 [DemoPanel](../examples/java2d/src/main/java/dev/aika/guil/examples/java2d/DemoPanel.java)）。单节点覆盖用 `node.cursor(CursorShape.GRAB).dragCursor(CursorShape.GRABBING)`，按坐标动态返回用 `node.cursorResolver((x, y) -> ...)`（返回或传入 `null` 回退/清除）。`TextNode.spanIndexAt(x, y)` 可按坐标查询命中的 `RichText.spans()` 下标。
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

## 缩放原点

缩放节点时固定底边中心不动：

```java
var marker = Ui.column(Ui.text("20 / 20"))
    .transformOrigin(0.5, 1)
    .visual(v -> v.scale(0.75));
```

`transformOrigin(x, y)` 取值 `[0, 1]`（以布局盒左上角为原点，默认 `(0.5, 0.5)`），不触发布局重算、先于平移生效，需要 `PaintCanvas.supportsTransforms()` 返回 `true`。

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
