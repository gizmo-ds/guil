# Gizmo's UI Library · 更新日志

[返回首页](README.zh-CN.md) · [English](CHANGELOG.md) | 简体中文

这里记录 GUIL 各版本的重要变动。
格式遵循 [Keep a Changelog 1.1.0](https://keepachangelog.com/zh-CN/1.1.0/)。
GUIL 尚未声明遵循[语义化版本规范](https://semver.org/lang/zh-CN/)。

## [未发布]

### 新增

- [UI 主题](docs/ui.zh-CN.md#应用主题)可设置输入文字与光标颜色、滚动条厚度。自定义绘制器可通过 `fillColor()` 读取每个进度条显式设置的填充色。
- [编辑器主题](docs/graph.zh-CN.md#编辑器主题)可分别设置各视图的画布、节点、端口、间距与连线。可在 **UI → Themed Graph** 体验带描边的直角连线。
- `Tabs` 在标签宽度溢出时显示左右箭头，点击箭头可横向滚动标签栏，当前选中项保持不变。切换标签时会自动滚动到选中项。即使首项或末项已选中，按 Home 或 End 也能将其滚回可见区域。主题可通过 `tabArrowWidth` 和 `tabArrowPainter` 自定义箭头按钮的宽度和外观。

## [0.3.0] - 2026-12-13

### 新增

- 可选模块 [`dev.aika.guil:guil-graph`](docs/graph.zh-CN.md) 提供节点编辑器，支持可拖动与折叠的节点（含仅标题栏折叠）、标题图标、自定义端口与参数控件、右键菜单与自定义输入，以及支持原子重连的图模型。Fabric 示例新增 **UI → Node Graph**。
- `UiNode.showPopup` 可在指针处挂载带作用域的 `Element`，并在靠近视口边缘时自动调整位置。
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
