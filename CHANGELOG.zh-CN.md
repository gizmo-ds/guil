# Gizmo's UI Library · 更新日志

[返回首页](README.zh-CN.md) · [English](CHANGELOG.md) | 简体中文

这里记录 GUIL 各版本的重要变动。
格式遵循 [Keep a Changelog 1.1.0](https://keepachangelog.com/zh-CN/1.1.0/)。
本项目遵循[语义化版本规范](https://semver.org/lang/zh-CN/)。下方的 `0.x` 条目记录开发版本的变动。

## [未发布]

### 新增

- 新增[区间滑块](docs/ui.zh-CN.md#区间滑块)（`Ui.rangeSlider(...)`），可分别拖动上下限，并与两个数字框双向同步。
- 新增[单选框](docs/ui.zh-CN.md#单选框)（`Ui.radio(...)`），同组选项共享选中状态，支持用方向键切换。
- 下拉菜单支持通过 [`optionContent(...)` 自定义选项布局](docs/ui.zh-CN.md#自定义下拉选项)，不影响触发按钮的标签，也可用于虚拟化菜单。
- 新增[颜色控件](docs/ui.zh-CN.md#颜色控件)（`Ui.colorPicker(...)`、`Ui.colorField(...)`、`Ui.colorSwatch(...)` 和 `Ui.colorArea(...)`），支持 HSV 选色、透明度、HEX 输入、预设色以及弹窗预览、取消和提交。
- `TextField` 支持固定[前缀、后缀](docs/ui.zh-CN.md#单行输入框装饰)（`prefix(...)`、`suffix(...)`）和可撤销的清除按钮（`clearable(true)`）。
- `TextArea` 中设置 `border-radius` 的纯色跨行选区现在会连成连续轮廓，同时圆滑外拐角与内拐角。
- 新增运行时动态偏好（`MotionPreference`、`UiHost.motionPreference()`、`UiRuntime.motionPreference(...)`），宿主和应用可在不重建界面的情况下减弱或关闭 GCSS、Java、弹层和控件动画。
- `Tabs` 新增 `tabCount()`、`header(index)` 和 `selectedHeader()`，可获取标签数量、指定标签和当前选中标签的标题节点。
- `tabs::part(page)` 可设置每个标签页内容包装节点的样式。
- `Tree.viewport()` 可获取虚拟化树的内置滚动视图。
- GCSS 支持用 `grid-template-areas` 定义命名网格区域，并用 `grid-area` 放置子节点。
- 宿主可通过 `PaintCanvas.fillLinearGradient(...)` 和 `fillBoxShadow(...)` 加速绘制矩形和四角半径相同的圆角矩形上的 GCSS `linear-gradient()` 背景及内外 `box-shadow`。
- 宿主可通过 `PaintCanvas.fillGradientRect(...)` 和 `fillCheckerboard(...)` 加速绘制颜色选区渐变以及色板和透明度滑轨的棋盘格背景。

### 修复

- 当滑块的取值跨度超过 `Double.MAX_VALUE` 时，滑块位置、拖动和方向键调节现在都能正常工作。
- 当步数超过 `Long.MAX_VALUE` 时，滑块现在仍能按步长对齐到正确的值。
- `TextArea` 选中换行符时会以一个空格宽度高亮显示，选中的空行不再看不见。
- 自定义绘制器在带变换的控件中嵌套绘制虚拟部件时，内层部件的变换和透明度现在能正确生效。
- 控件的半透明轮廓不再因重复绘制而出现深色边角。

### 破坏性变更

- GUIL 样式语言更名为 [GCSS](docs/ui.zh-CN.md#gcss-样式)：`Css*` 类型更名为 `Gcss*`，`PaintContext.paintCssBox(...)` 更名为 `paintGcssBox(...)`。
- `UiTheme` 及其构建器移除了 `dropdownOptionPainter`、`tabPainter`、`tabArrowPainter`、`treeRowPainter`、`treeIndicatorPainter` 和 `treeLinePainter`，改用 `painter(Class<T>)` 和 `painter(Class<T>, T)`。
- GCSS 属性选择器的 `i` 标记现在只忽略 ASCII 字母的大小写。
- GCSS 不再支持 `~` 兄弟组合符。
- GCSS 不再支持 `:*-of-type` 系列伪类。
- GCSS 不再支持 `font` 简写。
- GCSS `font-size` 改用长度或百分比，不再接受字号关键字。
- GCSS `text-align` 不再接受 `-webkit-left`、`-webkit-center` 和 `-webkit-right`。
- GCSS `text-shadow` 仅支持 `none` 或单层无模糊半径的阴影。

## [0.5.0] - 2026-12-31

### 新增

- 新增[树形控件](docs/ui.zh-CN.md#树形控件)（`Ui.tree(...)`），支持自定义前后缀组件、可选连接线（`showLines(true)`）、键盘导航、分别绑定选中与展开状态、CSS 部件和主题绘制器。
- 树形控件可用空格键切换当前行的复选框，无需用 Tab 逐行切换焦点。
- 树形控件可开启[虚拟滚动](docs/ui.zh-CN.md#虚拟滚动)，采用固定行高，可设置视口上下额外挂载的行数。
- [下拉菜单](docs/ui.zh-CN.md#虚拟化下拉菜单)可用 `.virtualize(20)` 开启固定行高的虚拟滚动，并配置视口上下额外挂载的行数。
- `TextArea` 新增可拖动的水平和垂直滚动条，支持与 `ScrollView` 相同的 CSS 部件。
- 单行和多行文本框支持撤销（Ctrl+Z）和重做（Ctrl+Y 或 Ctrl+Shift+Z），macOS 上也可用 Command 代替 Ctrl。
- 数字框支持撤销和重做草稿编辑、回车格式化及步进操作。
- 嵌入式宿主可覆写 `UiHost.wrapTabFocus()` 返回 `false`，在焦点到达首尾时通过 Tab 和 Shift+Tab 将焦点交回宿主。
- 获得焦点的自定义控件和图编辑区域可通过 `UiRuntime.keyUp(...)`、`CustomInputHandler.onKeyUp` 和 `GraphInput.onKeyUp` 响应按键释放事件。
- `UiKey` 新增字母键、数字键、功能键、小键盘、标点、修饰键和 `UNKNOWN`。
- `UiKeyEvent` 将宿主提供的原始键码、扫描码和长按重复标记传递给自定义控件和图编辑区域，包括未映射的按键。
- 新增[开关控件](docs/ui.zh-CN.md#开关)（`Ui.toggleSwitch(...)`），支持绑定布尔状态、可选的外部标签、响应式开关状态文字、键盘操作和滑块动画，可分别自定义滑轨和滑块的样式与绘制器。
- 标签页的选中指示条可用 `Tabs.indicatorMotion(...)` 滑向新标签。
- 为 `tabs::part(indicator)` 设置负的 `z-index` 可将指示条画在标签下方，用于制作[分段标签页](docs/ui.zh-CN.md#分段标签页)。
- `Ui.checkbox()` 和 `Ui.checkbox(checkedState)` 可创建无标签复选框，不再为标签预留空间。
- [CSS 支持范围](docs/ui.zh-CN.md#gcss-样式)新增属性、兄弟与结构选择器、`::part`、逻辑尺寸和视口单位、`@media`、盒模型与文字样式、过渡和关键帧。可用 `CssParser.onDiagnostic(...)` 获取错误位置。
- 可用 `styleSheet(...)` 将 `CssStyleSheet` 挂到单个节点或整个界面，并用 `id(...)`、`styleType(...)`、`addClass(...)` 和 `bindClass(...)` 指定选择器匹配的节点。
- 支持用 `CssStyleSheet.combine(...)` 组合样式表、`UiRuntime.applyTheme(...)` 同步切换主题与全局样式表、`UiNode.variables(...)` 批量修改内联变量、`ComputedStyle` 查询计算来源，以及注册类型化的 `CssProperty<T>` 扩展属性。
- 可用 `runtime.styleSheet()` 和 `node.styleSheet()` 分别读取全局和局部样式表。
- 可用 `id()`、`styleType()`、`hasClass(name)` 和 `classes()` 查询节点的 CSS 身份。
- 控件新增表单状态（`readOnly`、`validator` / `valid`、`Checkbox.indeterminate`）。
- 主题和节点可分别[定制背景、部件和顶层装饰](docs/ui.zh-CN.md#绘制器)，保留控件其余部分的默认外观。
- `ProgressBar.trackBounds()` 和 `Slider.trackBounds()` 提供完整轨道边界，便于在已填充段内显示固定比例的纹理。
- [自定义绘制器](docs/ui.zh-CN.md#绘制器)可用 `PaintCanvas.fillCircle(...)` 和 `PaintCanvas.fillRing(...)` 绘制实心圆和圆环。
- 自定义绘制器可用 `PaintCanvas.fillRoundedRect(...)` 和 `PaintCanvas.strokeRoundedRect(...)` 填充圆角矩形或绘制其边框。
- 宿主可覆写圆角矩形方法，用原生方式绘制四角为相同圆角的 CSS 盒子。
- 可用 `partOf(owner, name)` 将节点公开为 CSS 部件，或用 `registerParts(...)` 注册自绘部件。
- 可用 `createPart(name)` 创建独立的 `StylePart`，或用 `partHandle(name)` 获取首个已注册的同名实例。
- 可用 `focused()` 和 `focusVisible()` 读取自绘部件的焦点状态。
- 宿主可依据 `TextSpan.fontFamily()` 和 `fontWeight()` 选择字体，通过 `PaintCanvas` 透明度图层整体合成子树，并借助 `HostTextLayoutEngine`、`InlineContent` 与 `ResolvedText`（配合 `onRunClick`）提供原生富文本排版。
- 可选模块 [`guil-markdown`](docs/markdown.zh-CN.md) 将 Markdown 解析并渲染为 GUIL 节点，支持按需虚拟化渲染文档块（`Markdown.renderVirtual(...)`、`MarkdownRenderer.renderVirtual(...)` 及 `estimateBlockHeight` / `BlockId` 钩子）。
- 向 `MarkdownTheme.Builder` 传入 `null` 可清除颜色和背景覆盖，或取消 `tableCellMaxWidth` 宽度限制。
- RTL（从右向左）布局与界面支持涵盖内置控件、滚动、文本编辑、锚定弹层和 `guil-markdown`，提供宿主默认方向（`UiHost.defaultDirection()`）、物理文本对齐（`TextHorizontalAlign.LEFT` / `RIGHT`）和混排文本行几何与视觉编辑（`TextMeasurer.layoutLine()`、`VisualTextLineLayout`）。
- [响应式布局](docs/ui.zh-CN.md#响应式布局)构建器 `Ui.responsive(size -> ...)`（按可用宽高）和 `Ui.responsiveWidth(width -> ...)`（仅按宽度，高度由内容撑开）可在可用尺寸变化时重建子树。
- `Ui.variableVirtualList(...)` 提供变高虚拟列表，支持滚动锚定和 `stickToBottom(boolean)` 底部跟随。
- [`Ui.split(...)`](docs/ui.zh-CN.md#分割面板) 支持左右或上下排列两个面板，可拖动分割条或用键盘调整面板尺寸。
- [`Ui.infiniteCanvas(...)`](docs/ui.zh-CN.md#无限画布) 支持平移、以指针为中心缩放和可选的二维虚拟化。
- [图编辑器](docs/graph.zh-CN.md#卡片虚拟化) 可用 `GraphEditor.builder(graph).virtualize(maxWidth, maxHeight)` 启用卡片虚拟化。
- 图编辑器可用 `GraphEditor.builder(graph).wheelZoom(min, max, factor)` 设置滚轮缩放的范围和每格倍率。
- 节点参数支持 `TextContent` 类型的标签，默认使用参数 ID。
- 图编辑器支持沿实际连线路径绘制[连线动画](docs/graph.zh-CN.md#连线动画)等装饰。
- 宿主可用 `UiRuntime.cancelPointerCapture()` 取消中断的手势，不触发提交也不清除键盘焦点。
- 横向 `ScrollView` 支持 `verticalWheelAsHorizontal` 和 `reserveHorizontalScrollbar` 选项。
- `DragHandler.start` 在首次拖动更新前触发一次，并提供按下时的坐标。
- `UiNode.cursorResolver(...)` 支持按坐标动态解析悬停指针。
- 可用 `TextNode.inlineContent(...)` 原地更新语义文字，或用 `Ui.inlineText(state, formatter)` 绑定状态。
- `TextNode.runIndexAt(x, y)` 和 `HostTextNode.runIndexAt(x, y)` 返回与 `onRunClick` 一致的源 run 下标。
- `UiNode.nanoTime()` 可读取绑定的宿主单调时钟。
- 使用 `LayoutOptions.SNAPPED` 布局时，祖先节点落在小数坐标上也不会让整像素盒子内取整后的内容偏移。
- `Length` 可用 `plus`、`times`、`min` 和 `max` 组合计算，并通过 `Track.calc(...)` 用作网格轨道尺寸。
- 可用 `bindVisual(channel, state, updater)` 在同一节点叠加多个动画，并用 `unbindVisual(channel)` 单独移除某个效果。

### 变更

- 下拉菜单改为首次使用时按索引格式化并缓存选项标签，不再预先格式化全部标签。

### 修复

- 窗口尺寸变化时，按钮等整像素控件内的居中文字不再偏移 1 像素。
- 宿主将 AltGr 上报为 Ctrl+Alt 时，输入字符不再误触文本编辑快捷键。
- `TextNode` 和 `HostTextNode` 按内容宽度测量换行，避免 Markdown 表格等布局中因内边距和边框裁剪末行文字。
- `TextNode` 在自定义行高或小数行高下保持多行布局、绘制与 run 命中范围一致。
- `UiRuntime.advanceAnimations()` 在离场弹层回调中关闭其他弹层时不再崩溃。
- `VirtualList` 在行更新回调抛出异常时保持列表状态一致。
- `GraphEditor` 改用宿主时钟计算双击间隔，并避免在缺失端口或 `TITLE_ONLY` 折叠卡片上绘制预览连线。

### 破坏性变更

- `CustomInputHandler` 和 `GraphInput` 的按键回调（`onKeyDown` / `onKeyUp`）改为接收 `UiKeyEvent`，不再分别传入 `UiKey` 和修饰键。
- 移除了 `UiRuntime.keyDown(UiKey, boolean)`，改为传入 `KeyModifiers` 位掩码（如 `KeyModifiers.SHIFT`）。
- `UiKey` 扩充了常用标准键常量和 `UNKNOWN`，原先仅覆盖旧常量的 `switch` 表达式不再穷举。
- Minecraft 示例适配器中的 `MinecraftUi.keyPressed(keyCode, scanCode, modifiers)` 改为在键码和修饰键之间传入扫描码。
- `GraphTheme.PortPainter` 在端口声明前新增当前节点参数。
- 复选框改为发送 `UiHost.Feedback.TOGGLE`，取代 `CHECKBOX_TOGGLE`。
- `UiMetrics` 构造器的最后一个参数需指定树形控件的缩进宽度。
- CSS 改为在已挂载的节点上按属性层叠，移除了 `CssStyleSheet.styleFor(...)`。
- `UiStyle` 及其构建器移除了 `hoverBackgroundColor`、`pressedBackgroundColor`、`disabledBackgroundColor` 和 `disabledTextColor`。
- `CssParser.register(...)` 的参数改为 `CssProperty<?>`。
- `CssParser.parseDeclarations(String)` 的返回类型改为 `List<CssDeclaration>`。
- CSS 解析器默认会从错误输入中恢复。
- CSS 八位十六进制颜色的透明度改到末尾（`#RRGGBBAA`）。
- 控件和节点编辑器不再自带默认皮肤。
- `PaintContext` 不再提供公开构造器。
- 主题自定义按钮表面时不再隐藏焦点轮廓，可在按钮样式上设置 `focusOutlineColor(0)` 将其隐藏。
- `UiTheme` 及其构建器改用 `surfacePainter(type, ...)` 和 `partPainter(type, name, ...)`，取代以下专用绘制器的读写方法：`buttonPainter`、`checkboxPainter`、`sliderPainter`、`progressBarPainter`、`textFieldSurfacePainter`、`dropdownButtonPainter`、`dropdownMenuPainter`、`dropdownArrowPainter`、`cycleIndicatorPainter` 和 `panelPainter`。
- `UiTheme.Builder.disabledTextColor`、`focusOutlineColor` 和 `placeholderColor` 的参数类型由 `int` 改为 `Integer`，传入 `null` 时跟随主题文字颜色。
- `GraphTheme.Builder.titleColor` 和 `labelColor` 的参数类型由 `int` 改为 `Integer`，`textShadow` 的参数类型由 `boolean` 改为 `Boolean`。
- `GraphTheme.titleColor()`、`labelColor()` 和 `textShadow()` 的返回值改为可空，`null` 表示继承。
- 基于 0.4.0 编译的代码需要重新编译，否则调用上述主题方法，或 `Checkbox`、`TextField`、`TextArea` 和 `CustomNode` 的链式方法时会抛出 `NoSuchMethodError`。
- `TextField.placeholder()` 和 `TextArea.placeholder()` 的返回类型由 `String` 改为 `TextContent`。
- `NodeType.title()` 和 `Port.label()` 的返回类型由 `String` 改为 `TextContent`。
- `TextHorizontalAlign` 新增 `LEFT` 和 `RIGHT`，只覆盖原有三个值的 `switch` 不再穷尽所有枚举值。
- `TextNode.scale(...)` 和 `HostTextNode.scale(...)` 的参数类型由 `double` 改为 `float`。
- `UiTheme.textAreaPainter()` 改为接管整个文本区域的绘制，包括文字、选区和光标。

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

- `PaintContext` 和 `GraphPaintContext` 的构造器新增必填参数 `focusVisible`。
- `PaintCanvas.drawText` 的实现和 `drawSpan` 的覆写均新增第五个参数 `shadow`。
- `CustomInputHandler.onKeyDown` 改为接收 `KeyModifiers` 位掩码。
- `charTyped` 和 `onCharTyped` 改为接收 `int` 码点。
- `CustomInputHandler.onMouseUp` 新增 `inside` 参数。
- `DragHandler.end` 新增可为 `null` 的放置目标参数。
- 按钮颜色和无效状态边框颜色移至 `UiTheme`。
- `UiStyle` 的背景色读取方法统一增加了 `Color` 后缀。
- `UiStyle.Builder` 的颜色设置方法、`ProgressBar.fillColor` 和 `NumberField.invalidBorderColor` 改为接收可空的 `Integer`。
- 公共动画类型从 `dev.aika.guil.ui.animation` 移至 `dev.aika.guil.ui`。
- `Track` 和 `VisualMotion` 不再公开。
- `UiRuntime.setViewport` 更名为 `viewport`。
- `UiNode.setChildren` 更名为 `replaceChildren`。
- `CustomNode.onPaint` 更名为 `painter`。
- `AnimatedDouble.setTarget` 更名为 `animateTo`。
- `AnimatedOverlay.setOpen` 更名为 `open`，并改为返回浮层自身。
- `TextArea` 构造器不再公开。
- `Tabs.Tab.label()` 的返回类型改为 `TextContent`。
- `Ui.button`、`Ui.checkbox` 和 `Ui.collapsible` 将独立的 `RichText` 和 `HostText` 重载合并为 `TextContent` 重载。
- `Dropdown.button()` 和 `CycleButton.button()` 的返回类型改为 `IndicatorButton`。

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

### 新增

- `guil-layout` 为 Java 17 提供 Flexbox、CSS Grid 和 Block 布局，支持自定义测量和增量布局。
- `guil-ui` 提供响应式状态、内置控件、CSS 样式、主题、弹层和动画。
- Java2D、WebAssembly 和 Minecraft Fabric 1.20.1 示例，涵盖物品栏槽位绑定和 EMI 面板避让。

[未发布]: https://github.com/gizmo-ds/guil/compare/0.5.0...HEAD
[0.5.0]: https://github.com/gizmo-ds/guil/compare/0.4.0...0.5.0
[0.4.0]: https://github.com/gizmo-ds/guil/compare/0.3.0...0.4.0
[0.3.0]: https://github.com/gizmo-ds/guil/compare/0.2.0...0.3.0
[0.2.0]: https://github.com/gizmo-ds/guil/tree/0.2.0
