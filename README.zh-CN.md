# Gizmo's UI Library

[English](README.md) | 简体中文

**Gizmo's UI Library**（GUIL）是一个零依赖的 Java 17 UI 与布局库：

- **`guil-layout`** — 移植自 [Taffy](https://github.com/DioxusLabs/taffy) 的 Flexbox、CSS Grid 与 Block 布局引擎。
- **`guil-ui`** — 基于 `guil-layout` 构建的宿主无关保留式 UI 运行时，提供响应式状态、控件、主题与 CSS 样式支持。

## 安装

```kotlin
repositories {
    maven("https://maven.aika.dev/releases")
    mavenCentral()
}

dependencies {
    implementation("dev.aika:guil-ui:0.1.0") // 传递包含 guil-layout
    // 或仅单独使用布局引擎：
    // implementation("dev.aika:guil-layout:0.1.0")
}
```

## Java2D 示例

在桌面环境中使用 JDK 17 运行示例。它使用 Java2D 绘制 `guil-ui` 界面，并将 Swing 输入事件转发给 UI 运行时。

```bash
./gradlew :examples:java2d:run
```

## Web 示例

使用 JDK 17 构建示例，再通过 HTTP 提供生成的静态页面。TeaVM 将 GUIL 编译成 WebAssembly GC，示例使用 Canvas 2D 绘制界面和测量文本。

```bash
./gradlew :examples:web:assemble
python3 -m http.server 8000 --bind 127.0.0.1 --directory examples/web/build/site
```

点击 **Increment** 可填充网格，在输入框中输入文字后按 **Enter** 即可提交。使用输入法时，浏览器会将上屏文本转发给 GUIL 文本框。请用支持 WebAssembly GC 的浏览器打开 [127.0.0.1:8000](http://127.0.0.1:8000)。

控件下方展示 Flexbox 换行、Grid 跨列，以及带百分比宽度的 Block 流式布局。调整浏览器宽度即可观察 Flexbox 重新排布。

## Minecraft Fabric 示例

将 `JAVA_HOME` 指向 JDK 17，在桌面环境中运行 Minecraft 1.20.1 示例。

```bash
./gradlew :examples:minecraft-fabric:runClient
```

从标题画面打开 **GUIL Example**。**Flexbox**、**Grid** 和 **Block** 分别打开独立的画面，展示行换行、跨列和带百分比宽度的垂直流式布局。在 **Counter** 中点击 **Increment** 即可增加计数，也可以按 **Tab** 聚焦后用 **Enter** 或 **空格** 激活。按 **Esc** 返回示例菜单。

## UI 运行时（`guil-ui`）

```java
import dev.aika.guil.ui.Element;
import dev.aika.guil.ui.Ui;
import dev.aika.guil.ui.UiHost;
import dev.aika.guil.ui.UiRuntime;

Element counter = scope -> {
    var count = scope.state(0);
    return Ui.column(
        Ui.text(count, v -> "Count: " + v),
        Ui.button("Increment").onClick(() -> count.set(count.get() + 1))
    ).style(s -> s.padding(12).gap(8));
};

UiHost host = () -> text -> measureWithHostFont(text);
try (var runtime = new UiRuntime(counter, host, width, height)) {
    runtime.render(canvas, mouseX, mouseY);
}
```

- **宿主接入**：实现 `UiHost`（`TextMeasurer` 加可选的 `UiTheme`）与 `PaintCanvas`，绘制与指针坐标均使用视口逻辑像素。
- **输入与生命周期**：将事件转发至 `mouseDown`、`mouseUp`、`mouseMove`、`mouseDrag`、`mouseScroll`、`keyDown` 和 `charTyped`（事件被消费时返回 `true`）。视口尺寸变化时调用 `resize`，字体度量变化时调用 `invalidateTextMetrics`，宿主失焦时调用 `clearFocus`。`UiRuntime` 与 `State` 为单线程模型。
- **内置工厂方法**：`Ui.row`、`Ui.column`、`Ui.scroll` / `scrollHorizontal` / `scrollBoth`、`Ui.list`、`Ui.text` / `multilineText` / `richText`、`Ui.button`、`Ui.checkbox`、`Ui.slider`、`Ui.textField` 与 `Ui.custom`。

### 文本输入、浮层与列表

- 使用 `runtime.keyDown(key, modifiers)` 配合 `KeyModifiers` 转发修饰键标志，使用 `runtime.charTyped(codePoint)` 转发 Unicode 输入。实现 `UiHost.clipboardText()` 与 `clipboardText(String)` 可接入系统剪贴板；宿主保留默认实现时，GUIL 会提供运行时本地剪贴板。如需测量带样式文本的尺寸，请在实现 `PaintCanvas.drawSpan` 的同时重写 `TextMeasurer.measure(TextSpan)`。
- 使用 `node.tooltip(() -> Ui.text("Help"))` 可在光标附近显示延迟悬浮提示。`runtime.showOverlay(content, x, y)` 按视口坐标打开可交互浮层。`runtime.showModal(content, x, y)` 会阻断对下层的输入，默认在未处理的 Escape 按键时关闭；可通过 `dismissOnEscape(false)` 保持打开，或通过 `dismissOnBackdropClick(true)` 在外部主按键点击时关闭。需传入未挂载的独立节点，关闭返回的 `UiOverlay` 即可主动销毁浮层。`showTooltip` 用于显式打开不拦截输入的提示层。
- 自定义绘制器在 `PaintContext.visibleBounds()` 范围内绘制。对于可能绘制到该边界之外的绘制器，可使用 `CustomPainter.clipped(painter)` 让 GUIL 施加局部裁剪。
- 使用 `Ui.list(items, key, builder, updater)` 可在列表项顺序变化时复用节点。`Ui.virtualList(items, rowHeight, key, builder, updater)` 返回纵向滚动视图，仅挂载可视窗口内的固定高度行；请为其设置受限高度并使用唯一、稳定的 key。仅保存在行内的状态可能会在该行滑出窗口时被丢弃。

### 嵌入式面板与宿主渲染

- 使用 `runtime.setViewport(x, y, width, height)` 设置面板矩形区域。绘制、指针坐标与 `hitTest` 均使用宿主逻辑像素，浮层位置相对于视口计算。决定是否将指针按下事件转发给宿主时可使用 `capturesPointerAt`，以编程方式聚焦控件时使用 `focus(field)`。HUD 等无光标场景可直接调用 `render(canvas)`。
- 使用 `overlay.onClose(listener)` 可在任意关闭路径销毁浮层时同步应用状态；监听器执行时 `overlay.isClosed()` 已为 `true`。
- 重写 `PaintCanvas` 中感知阴影的方法以绘制文本阴影，重写 `unwrap(Class<T>)` 以暴露强类型的宿主绘制上下文。`UiTheme.textShadow` 设置默认值，`UiStyle.textShadow` 可覆盖该设置，绘制器每帧可读取统一的 `PaintContext.nanoTime()` 值。
- 使用 `Ui.hostText(...)` 将原生文本的测量与绘制委托给宿主。对于 GUIL 文本，可通过 `TextNode.align(...)` 设置逐行段落对齐。宿主字体变化时请调用 `invalidateTextMetrics()`。
- 使用 `Ui.grid` 进行网格自动排布，使用 `Ui.stack` 叠放子节点。`Ui.spacer()` 在 Flex 容器中自动延展；`Ui.spacer(size)` 与 `Ui.divider()` 分别提供固定间距与 1 像素分割线。按钮支持富文本或子节点。需要在拖拽结束或按键调节后才执行的操作可使用 `Slider.onCommit`。
- 将相关的状态更新包裹在 `runtime.batch(...)` 中，可将通知推迟至最外层批处理结束时派发。`scope.derived(source, mapper)` 返回用于单向绑定的 `ReadOnlyState`，控件的双向绑定使用可写的 `State`。独立布局节点可通过 `Node.userData(...)` 携带应用元数据。

### CSS 样式

```css
.health-bar {
    width: 80px;
    height: 6px;
    background-color: #333;
    fill-color: #8c4;
}

.health-bar.low {
    fill-color: #d44;
}
```

```java
import dev.aika.guil.ui.CssParser;
import dev.aika.guil.ui.Ui;
import java.nio.file.Path;

var parser = new CssParser().register("fill-color", CssParser::parseColor);
var sheet = parser.parse(Path.of("hud.css"));

var bar = Ui.custom(ctx -> {
    var b = ctx.bounds();
    int fill = ctx.node().style().property("fill-color", Integer.class);
    ctx.canvas().fillRect(b.left(), b.top(), b.left() + b.width() / 2, b.bottom(), fill);
}).style(sheet.styleFor(".health-bar.low"));
```

`CssStyleSheet.styleFor(target)` 按 CSS 优先级与声明顺序匹配复合选择器（`type`、`#id`、`.class`、`*`，不含组合器），仅修改已声明的属性。如需应用内联规则，可将 `parser.parseDeclarations("gap: 4px; color: #fff")` 传入 `.style(...)`。内置属性涵盖盒尺寸与间距、Flexbox、`grid-template-columns` / `grid-template-rows` 以及 ARGB 十六进制颜色（`#rgb`、`#rgba`、`#rrggbb`、`#rrggbbaa`、`transparent`）；长度值支持 `px`、`%`、`0` 与 `auto`。

## 独立布局引擎（`guil-layout`）

```java
import dev.aika.guil.AvailableSpace;
import dev.aika.guil.Node;
import dev.aika.guil.Track;

// Flexbox
var first = Node.leaf().size(100, 50);
var second = Node.leaf().size(100, 50);
var row = Node.row(first, second).gap(10);
row.computeLayout(800, 600); // second.layout().x() == 110

// CSS Grid
var sidebar = Node.leaf().height(40);
var content = Node.leaf().height(40);
var grid = Node.grid(sidebar, content)
    .columnTracks(Track.px(240), Track.fr(1))
    .gapX(12)
    .width(600);
grid.computeLayout(600, 400); // content.layout().x() == 252, width() == 348

// 自定义叶节点测量与失效标记
var label = Node.leaf(input -> measureText("Hello GUIL", input.resolvedWidthOr(Float.POSITIVE_INFINITY)));
var root = Node.column(label).width(120);
root.computeLayout(AvailableSpace.available(120), AvailableSpace.maxContent());

label.invalidateMeasure();
root.computeLayout(AvailableSpace.available(120), AvailableSpace.maxContent());
```

- `Node.row()`、`Node.flex()` 和 `Node.column()` 默认沿交叉轴拉伸尺寸为自动的子项。`Ui.row()` 和 `Ui.column()` 使用相同的默认值。要沿交叉轴居中，可显式设置 `alignItems(Align.CENTER)`。
- `computeLayout` 在根节点（`parent() == null`）上运行，并向整棵树提交不可变的 `Layout` 快照。
- `node.layout()` 返回相对于父节点的 border-box 几何信息；`node.absoluteBounds()` 返回相对于根节点的 `Rect` 边界。`Node` 树为单线程模型。

## 构建与测试

需要 JDK 17：

```bash
./gradlew check
```

## 发布到 Maven

两个仓库均通过 Gradle 属性 `aikaReleasesAuthHeaderName` 和 `aikaReleasesAuthHeaderValue` 配置 HTTP 请求头认证。

```bash
./gradlew publish                                  # 0.1.0-SNAPSHOT → /snapshots
./gradlew publish -PreleaseVersion=0.1.1-SNAPSHOT   # 0.1.1-SNAPSHOT → /snapshots
./gradlew publish -PreleaseVersion=0.1.1            # 0.1.1 → /releases
```

## 许可证

[MIT](LICENSE)
