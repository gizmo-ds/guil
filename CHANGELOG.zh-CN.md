# Gizmo's UI Library · 更新日志

[返回首页](README.zh-CN.md) · [English](CHANGELOG.md) | 简体中文

这里记录 GUIL 各版本的重要变动。
格式遵循 [Keep a Changelog 1.1.0](https://keepachangelog.com/zh-CN/1.1.0/)。
GUIL 尚未声明遵循[语义化版本规范](https://semver.org/lang/zh-CN/)。

## [未发布]

## [0.3.0] - 2026-12-13

### 新增

- 可选模块 [`guil-graph`](docs/graph.zh-CN.md) 提供可拖动、可折叠的节点、自定义端口和参数控件，以及支持原子重连的图模型。Fabric 示例新增 **UI → Node Graph**。
- `NodeType.Builder.icon` 支持固定标题图标，也可根据当前节点快照动态绘制。
- `NodeType.CollapseMode.TITLE_ONLY` 可让节点折叠后仅显示标题栏，保留已有连线。
- `GraphEditor.builder` 支持画布、节点和端口右键菜单，`GraphInput` 可自定义鼠标和键盘操作。`UiNode.showPopup` 可在指针处挂载任意 `Element`。
- `PaintCanvas.strokePolyline` 默认用矩形绘制折线。`UiNode.DragHandler` 可获取释放目标、处理捕获取消，并可选择用 Esc 取消拖动。
- `UiNode.transformOrigin(x, y)` 可指定视觉缩放的原点，例如用 `(0.5, 1)` 固定底边中心。
- `UiNode.mount(Element)` 可挂载带独立作用域的子树，并返回子树根节点。挂载失败时自动移除新节点并释放作用域。
- 绘制后端可通过 `PaintCanvas.interceptsSubtree` 和 `PaintCanvas.paintSubtree` 在指定子树绘制前后执行自定义操作，实现离屏渲染等效果。
- 主题可通过 `Slider.thumbBounds()` 和 `Checkbox.indicatorBounds()` 获取滑块和复选框标记的位置与尺寸。
- `UiTheme.Builder.textFieldSurfacePainter` 可自定义单行输入框的背景和边框，保留内置的文字、选区和光标绘制。
- 宿主可用 `UiRuntime.capturesTextInput()` 判断焦点是否在文本编辑器上，从而拦截快捷键。自定义编辑器可通过 `CustomInputHandler.capturesTextInput` 声明文本输入需求。
- [布局](docs/layout.zh-CN.md)、[UI](docs/ui.zh-CN.md) 和 [Minecraft](docs/minecraft.zh-CN.md) 双语指南，配有 Java 示例、布局图和游戏截图。

### 变更

- 布局在不限宽度和指定宽度之间切换时，`HostTextNode` 和 `TextNode` 会复用测量结果，减少宿主的字体测量次数。

### 修复

- 挂载期间若绑定回调移除了节点，GUIL 会跳过该节点剩余的绑定和子节点挂载操作。
- 文本换行失败后重试时，不再误用其他宽度下的换行结果。

## [0.2.0] - 2026-12-11

**`0.2.0` 是 GUIL 的首个公开版本。** 早期的 `0.1.0` 移植自 Taffy `0.12.2`，从未发布。移植 Taffy `0.16.1+` 后，为区分两次移植，版本号改为 `0.2.0`。

### 新增

- `dev.aika.guil:guil-layout` 为 Java 17 提供 Flexbox、CSS Grid 和 Block 布局，支持自定义内容测量与增量布局。
- `dev.aika.guil:guil-ui` 提供响应式状态、内置控件、CSS 样式、主题、弹层和动画。
- Java2D、WebAssembly 和 Minecraft Fabric 1.20.1 接入示例。Fabric 示例包含物品栏槽位绑定和 EMI 面板避让。

[未发布]: https://github.com/gizmo-ds/guil/compare/0.3.0...HEAD
[0.3.0]: https://github.com/gizmo-ds/guil/compare/0.2.0...0.3.0
[0.2.0]: https://github.com/gizmo-ds/guil/tree/0.2.0
