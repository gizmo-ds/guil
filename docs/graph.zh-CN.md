# Gizmo's UI Library · 节点编辑器

[返回首页](../README.zh-CN.md) · [English](graph.md) | 简体中文 · [UI 运行时](ui.zh-CN.md)

在 Fabric 示例中打开 **GUIL Example → UI → Node Graph**。右键单击 **Above limit** 的蓝色输入端，选择 **Disconnect**，输入值将从连线提供的 75 切回本地值 10，指示器随之变为 `false`。比较逻辑全部写在 [GraphDemo.java](../examples/graph/src/main/java/dev/aika/guil/examples/GraphDemo.java) 中。

![数值 75 超过阈值 50，布尔输出连接到指示器](images/graph.svg)

## 创建并挂载

添加 `implementation("dev.aika.guil:guil-graph:<version>")`，会传递引入同版本的 `guil-ui` 和 `guil-layout`。下例的 `host` 见[接入宿主](ui.zh-CN.md#接入宿主)。关闭页面时调用 `runtime.close()`。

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

`title`、`input`、`output` 和 `Parameter` 的显示名称支持 `String` 或 [`TextContent`](ui.zh-CN.md#富文本标签)。`type.title()`、`port.label()` 和 `parameter.label()` 均返回 `TextContent`。菜单中可直接使用 `Ui.button(type.title())` 或 `Ui.text(type.title())` 保留原生绘制。

嵌入已有页面时，给外层容器明确的尺寸。例如在 `Ui.column` 中用 `GraphEditor.create(graph).mount(scope).style(s -> s.grow(1).flexBasis(0))` 占满剩余高度。每次挂载独立保存平移、缩放、层级和折叠状态。节点位置由图共享。

- 拖动空白区域平移，滚轮以指针为中心缩放。按下标题或端口置顶，拖标题移动。
- `GraphEditor.builder(graph).wheelZoom(0.5, 4, 1.1).build()` 将滚轮缩放范围设为 50%–400%，每正向滚动一个单位放大到原来的 1.1 倍。用 `.wheelZoom(canvas.wheelZoom())` 可复用已有画布的配置。普通和虚拟化视图均默认为 25%–300%、倍率 1.2。
- 折叠默认使用 `NodeType.CollapseMode.PORTS`，保留全部端口供接线。像示例中的 **Indicator** 一样，在节点类型上设置 `.collapseMode(NodeType.CollapseMode.TITLE_ONLY)` 可仅保留标题栏。已有连线接到标题栏两侧，左入右出。展开后恢复端口交互和参数值。
- 从任一端口拖到相反方向的端口接线。从已连接的输入拖到另一输出可更换来源。松开时才校验，目标无效、按 Esc 或丢失捕获都会保留原边。
- 默认右键单击输入断线。自定义策略允许多条入边时，重连和断开均针对最后添加的入边。全部断开后恢复本地编辑器及其值。

## 卡片虚拟化

编辑器默认挂载所有卡片。用 `GraphEditor.builder(graph).virtualize(maxWidth, maxHeight).build()` 启用虚拟化。宽高上限必须为有限正数，从各节点原点起按世界坐标单位计算。上限须覆盖所有无参数卡片在各种主题和 GCSS 状态下的完整范围，包括端口锚点。无法保证时请保留默认行为。

带参数的卡片始终保持挂载。穿过视口的连线可能需要同时挂载两端的卡片，即使两者都在屏幕外。判断卡片位置或相邻关系（如 `graph-node:nth-child(2)` 或 `graph-node + graph-node`）或匹配 `graph-world:empty` 的规则需要挂载所有卡片。键盘只能遍历已挂载的控件。

同类节点共用一个 `NodeType` 实例，平移时就可以复用无状态卡片。请保存图节点 ID，不要持有虚拟卡片的 UI 节点引用。折叠状态和堆叠顺序由各视图独立保留。

## 编辑器主题

在 **UI → Themed Graph** 中查看同一示例的另一套外观。[BeveledGraphTheme.java](../examples/graph/src/main/java/dev/aika/guil/examples/BeveledGraphTheme.java) 只用 `PaintCanvas` 的矩形绘制面板和端口。

![浅色凹凸面板和带描边的直角连线](images/graph-theme.svg)

将上例的 `GraphEditor.create(graph)` 换成下面的 `themed`。编辑器提供几何布局与交互，不自带插图中的皮肤。同一张图可挂载到不同编辑器，分别指定颜色或绘制器。内嵌控件可单独应用 [UI 样式](ui.zh-CN.md#gcss-样式)。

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

GCSS 可选中 `graph-editor`、`graph-canvas`、`graph-node` 和 `graph-port`。每张卡片提供 `::part(header)`、`::part(title)`、`::part(toggle)`、`::part(body)`、`::part(parameters)`、`::part(port)` 和 `::part(label)`。例如，`graph-node::part(header) { background: #304860; color: white; }` 设置标题栏，`graph-port[direction="input"]` 选中输入端口（节点还提供 `[collapsed="true"]`，端口提供 `[connected="true"]`）。未设置时，`GraphTheme.titleColor()`、`labelColor()` 和 `textShadow()` 返回 `null`，表示继承。

- `canvasPainter` 在所有连线下方绘制画布。图原点位于 `ctx.bounds()` 左上角加上 `view.panX()`、`view.panY()` 的位置。在这里将世界距离乘以 `view.zoom()`。节点绘制已经应用变换。
- `nodePainter`、`headerPainter`、`parametersPainter`、`togglePainter` 分别替换对应区域的绘制。标题背景覆盖整行，折叠按钮自行绘制箭头和焦点提示。各回调都能读取最新节点快照和折叠状态。用 `bounds()` 定位，用 `visibleBounds()` 限制绘制量。修改图的操作放在输入回调中。
- `runtime.cursorAt(x, y)` 在标题拖动区返回 `GRAB`，拖动期间返回 `GRABBING`，折叠按钮单独返回 `POINTER`。自绘折叠按钮时，可通过 `GraphPaintContext.focusVisible()` 决定是否显示键盘焦点框。
- `titleColor`、`labelColor` 和 `textShadow` 控制节点文字。传入 `null` 恢复继承，例如 `theme.toBuilder().textShadow(null).build()`。`GraphMetrics` 决定实际布局，包括边框占位、命中区域和间距。内嵌控件沿用 `UiTheme`。
- `portPainter((ctx, node, port, connected) -> ...)` 接收当前节点快照、端口声明及是否有连线。即使多个节点共用同一类型，也能用 `node.port(port.id())` 确定端口身份。`PortType` 显式指定的绘制回调优先。
- 默认使用 `BEZIER` 曲线。`ORTHOGONAL` 绘制直角线，不自动避让节点。线宽及每侧描边厚度随缩放变化，内线至少占一个逻辑像素。颜色默认取输出端口，预览时取起拖端口。省略 `previewWire` 时预览沿用 `wire`。

## 连线动画

在主题构建器中加入以下回调，让光点每秒从输出端移动到输入端。宿主需要逐帧渲染。如果只想显示有信号的连线，可在回调内按 `edge` 筛选。

```java
.wireDecorator((ctx, edge, route) -> {
    var p = route.pointAt(Math.floorMod(ctx.nanoTime(), 1_000_000_000L) / 1e9);
    if (!ctx.visibleBounds().contains(p.x(), p.y())) return;
    int x = (int) Math.round(p.x()), y = (int) Math.round(p.y());
    ctx.canvas().fillRect(x - 2, y - 2, x + 2, y + 2, 0xFFFFDD85);
})
```

每画完一条已有连线，编辑器就调用一次 `wireDecorator`，装饰位于卡片下方。拖拽预览线不触发回调。`route.pointAt(0.5)` 按整条折线的长度取中点，包含视口外的线段。自定义效果可用 `pointCount()`、`x(i)`、`y(i)` 和 `length()` 读取路径。坐标和长度已应用视口变换，需要让光点也随视图缩放时可用 `route.zoom()`。编辑器会复用路径，仅在回调期间读取。

## 标题图标

固定图标传入 `CustomPainter`。动态图标用 `(node, ctx)` 在每次绘制时读取当前 `Graph.Node`。下例的进度条使用上文取值范围为 0 到 100 的 `local` 滑块。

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

默认将图标裁剪到 16 × 16 逻辑像素，与标题间隔 4 逻辑像素。未设置图标时不占空间。折叠后仍显示图标，在图标上拖动或右键按下与操作标题栏相同。

## 右键菜单与输入

把上例的 `GraphEditor.create(graph)` 换成下面的 `editor`。右键按下时按区域打开菜单，中键拖动也可以平移。示例页面里，右键空白处选 **Add number** 添加数值节点，右键它的标题选 **Remove number** 删除。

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

`ctx.part()` 区分 `CANVAS`、`NODE`、`HEADER` 和 `PORT`。主体和标题共用节点菜单。`node()` 是事件发生时的节点快照，画布上为 `null`。`port()` 仅在端口上返回 `Graph.Endpoint`。用 `worldX()` 和 `worldY()` 放置节点，用 `hostX()` 和 `hostY()` 获取宿主坐标。

`showMenu` 接收任意 `Element`，在指针处弹出，靠近边缘时自动调整位置。按 Esc、左键点外部、删除目标节点或卸载编辑器都会关闭菜单并释放作用域。虚拟化视图会在节点或端口菜单打开期间保留对应卡片。菜单关闭后的下一次布局会释放不再需要的离屏卡片。注册 `onPortContextMenu` 会替换默认右键断线操作。

参数控件先处理自己的输入。`GraphInput` 返回 `true` 可消费事件，消费指针按下事件会接管后续拖动和松开。未消费的事件沿用默认操作。`onDoubleClick` 在同一区域第二次按下主键时触发，距上次单击不超过 350 毫秒、4 个宿主像素。注册 `onInput` 后图区域可获得焦点，`onKeyDown` 和 `onKeyUp` 接收 `UiKeyEvent`，坐标取事件发生时焦点区域的中心。文本框有焦点时快捷键交给文本框。

## 扩展节点与连接规则

`Parameter` 的工厂接收双向绑定的 `State<T>`，可返回任意 `Element`。用 `.parameter(local)` 添加独立参数（显示自身名称，省略时取 ID），或像上例一样交给 `.input` 自动注册（显示端口名称）。传入非空、不可变的值，快照只复制集合结构。`PortType` 第三个参数可传 `CustomPainter` 自绘端口，参见示例的橙色菱形。

默认按类型 ID 匹配，单输入、多输出连接，禁止自连，允许不同节点间形成环。可额外限制每个输出只接一条线。

```java
var limited = new Graph((view, edge) -> Graph.DEFAULT.allows(view, edge)
    && view.edges().stream().noneMatch(e -> e.output().equals(edge.output())));
```

策略可自行判断类型、数量、自连和环。图先检查端点、方向和重复边，`reconnect(old, out, in)` 提供给策略的快照已排除 `old`。成功后只通知一次。`disconnect(edge)` 删除指定边，`remove(id)` 同时删除关联边。

```java
Runnable unsubscribe = graph.onChange(snapshot -> System.out.println(snapshot.edges()));
graph.set(b, local, 25.0);
graph.move(b, 280, 60);
unsubscribe.run(); // 在 Element 中也可以用 scope.onDispose(unsubscribe)
```

用 `graph.snapshot()` 读取当前状态。节点 ID 在图内稳定，端口由节点 ID 和端口 ID 标识。读写参数时复用声明时的 `Parameter` 实例。挂载后在 UI 线程修改图，避开测量、绘制、策略和变更回调。通知发生在提交后，监听器异常不会撤销变更。

## 宿主要求

`PaintCanvas` 需支持变换和裁剪，转发按下、拖动、松开、滚轮及键盘事件。先渲染一帧，再按该帧的视觉变换做命中测试。`strokePolyline` 默认用 `fillRect` 绘制，可覆盖为原生描边，传入的坐标数组仅在本次调用期间有效。现有 Java2D 和 Web 示例未提供完整交互支持。
