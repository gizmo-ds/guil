# Gizmo's UI Library · 更新日志

[返回首页](README.zh-CN.md) · [English](CHANGELOG.md) | 简体中文

这里记录 GUIL 各版本的重要变动。
格式遵循 [Keep a Changelog 1.1.0](https://keepachangelog.com/zh-CN/1.1.0/)。
本项目遵循[语义化版本规范](https://semver.org/lang/zh-CN/)。在 `1.0.0` 发布之前，公共 API 可能发生不兼容变更。

## [未发布]

### 新增

- `Tabs` 支持标签图标、可配置间距和溢出滚动，自动显示选中标签。仅用户切换标签时触发 `Feedback.TAB_SELECT`。
- [UI 主题](docs/ui.zh-CN.md#应用主题)可设置输入文字、光标和无效边框颜色、滚动条厚度及标签栏箭头。主题尺寸变化时自动重新布局。
- [图编辑器](docs/graph.zh-CN.md#编辑器主题)支持为每个视图单独设置主题和连线样式。
- `cursorAt(x, y)` 提供悬停和拖动指针，`focusVisible()` 指示是否显示键盘焦点。无修饰键时可调用 `keyDown(key)`。
- `isMounted(node)` 查询节点归属。`scrollIntoView(node)` 和 `focusAndReveal(node)` 支持嵌套滚动和变高行。
- `ProgressBar.fillColor()` 可读取显式设置的填充色。

### 变更

- `Dropdown` 和 `CycleButton` 的指示符与文字分开绘制，可独立定制。

### 破坏性变更

- `PaintContext` 和 `GraphPaintContext` 仅保留完整构造器，需传入 `focusVisible`。
- 宿主实现 `PaintCanvas.drawText` 时需接收第五个参数 `shadow`，自定义 `drawSpan` 也需使用五参数签名。
- `CustomInputHandler.onKeyDown` 改用 `KeyModifiers` 位掩码，`charTyped` 和 `onCharTyped` 改用 `int` 码点。
- `CustomInputHandler.onMouseUp` 回调需接收 `inside`，`DragHandler.end` 需接收可为 `null` 的放置目标。
- 按钮颜色和无效边框颜色改从 `UiTheme` 读取。`NumberField.invalidBorderColor` 改用 `Integer`。

## [0.3.0] - 2026-12-13

### 新增

- 可选模块 [`guil-graph`](docs/graph.zh-CN.md) 提供节点编辑器，支持拖动、折叠、自定义端口与控件、右键菜单和原子重连。
- `UiNode` 支持挂载独立作用域的子树、在指针处打开弹窗和设置缩放原点。
- `PaintCanvas` 支持折线绘制和子树渲染钩子。`DragHandler` 可获取放置目标、处理捕获丢失和响应 Esc 取消。
- 主题可读取滑块把手和复选框标记的边界，单独绘制输入框背景与边框。
- `capturesTextInput()` 让宿主识别文本编辑状态，避免快捷键冲突。
- 新增[布局](docs/layout.zh-CN.md)、[UI](docs/ui.zh-CN.md) 和 [Minecraft](docs/minecraft.zh-CN.md) 双语图文指南。

### 变更

- `HostTextNode` 和 `TextNode` 在不同宽度约束间复用文本测量结果。

### 修复

- 挂载期间移除节点后，不再继续绑定或挂载子节点。
- 换行失败后重试时，不再误用其他宽度的缓存结果。

## [0.2.0] - 2026-12-11

**首个公开版本。** `0.1.0` 移植自 Taffy `0.12.2`，从未发布。新版基于 Taffy `0.16.1+`。

### 新增

- `guil-layout` 为 Java 17 提供 Flexbox、CSS Grid 和 Block 布局，支持自定义测量和增量布局。
- `guil-ui` 提供响应式状态、内置控件、CSS 样式、主题、弹层和动画。
- Java2D、WebAssembly 和 Minecraft Fabric 1.20.1 示例，涵盖物品栏槽位绑定和 EMI 面板避让。

[未发布]: https://github.com/gizmo-ds/guil/compare/0.3.0...HEAD
[0.3.0]: https://github.com/gizmo-ds/guil/compare/0.2.0...0.3.0
[0.2.0]: https://github.com/gizmo-ds/guil/tree/0.2.0
