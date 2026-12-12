# Gizmo's UI Library · UI 运行时

[返回首页](../README.zh-CN.md) · [English](ui.md) | 简体中文

首页的[计数器示例](../README.zh-CN.md#ui)定义了一个 `Element`。GUIL 每次挂载它时，都会传入新的 `UiScope`，由元素构建一棵 `UiNode` 树。让各帧共用同一个 `UiRuntime`，计数器的值就会保留下来。

> 下文的文本输入捕获查询、控件绘制几何接口、单行输入框背景绘制、`UiNode.mount` 和子树渲染钩子已在当前分支提供。`guil-ui` 0.2.0 尚未包含这些 API。

## 接入宿主

计数器示例需要宿主提供两个对象。

- [`UiHost`](../guil-ui/src/main/java/dev/aika/guil/ui/UiHost.java) 负责文本测量。测量和绘制应使用相同的字体与缩放比例。宿主也可以提供主题、剪贴板和交互反馈。
- [`PaintCanvas`](../guil-ui/src/main/java/dev/aika/guil/ui/PaintCanvas.java) 负责绘制矩形、文字并管理裁剪栈。绘制和输入应使用同一套逻辑坐标。

在 UI 线程创建运行时，后续操作也在该线程执行。视口大小变化时调用 `runtime.resize(width, height)`，每帧调用 `runtime.render(canvas, mouseX, mouseY)`，并转发 `mouseDown`、`mouseUp`、`keyDown` 和 `charTyped` 等输入事件。界面移除时调用 `runtime.close()`。

完整的 Java2D 实现见 [DemoPanel](../examples/java2d/src/main/java/dev/aika/guil/examples/java2d/DemoPanel.java)。开发模组时可以直接阅读 [Minecraft 接入指南](minecraft.zh-CN.md)。

当 GUIL 没有处理某个按键时，宿主可以用 `runtime.capturesKeyboard() || runtime.capturesTextInput()` 判断是否应拦截快捷键。前者检查模态层，后者检查焦点是否在 `TextField`、`TextArea` 或自定义编辑器上。对于可聚焦的自定义节点，覆写 `CustomInputHandler.capturesTextInput(UiNode)`，在编辑时返回 `true`。默认值为 `false`。无论查询结果如何，都应继续转发 `charTyped`。

## 应用主题

从 `UiTheme.DEFAULT.toBuilder()` 创建主题，或复制当前主题来保留宿主自定义的绘制逻辑。下面的示例修改整个界面中按钮的悬停背景色。

```java
var theme = runtime.theme().toBuilder()
    .buttonHoverBackground(0xFF345578)
    .build();
runtime.theme(theme);
```

如果只想修改某个面板，改用 `panel.theme(theme)`。节点优先使用离自己最近的主题，调用 `panel.theme(null)` 可恢复继承。下拉菜单、GUIL 悬停提示和锚定弹层会继承来源节点的主题。

自定义绘制时，用 `Slider.thumbBounds()` 和 `Checkbox.indicatorBounds()` 定位滑块和复选框图标。两者返回的矩形都未经裁剪，与 `PaintContext.bounds()` 一样使用变换前的坐标。要让滑块贴图占满控件高度，可以取滑块的左右边界和控件的上下边界。

在主题构建器上设置 `textFieldSurfacePainter`，即可只替换背景和边框。GUIL 仍会绘制占位文字、正文、选区和光标。控件的 `TextField.painter` 优先于主题的 `textFieldPainter`，两者都会接管整个输入框的绘制。多行输入框的 `textAreaPainter` 已经只负责背景和边框。

## 动态挂载子树

复用[快速上手](../README.zh-CN.md#ui)中的 `counter`，可以在原有计数器下方再添加一个计数器。两者各自保存计数值。

```java
var parent = runtime.root();
var secondCounter = parent.mount(counter);

// 不再需要第二个计数器时
parent.remove(secondCounter);
```

`mount` 将元素的根节点直接追加为子节点，并返回该节点。请在测量和绘制之外调用它，父容器需要已经挂载。移除子树或关闭运行时会解除绑定、停止动画并执行该作用域的 `onDispose` 回调。

如果构建或初始绑定抛出异常，GUIL 会移除本次挂载的子节点并释放其作用域。回调自行做出的其他修改会保留。

## 子树渲染

要把面板绘制到离屏画布上，可以在宿主的 `PaintCanvas` 中覆写两个方法。

1. 在 `interceptsSubtree(node)` 中对要捕获的面板返回 `true`。GUIL 会在检查子节点透明度前调用此方法，主界面和各弹层的根节点除外。
2. 进入 `paintSubtree(node, paint)` 时，父节点的裁剪与变换已生效。保存当前画布，再切换到目标画布。
3. 返回前同步调用一次 `paint.run()`。GUIL 会应用节点自身的变换，依次绘制节点、后代和前景。后代也可能触发嵌套调用，请在 `finally` 中恢复上一层画布。

这些效果不影响布局和命中测试。[SubtreePaintingTest](../guil-ui/src/test/java/dev/aika/guil/ui/SubtreePaintingTest.java) 展示了嵌套调用顺序和绘制异常后的状态恢复。
