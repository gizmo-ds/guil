# Gizmo's UI Library · UI 运行时

[返回首页](../README.zh-CN.md) · [English](ui.md) | 简体中文 · [布局](layout.zh-CN.md) · [Minecraft](minecraft.zh-CN.md)

[列表](#输入时筛选列表) · [CSS](#复用-css-样式) · [弹窗](#显示模态窗口) · [输入](#转发快捷键) · [主题](#应用主题) · [挂载](#动态挂载子树) · [缩放](#固定缩放原点) · [绘制](#子树渲染)

## 接入宿主

> 本指南的示例使用当前开发版。使用已发布版本时，请查看对应 Git 标签下的指南。

将 `guil-ui` 和 `guil-layout` 加入类路径，运行 `Settings.java`。第一帧输出 `Volume: 50`，模拟点击勾选静音，下一帧输出 `Muted`。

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

宿主只需实现五参数 `drawText`。调用 `canvas.drawText("OK", x, y, color)` 或 `canvas.drawSpan(span, x, y, color)` 时默认不绘制阴影。需要阴影时，在末尾加上 `true`。

控制台示例省略了填色和裁剪。窗口应用需要在 [PaintCanvas](../guil-ui/src/main/java/dev/aika/guil/ui/PaintCanvas.java) 中维护裁剪栈。[UiHost](../guil-ui/src/main/java/dev/aika/guil/ui/UiHost.java) 测量文本时使用与绘制相同的字体和缩放比例。Java2D 实现见 [DemoPanel](../examples/java2d/src/main/java/dev/aika/guil/examples/java2d/DemoPanel.java)。

在 UI 线程复用同一个 `UiRuntime`。窗口大小变化时调用 `runtime.resize(width, height)`，需要同时移动原点时用 `runtime.viewport(x, y, width, height)`。每帧调用 `runtime.render(canvas, mouseX, mouseY)`，界面移除时调用 `runtime.close()`。输入和绘制使用同一套逻辑坐标。

## 复用带样式的标签

按钮、复选框、折叠标题和标签页都接受字符串或 `TextContent`，后者可以是 `RichText` 或宿主提供的 `HostText`。每个控件都有独立的标签节点。

```java
var title = RichText.of(TextSpan.colored("音频", 0xff55ccff));
var panel = Ui.collapsible(title, Ui.checkbox("静音"));
var tabs = Ui.tabs(new Tabs.Tab(title, panel));
```

用 `label(state, formatter)` 绑定字符串，用 `labelContent(state, formatter)` 绑定富文本或宿主文本。重新绑定只影响对应的标签。标签页的首个参数为页码，从零开始，例如 `tabs.label(0, "声音")`。

用 `Ui.dropdownContent(options, formatter)` 或 `Ui.cycleButtonContent(options, formatter)` 创建带 `TextContent` 选项的控件。每个选项只格式化一次。可按索引更新或绑定，例如 `dropdown.label(0, "自动")` 或 `dropdown.labelContent(0, title, t -> t)`。重载字体后调用 `runtime.invalidateTextMetrics()`，已打开的菜单也会调整尺寸。

## 输入时筛选列表

将上例传入运行时的 `settings` 换成 `search`。输入变化时，`scope.derived` 自动更新结果。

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

列表很长时，把 `Ui.scroll` 那一行换成自带滚动的 `Ui.virtualList`。每行需要稳定且唯一的键。这里用不重复的名称作键，行高为 16 像素。

```java
Ui.virtualList(matches, 16, name -> name, Ui::text,
    (name, row) -> ((TextNode) row).text(name)).style(s -> s.height(60)),
```

## 复用 CSS 样式

样式表只需解析一次。为每个节点调用 `styleFor`，显式选择样式。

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

## 显示模态窗口

把这段代码放在点击回调里。点击按钮、按 Esc 或点击面板外部都能关闭弹窗。

```java
var close = Ui.button("OK");
var panel = Ui.column(Ui.text("Saved"), close)
    .style(s -> s.padding(8).gap(4).backgroundColor(0xFF202830));
var dialog = runtime.showModal(panel, 24, 16)
    .backdrop(0x80000000).dismissOnBackdropClick(true);
close.onClick(dialog::close);
```

对于可复用的 `AnimatedOverlay`，调用 `overlay.open(true)` 显示，调用 `overlay.open(false)` 关闭。退场动画一开始，`overlay.isOpen()` 就会返回 `false`。

## 转发快捷键

在宿主的按键回调中，若 GUIL 已处理按键、存在模态层或焦点在文本编辑器上，返回 `true` 拦截宿主快捷键。

```java
boolean handleKey(UiRuntime runtime, UiKey key, int modifiers) {
    return runtime.keyDown(key, modifiers)
        || runtime.capturesKeyboard()
        || runtime.capturesTextInput();
}
```

无修饰键时调用 `runtime.keyDown(key)`。只需判断 Shift 时，可用 `runtime.keyDown(key, shift)` 传入布尔值。多个修饰键用 `|` 组合，例如 `KeyModifiers.CONTROL | KeyModifiers.SHIFT`。

将每个 Unicode 码点以 `int` 传给 `runtime.charTyped(codePoint)`。`TextField` 和 `TextArea` 自动声明文本捕获。可聚焦的自定义编辑器可覆写 `CustomInputHandler.capturesTextInput(UiNode)`，在编辑时返回 `true`。

在宿主中用 `runtime.cursorAt(mouseX, mouseY)` 查询 `CursorShape`，再映射为系统指针。查询遵循模态层和裁剪规则，忽略提示气泡。宿主可为 `DISABLED` 单独设置指针，遇到不支持的形状可回退到 `DEFAULT`。参见 [Java2D 示例](../examples/java2d/src/main/java/dev/aika/guil/examples/java2d/DemoPanel.java)。

在已有拖动处理的节点上设置 `node.cursor(CursorShape.GRAB).dragCursor(CursorShape.GRABBING)`。开始拖动后，即使指针移出节点，拖动形状也会保持到释放或取消。传 `null` 清除相应覆盖。设置形状本身不会注册点击或拖动处理。

绘制键盘焦点框时读取 `ctx.focusVisible()`，处理编辑状态时读取 `ctx.focused()`。Tab 导航和控件已处理的方向键会显示焦点提示。鼠标聚焦和 `runtime.focus(node)` 默认关闭提示，`runtime.focus(node, true)` 显式开启。

## 滚动到控件

将下面的 `form` 挂载到运行时，再在输入回调中调用 `runtime.focusAndReveal(name)`，即可滚动所有外层视图并聚焦输入框。
用方向键导航列表时，调用 `runtime.focusAndReveal(row, true)`，滚动后即可显示键盘焦点框。单参数调用会隐藏焦点框。

```java
var name = Ui.textField().placeholder("Name");
var form = Ui.scroll(Ui.textField().placeholder("Email"),
    Ui.textField().placeholder("Phone"), Ui.textField().placeholder("Address"), name)
    .style(s -> s.height(60));
```

`form.scrollIntoView(name)` 只滚动到 `form` 这一层，不请求焦点。目标在该视图内至少部分可见时返回 `true`。两种方法都按实际布局从内向外滚动，支持不同高度的行。`focusAndReveal` 只有在聚焦成功后才返回 `true`。它不会切换隐藏的标签页，也不会创建尚未挂载的虚拟列表行。

`runtime.isMounted(node)` 检查节点是否属于当前运行时。隐藏、禁用、被裁剪的节点和仍在退场的浮层内容也算已挂载。

## 应用主题

复制当前主题，保留宿主的其他绘制逻辑。下面自定义输入框背景、占满高度的滑块和复选框标记。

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

`UiMetrics` 保存布局、裁剪和命中检测参数。`metrics(m -> ...)` 只修改指定的参数，也可以用 `metrics(existingMetrics)` 共享已有配置。仅修改颜色或绘制器时，控件复用已有边界。

- `textFieldSurfacePainter` 保留占位文字、正文、选区和光标。整框绘制优先，先看 `TextField.painter`，再看 `textFieldPainter`。多行框的 `textAreaPainter` 本身只绘制背景和边框。
- 两个控件的矩形均未裁剪，与 `PaintContext.bounds()` 使用相同的变换前坐标。
- `inputTextColor` 设置 `TextField`、`TextArea` 和 `NumberField` 内嵌编辑器的文字与光标颜色。控件或祖先显式设置的文字颜色优先。传 `null` 恢复跟随主题正文色。禁用文字和占位符仍使用各自的颜色。
- `NumberField.invalidBorderColor` 优先于主题。传 `null` 恢复继承，传 `0` 使用透明色。
- `dropdownArrowPainter` 和 `cycleIndicatorPainter` 分别替换默认的 `▾` 和 `↻`。`ctx.node()` 是触发按钮，绘制范围限制在装饰区域。`UiMetrics` 上的 `dropdownArrowWidth` 和 `cycleIndicatorWidth` 默认 `-1`，按原符号及前导空格测量；`0` 隐藏装饰，正数指定宽度。自绘箭头时，移除原按钮背景绘制器里重复的箭头。
- 在触发按钮的背景绘制器中，用 `((IndicatorButton) ctx.node()).indicatorBounds()` 获取装饰槽边界，让焦点框避开装饰槽。返回的矩形与 `ctx.bounds()` 使用同一坐标系，隐藏装饰时为空。
- `UiMetrics` 上的 `dropdownMenuInset(1)` 在菜单四周各预留一个逻辑像素，供 `dropdownMenuPainter` 绘制边框。滚动时，选项和滚动条始终留在边框内。点击边框会保持菜单打开，不会选中选项。默认值为 `0`。
- `dropdownHighlightedTextColor` 设置键盘高亮项的文字颜色。高亮项与已选项可以不同。传 `null` 恢复跟随 `controlBackground`，传 `0` 设为透明。
- `UiMetrics` 上的 `dropdownArrowLayout` 和 `cycleIndicatorLayout` 默认使用 `IndicatorLayout.INLINE`，标签和装饰一起居中。选择 `END` 后，装饰槽贴靠内容区右侧并占满内容区高度，标签在剩余空间居中，过长时在装饰槽前裁剪。配合上面的主题，`dropdown.button().style(s -> s.size(120, 20).padding(3, 0))` 会得到 19 × 14 的装饰槽，起点相对按钮左上角为 (101, 3)。
- 用 `new Tabs.Tab("Grid", page, iconPainter)` 添加 `CustomPainter` 图标。`UiMetrics` 上 `tabIconSize` 默认 `12`、`tabIconGap` 默认 `4`（省略图标或将大小设为 `0` 时不占位），`tabGap` 默认 `2`，`tabPadding(垂直, 水平)` 默认 `(6, 10)`，`tabContentGap` 默认 `6`。更改全局或子树的主题尺寸会重新布局，保留选中项和页面状态。
- `UiMetrics` 上的 `tabArrowWidth` 设置 `Tabs` 两侧溢出按钮的宽度，默认 16 个逻辑像素，单侧最多占标签栏宽度的四分之一。`tabArrowPainter` 绘制整个按钮，`left` 为 `true` 表示左侧。滚动到边界或禁用控件时，`ctx.disabled()` 为 `true`。传 `null` 恢复默认绘制。
- `UiMetrics` 上的 `scrollbarThickness` 接受正整数，默认 4 个逻辑像素。两轴重叠处由后绘制的横向滚动条接收点击。隐藏滚动条用 `view.showScrollbar(false)`。
- `Ui.scrollHorizontal(child)` 默认将垂直滚轮输入转为横向滚动。调用 `.verticalWheelAsHorizontal(false)` 可将垂直滚轮交给外层页面处理，仍可通过横向输入或拖动滚动条左右滚动。
- `Ui.scrollHorizontal(child)` 可调用 `.reserveHorizontalScrollbar(true)`，仅在显示滚动条时按当前主题的轨道厚度在内容下方预留空间。启用后会覆盖视图样式中的固定 `scrollbarWidth`。
- `ProgressBar.fillColor()` 和 `NumberField.invalidBorderColor()` 返回显式设置的颜色，传入 `null` 可清除设置。在 `progressBarPainter` 中，仅当 `fillColor()` 返回 `null` 时回退到 `ctx.theme().accentColor()`。`0` 是显式透明色。
- `UiStyle` 的各项颜色都可以单独重置。`hoverBackgroundColor(null)` 仅清除悬停背景色，`noBackground()` 一次清除四种状态的背景色。
- 用 `Ui.custom(painter)` 创建自定义绘制节点，可通过 `CustomNode.painter(...)` 更新或清除绘制回调。
- 用 `panel.theme(theme)` 只修改当前子树，用 `panel.theme(null)` 恢复继承。菜单、提示和锚定弹层跟随来源节点的主题。

## 动态挂载子树

再添加一个拥有独立状态的设置面板。`mount` 返回实际的子节点，可直接移除。

```java
var parent = runtime.root();
var extra = parent.mount(settings);
var remove = Ui.button("Remove").onClick(() -> parent.remove(extra));
extra.add(remove);
```

在测量和绘制之外，对已挂载的容器调用 `mount`。移除子树或关闭运行时会释放绑定、停止动画并执行 `scope.onDispose` 回调。创建或首次绑定失败时，GUIL 会清理本次挂载的节点和作用域，保留回调中的其他修改。

用 `parent.replaceChildren(first, second)` 替换子节点列表。新列表中保留的节点会保持挂载。

调用 `scope.animated(initialValue, motion)` 创建随子树一起释放的 `AnimatedDouble`。用 `value.animateTo(target)` 启动动画，或用 `value.snapTo(target)` 立即跳到目标值。动画类型都从 `dev.aika.guil.ui` 导入。

## 固定缩放原点

缩放标记时，让底边中心保持不动。

```java
var marker = Ui.column(Ui.text("20 / 20"))
    .transformOrigin(0.5, 1)
    .visual(v -> v.scale(0.75));
```

`transformOrigin(x, y)` 从布局盒左上角起算，两个参数都在 `[0, 1]` 范围内，默认值为 `(0.5, 0.5)`。节点尺寸变化后，原点按新尺寸计算。平移在缩放后生效。切换原点不会触发重新布局，也不会随过渡动画插值。后端的 `PaintCanvas.supportsTransforms()` 需返回 `true`。

## 子树渲染

在 `PaintCanvas` 实现中加入这两个方法，记录根节点直接子树的绘制过程。GUIL 跳过场景根和弹层根，在检查透明度前询问每个子节点。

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

此时父节点的裁剪和变换已生效。同步调用一次 `paint.run()`，应用局部变换并绘制子树。在 `finally` 中恢复宿主状态，兼顾[嵌套调用](../guil-ui/src/test/java/dev/aika/guil/ui/SubtreePaintingTest.java)。宿主特效不影响布局和命中测试。
