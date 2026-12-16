# Gizmo's UI Library · 更新日志

[返回首页](README.zh-CN.md) · [English](CHANGELOG.md) | 简体中文

这里记录 GUIL 各版本的重要变动。
格式遵循 [Keep a Changelog 1.1.0](https://keepachangelog.com/zh-CN/1.1.0/)。
本项目遵循[语义化版本规范](https://semver.org/lang/zh-CN/)。在 `1.0.0` 发布之前，公共 API 可能发生不兼容变更。

## [未发布]

### 新增

- [响应式布局](docs/ui.zh-CN.md#响应式布局)构建器：`Ui.responsive(size -> ...)`（按可用宽高）和 `Ui.responsiveWidth(width -> ...)`（仅按宽度，高度由内容撑开）。
- `Ui.variableVirtualList(...)` 变高虚拟列表，支持滚动锚定与 `stickToBottom(boolean)` 底部跟随。
- `Markdown.renderVirtual(...)` 和 `MarkdownRenderer.renderVirtual(...)` 按需渲染文档块，支持 `estimateBlockHeight` 与 `BlockId` 钩子。
- 可选模块 [`guil-markdown`](docs/markdown.zh-CN.md)，将 Markdown 解析并渲染为 GUIL 节点。
- RTL（从右向左）布局与界面支持，涵盖内置控件、滚动、文本编辑、锚定弹层与 `guil-markdown`，支持宿主默认方向（`UiHost.defaultDirection()`）、物理文本对齐（`TextHorizontalAlign.LEFT` / `RIGHT`）和混排文本几何/视觉编辑（`TextMeasurer.layoutLine()`、`VisualTextLineLayout`）。
- 横向 `ScrollView` 新增 `verticalWheelAsHorizontal` 和 `reserveHorizontalScrollbar` 选项。
- 新增 `UiNode.cursorResolver(...)` 按坐标动态解析悬停指针，以及 `TextNode.spanIndexAt(x, y)` 查询富文本片段命中下标。
- `UiNode.nanoTime()` 用于读取宿主单调时钟。

### 修复

- `TextNode` 和 `HostTextNode` 按内容宽度测量换行，修复 Markdown 表格等布局中内边距和边框导致末行被裁剪的问题。
- 修复自定义行高或小数行高下 `TextNode` 多行文本的布局、绘制与片段命中范围不一致的问题。
- 修复离场弹层在回调中关闭其他弹层时 `UiRuntime.advanceAnimations()` 崩溃的问题。
- 修复 `VirtualList` 行更新回调抛异常导致的列表状态不一致。
- 修复 `GraphEditor` 双击计时未用宿主时钟，以及端口缺失或 `TITLE_ONLY` 折叠卡片上的预览连线问题。

### 破坏性变更

- `TextHorizontalAlign` 新增 `LEFT` 和 `RIGHT`。仅覆盖原有三个值的 `switch` 表达式需在重新编译前补齐两个新值或添加 `default` 分支。`HostTextNode` 调用 `HostText.paint` 时仍只传入 `START`（左对齐）、`CENTER`（居中）或 `END`（右对齐）。
- `UiTheme.textAreaPainter()` 改为整框替换（与 `textFieldPainter()` 对齐）；仅替换背景与边框请改用 `textAreaSurfacePainter()`。

## [0.4.0] - 2026-12-14

### 新增

- `Tabs` 支持标签图标、可配置间距和溢出滚动，自动显示选中标签。仅用户切换标签时触发 `Feedback.TAB_SELECT`。
- [UI 主题](docs/ui.zh-CN.md#应用主题)可设置输入文字、光标、无效边框与下拉高亮项文字（`dropdownHighlightedTextColor`）颜色，以及滚动条厚度、下拉菜单内边距（`dropdownMenuInset`）、右对齐指示符（`IndicatorLayout.END`）和标签栏箭头。布局与命中尺寸统一收口到不可变的 `UiMetrics`（`UiTheme.Builder.metrics(...)`），尺寸变化时自动重新布局。
- 按钮、复选框、折叠面板、标签页、下拉菜单和循环按钮支持 `TextContent`（`RichText` 或 `HostText`）及原地绑定标签与选项文本（`label`、`labelContent`、`Ui.dropdownContent`、`Ui.cycleButtonContent`）。`invalidateTextMetrics()` 会同步调整已打开下拉菜单的尺寸。
- [图编辑器](docs/graph.zh-CN.md#编辑器主题)支持为每个视图单独设置 `GraphTheme`（统一采用 `*Painter` 绘制回调命名）和连线样式。
- `cursorAt(x, y)` 提供悬停和拖动指针，`focusVisible()` 指示是否显示键盘焦点。无修饰键时可调用 `keyDown(key)`。
- `isMounted(node)` 查询节点归属。`scrollIntoView(node)` 和 `focusAndReveal(node, showFocusIndicator)` 支持嵌套滚动、变高行和按需显示键盘焦点框。
- `ProgressBar.fillColor()` 和 `UiStyle` 颜色读取方法可查询显式设置的颜色覆盖。

### 变更

- `Dropdown` 和 `CycleButton` 的指示符与文字分开绘制，支持内联或右对齐放置。
- `FluentNode` 的链式调用保留具体控件类型。
- 切换主题时，若 `UiMetrics` 未变化（仅改颜色或绘制器），直接复用已有控件边界。

### 修复

- 替换 `Dropdown` 或 `CycleButton` 的点击监听时，保留内置的菜单展开和循环切换行为。

### 破坏性变更

- `PaintContext` 和 `GraphPaintContext` 仅保留完整构造器，需传入 `focusVisible`。
- 宿主实现 `PaintCanvas.drawText` 时需接收第五个参数 `shadow`，自定义 `drawSpan` 也需使用五参数签名。
- `CustomInputHandler.onKeyDown` 改用 `KeyModifiers` 位掩码，`charTyped` 和 `onCharTyped` 改用 `int` 码点。
- `CustomInputHandler.onMouseUp` 回调需接收 `inside`，`DragHandler.end` 需接收可为 `null` 的放置目标。
- 按钮颜色和无效边框颜色改从 `UiTheme` 读取。`UiStyle` 背景色读取方法更名为 `*BackgroundColor()`，`UiStyle.Builder` 颜色设置、`ProgressBar.fillColor` 和 `NumberField.invalidBorderColor` 改用可空 `Integer` 以支持单项清除。
- 动画类型（`AnimatedDouble`、`Easing`、`Keyframes`、`Motion`、`Presence`、`Transition`、`UiState`、`Visual`）从 `dev.aika.guil.ui.animation` 移入 `dev.aika.guil.ui`；`Track`（`MotionTrack`）和 `VisualMotion` 不再公开。
- 方法更名：`UiRuntime.setViewport` → `viewport`、`UiNode.setChildren` → `replaceChildren`、`CustomNode.onPaint` → `painter`、`AnimatedDouble.setTarget` → `animateTo`、`AnimatedOverlay.setOpen` → 可链式调用的 `open`。
- `TextArea` 构造器不再公开，请改用 `Ui.textArea(...)`。
- `Tabs.Tab.label()` 返回 `TextContent`，`Ui.button`、`Ui.checkbox` 和 `Ui.collapsible` 将原 `RichText` / `HostText` 重载统一为 `TextContent`。
- `Dropdown.button()` 和 `CycleButton.button()` 改为返回 `IndicatorButton`（提供 `indicatorBounds()`）。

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

[未发布]: https://github.com/gizmo-ds/guil/compare/0.4.0...HEAD
[0.4.0]: https://github.com/gizmo-ds/guil/compare/0.3.0...0.4.0
[0.3.0]: https://github.com/gizmo-ds/guil/compare/0.2.0...0.3.0
[0.2.0]: https://github.com/gizmo-ds/guil/tree/0.2.0
