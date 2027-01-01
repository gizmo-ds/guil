# Gizmo's UI Library · Changelog

[Back to README](README.md) · English | [简体中文](CHANGELOG.zh-CN.md)

All notable changes to GUIL are documented here.
The format follows [Keep a Changelog 1.1.0](https://keepachangelog.com/en/1.1.0/).
GUIL follows [Semantic Versioning](https://semver.org/spec/v2.0.0.html). The `0.x` entries document development builds.

## [Unreleased]

### Added

- [Range sliders](docs/ui.md#range-sliders) (`Ui.rangeSlider(...)`) let you drag each endpoint independently and keep both values in sync with number fields.
- [Radio buttons](docs/ui.md#radio-buttons) (`Ui.radio(...)`) share a selection state and support arrow-key navigation within the group.
- [Custom dropdown options](docs/ui.md#custom-dropdown-options) (`optionContent(...)`) let you lay out each menu row independently of the trigger label, including in virtualized menus.
- [Color controls](docs/ui.md#color-controls) (`Ui.colorPicker(...)`, `Ui.colorField(...)`, `Ui.colorSwatch(...)` and `Ui.colorArea(...)`) support HSV editing, alpha, HEX input, presets and popup preview/cancel/commit flows.
- `TextField` supports fixed [prefixes, suffixes](docs/ui.md#single-line-input-decorations) (`prefix(...)`, `suffix(...)`) and an undoable clear action (`clearable(true)`).
- Multiline solid selections in `TextArea` join across lines and round both outer and inner corners when `textarea::part(selection)` sets `border-radius`.
- Runtime motion preferences (`MotionPreference`, `UiHost.motionPreference()`, `UiRuntime.motionPreference(...)`) let hosts and applications reduce or disable GCSS, Java, overlay and control animations without remounting.
- `Tabs` exposes the tab count and individual or selected headers through `tabCount()`, `header(index)` and `selectedHeader()`.
- `tabs::part(page)` styles the wrapper around each tab’s content.
- `Tree.viewport()` provides access to the built-in scroll view of a virtualized tree.
- GCSS supports `grid-template-areas` and `grid-area` for placing items in named grid areas.
- Hosts can accelerate GCSS `linear-gradient()` backgrounds and outer/inset `box-shadow` layers on rectangles and uniform circular-corner boxes via `PaintCanvas.fillLinearGradient(...)` and `fillBoxShadow(...)`.
- Hosts can accelerate color area gradients and checkerboard transparency backgrounds via `PaintCanvas.fillGradientRect(...)` and `fillCheckerboard(...)`.

### Fixed

- Sliders now position the thumb and respond to dragging and arrow keys correctly even when the range exceeds `Double.MAX_VALUE`.
- Sliders now snap to the correct value even when the number of steps exceeds `Long.MAX_VALUE`.
- `TextArea` now highlights selected line breaks with a space-width marker so selected empty lines stay visible.
- Custom painters now preserve transforms and opacity when drawing nested virtual parts inside transformed controls.
- Translucent control outlines no longer darken at the corners.

### Breaking changes

- GUIL’s stylesheet language is now [GCSS](docs/ui.md#gcss-styles): `Css*` types were renamed to `Gcss*`, and `PaintContext.paintCssBox(...)` was renamed to `paintGcssBox(...)`.
- `UiTheme` and its builder replaced `dropdownOptionPainter`, `tabPainter`, `tabArrowPainter`, `treeRowPainter`, `treeIndicatorPainter` and `treeLinePainter` with `painter(Class<T>)` and `painter(Class<T>, T)`.
- The `i` flag in GCSS attribute selectors now ignores case only for ASCII letters.
- GCSS no longer supports the `~` sibling combinator.
- GCSS no longer supports the `:*-of-type` pseudo-classes.
- GCSS no longer supports the `font` shorthand.
- GCSS `font-size` now takes lengths or percentages instead of size keywords.
- GCSS `text-align` no longer accepts `-webkit-left`, `-webkit-center` or `-webkit-right`.
- GCSS `text-shadow` now accepts only `none` or one shadow without a blur radius.

## [0.5.0] - 2026-12-31

### Added

- [Trees](docs/ui.md#trees) (`Ui.tree(...)`) support custom prefix and suffix components, optional connector lines (`showLines(true)`), keyboard navigation, independent selection and expansion bindings, CSS parts and theme painters.
- Press Space to toggle the current tree row’s checkbox without tabbing through each row.
- Trees support opt-in [virtual scrolling](docs/ui.md#virtual-scrolling) with fixed row heights and configurable overscan.
- [Dropdowns](docs/ui.md#virtualized-dropdowns) support `.virtualize(20)` to display long menus with fixed-height rows and configurable overscan.
- `TextArea` supports draggable horizontal and vertical scrollbars with the same CSS parts as `ScrollView`.
- Text fields and text areas support undo (Ctrl+Z) and redo (Ctrl+Y or Ctrl+Shift+Z), with Command equivalents on macOS.
- Number fields support undo and redo for draft edits, Enter formatting and step changes.
- Embedded hosts can override `UiHost.wrapTabFocus()` to return `false` so Tab and Shift+Tab hand focus back at either end of the focus order.
- Focused custom controls and graph surfaces can respond to key releases via `UiRuntime.keyUp(...)`, `CustomInputHandler.onKeyUp` and `GraphInput.onKeyUp`.
- `UiKey` adds letters, digits, function keys, keypad keys, punctuation, modifier keys and `UNKNOWN`.
- `UiKeyEvent` forwards host key codes, scan codes and repeat flags to custom controls and graph surfaces, including unmapped keys.
- [Switches](docs/ui.md#switches) (`Ui.toggleSwitch(...)`) support boolean state binding, an optional outer label, reactive on/off labels, keyboard controls, animated thumb movement and separate styles and painters for the track and thumb.
- `Tabs.indicatorMotion(...)` slides the selection indicator to the newly selected tab.
- A negative `z-index` on `tabs::part(indicator)` paints the indicator beneath the tabs, for example to build [segmented tabs](docs/ui.md#segmented-tabs).
- `Ui.checkbox()` and `Ui.checkbox(checkedState)` create a checkbox without reserving space for a label.
- The [CSS subset](docs/ui.md#gcss-styles) adds attribute, sibling and structural selectors, `::part`, logical and viewport lengths, `@media`, box and text styling, transitions and keyframes. Use `CssParser.onDiagnostic(...)` for source locations.
- Attach a `CssStyleSheet` to one node or the whole UI with `styleSheet(...)`, and target nodes with `id(...)`, `styleType(...)`, `addClass(...)` and `bindClass(...)`.
- Compose sheets with `CssStyleSheet.combine(...)`, switch theme and sheet together via `UiRuntime.applyTheme(...)`, batch inline variables with `UiNode.variables(...)`, inspect provenance via `ComputedStyle`, and register typed `CssProperty<T>` extensions.
- Inspect global and local stylesheets with `runtime.styleSheet()` and `node.styleSheet()`.
- Query a node's CSS identity with `id()`, `styleType()`, `hasClass(name)` and `classes()`.
- Controls add form states (`readOnly`, `validator`/`valid`, `Checkbox.indeterminate`).
- Themes and nodes can [customize surfaces, individual parts and overlays](docs/ui.md#painters) without replacing the rest of a control.
- `ProgressBar.trackBounds()` and `Slider.trackBounds()` expose the full track so fill painters can reveal a texture without rescaling it.
- [Custom painters](docs/ui.md#painters) can draw solid circles and rings with `PaintCanvas.fillCircle(...)` and `PaintCanvas.fillRing(...)`.
- Custom painters can fill and outline rounded rectangles with `PaintCanvas.fillRoundedRect(...)` and `PaintCanvas.strokeRoundedRect(...)`.
- Hosts can override the rounded rectangle methods to draw CSS boxes with four equal circular corners natively.
- Expose a node as a CSS part with `partOf(owner, name)` or register painted parts with `registerParts(...)`.
- Use `createPart(name)` to create a distinct `StylePart` or `partHandle(name)` to look up the first registered instance.
- Read a painted part's focus state with `focused()` and `focusVisible()`.
- Hosts can select fonts from `TextSpan.fontFamily()` and `fontWeight()`, implement `PaintCanvas` opacity layers for group compositing, and provide native rich-text layout via `HostTextLayoutEngine`, `InlineContent` and `ResolvedText` (with `onRunClick`).
- The optional [`guil-markdown`](docs/markdown.md) module parses and renders Markdown as GUIL nodes, including on-demand virtualized block rendering (`Markdown.renderVirtual(...)` and `MarkdownRenderer.renderVirtual(...)` with `estimateBlockHeight` and `BlockId` hooks).
- `MarkdownTheme.Builder` accepts `null` to clear color and background overrides or remove the `tableCellMaxWidth` limit.
- Right-to-left (RTL) layout and UI support spans controls, scrolling, text editing, anchored overlays and `guil-markdown`, including host default direction (`UiHost.defaultDirection()`), physical text alignments (`TextHorizontalAlign.LEFT` / `RIGHT`) and custom bidi line geometry (`TextMeasurer.layoutLine()`, `VisualTextLineLayout`).
- [Responsive layout](docs/ui.md#responsive-layout) builders `Ui.responsive(size -> ...)` (width and height) and `Ui.responsiveWidth(width -> ...)` (width only, content-sized height) rebuild subtrees when available size changes.
- `Ui.variableVirtualList(...)` provides variable-height virtual lists with scroll anchoring and `stickToBottom(boolean)`.
- [`Ui.split(...)`](docs/ui.md#split-panes) lets users resize side-by-side or stacked panes by dragging the divider or using the keyboard.
- [`Ui.infiniteCanvas(...)`](docs/ui.md#infinite-canvas) supports panning, pointer-centered zoom and optional two-dimensional virtualization.
- [Graph editors](docs/graph.md#virtualize-cards) can opt into card virtualization with `GraphEditor.builder(graph).virtualize(maxWidth, maxHeight)`.
- `GraphEditor.builder(graph).wheelZoom(min, max, factor)` sets the wheel zoom range and the multiplier per notch.
- Graph parameters support a `TextContent` label that defaults to the parameter ID.
- [Wire decorations](docs/graph.md#animate-a-wire) can follow the editor’s exact route for each connection.
- Hosts can cancel an interrupted gesture without committing it or clearing keyboard focus via `UiRuntime.cancelPointerCapture()`.
- Horizontal `ScrollView` supports `verticalWheelAsHorizontal` and `reserveHorizontalScrollbar`.
- `DragHandler.start` reports the press position once before the first drag update.
- `UiNode.cursorResolver(...)` resolves hover cursors by pointer coordinates.
- Update semantic text in place with `TextNode.inlineContent(...)` or bind it to state with `Ui.inlineText(state, formatter)`.
- `TextNode.runIndexAt(x, y)` and `HostTextNode.runIndexAt(x, y)` return the source run index used by `onRunClick`.
- `UiNode.nanoTime()` reads the bound host clock.
- `LayoutOptions.SNAPPED` keeps rounded content still inside whole-pixel boxes when an ancestor lands on a fractional offset.
- `Length` values can be combined with `plus`, `times`, `min` and `max`, and `Track.calc(...)` uses the result as a grid track size.
- Combine animations on one node with `bindVisual(channel, state, updater)` and remove individual effects with `unbindVisual(channel)`.

### Changed

- Dropdowns now format and cache option labels by index on first use instead of formatting every label at construction.

### Fixed

- Centered labels no longer shift by a pixel inside buttons and other whole-pixel controls as the window size changes.
- AltGr input reported as Ctrl+Alt no longer triggers text editing shortcuts.
- `TextNode` and `HostTextNode` measure wrapped lines using content width so padding and borders no longer clip text in Markdown tables and other layouts.
- `TextNode` uses consistent multiline heights for layout, painting and run hit testing with custom or fractional line heights.
- `UiRuntime.advanceAnimations()` no longer crashes when an exiting overlay closes another overlay.
- `VirtualList` keeps its state consistent when a row updater throws.
- `GraphEditor` uses the host clock for double-click timing and ignores missing or `TITLE_ONLY` collapsed sockets when drawing preview wires.

### Breaking changes

- `CustomInputHandler` and `GraphInput` keyboard callbacks (`onKeyDown` / `onKeyUp`) now receive `UiKeyEvent` instead of separate `UiKey` and modifier arguments.
- Removed `UiRuntime.keyDown(UiKey, boolean)`; pass a `KeyModifiers` bitmask such as `KeyModifiers.SHIFT` instead.
- `UiKey` gained standard keyboard constants and `UNKNOWN`, so `switch` expressions covering only the original keys are no longer exhaustive.
- In the Minecraft example adapter, `MinecraftUi.keyPressed(keyCode, scanCode, modifiers)` now requires the screen's `scanCode` between the key code and modifiers.
- `GraphTheme.PortPainter` now receives the current node before the port declaration.
- Checkboxes now emit `UiHost.Feedback.TOGGLE` instead of `CHECKBOX_TOGGLE`.
- The `UiMetrics` constructor now requires the tree indentation as its last argument.
- CSS now cascades per property on mounted nodes; `CssStyleSheet.styleFor(...)` was removed.
- `UiStyle` and its builder no longer expose `hoverBackgroundColor`, `pressedBackgroundColor`, `disabledBackgroundColor` or `disabledTextColor`.
- `CssParser.register(...)` now takes a `CssProperty<?>`.
- `CssParser.parseDeclarations(String)` now returns `List<CssDeclaration>`.
- The CSS parser now recovers from invalid input by default.
- Eight-digit CSS hex colors now put alpha last (`#RRGGBBAA`).
- Controls and the graph editor no longer include a default skin.
- `PaintContext` no longer has a public constructor.
- Custom button surfaces from a theme no longer hide the focus outline; set `focusOutlineColor(0)` on the button's style to hide it.
- Replaced the following painter getters and setters on `UiTheme` and its builder with `surfacePainter(type, ...)` and `partPainter(type, name, ...)`: `buttonPainter`, `checkboxPainter`, `sliderPainter`, `progressBarPainter`, `textFieldSurfacePainter`, `dropdownButtonPainter`, `dropdownMenuPainter`, `dropdownArrowPainter`, `cycleIndicatorPainter` and `panelPainter`.
- `UiTheme.Builder.disabledTextColor`, `focusOutlineColor` and `placeholderColor` now take `Integer` instead of `int`, with `null` following the theme text color.
- `GraphTheme.Builder.titleColor` and `labelColor` now take `Integer` instead of `int`, and `textShadow` takes `Boolean` instead of `boolean`.
- `GraphTheme.titleColor()`, `labelColor()` and `textShadow()` now return nullable values, with `null` indicating inheritance.
- Code compiled against 0.4.0 must be recompiled to avoid `NoSuchMethodError` from the theme methods above and from chained methods on `Checkbox`, `TextField`, `TextArea` and `CustomNode`.
- `TextField.placeholder()` and `TextArea.placeholder()` now return `TextContent` rather than `String`.
- `NodeType.title()` and `Port.label()` now return `TextContent` rather than `String`.
- `TextHorizontalAlign` gained `LEFT` and `RIGHT`, so `switch` expressions covering only the original three values are no longer exhaustive.
- `TextNode.scale(...)` and `HostTextNode.scale(...)` now take `float` rather than `double`.
- `UiTheme.textAreaPainter()` now controls the entire text area, including text, selection and caret.

## [0.4.0] - 2026-12-14

### Added

- `Tabs` supports icons, configurable spacing and overflow scrolling. The selected tab scrolls into view. Only user-initiated changes emit `Feedback.TAB_SELECT`.
- [UI themes](docs/ui.md#apply-a-theme) can style editor text, carets, invalid borders, highlighted dropdown option text (`dropdownHighlightedTextColor`), scrollbar thickness, dropdown menu insets (`dropdownMenuInset`), end-aligned indicators (`IndicatorLayout.END`) and tab arrows. Layout and hit-testing dimensions live on immutable `UiMetrics` (`UiTheme.Builder.metrics(...)`), and metric changes trigger layout updates.
- Buttons, checkboxes, collapsibles, tabs, dropdowns and cycle buttons accept `TextContent` (`RichText` or `HostText`) and support in-place label/option binding (`label`, `labelContent`, `Ui.dropdownContent`, `Ui.cycleButtonContent`). `invalidateTextMetrics()` resizes open dropdown menus.
- Each [graph editor](docs/graph.md#theme-an-editor) can have its own `GraphTheme` (with `*Painter` callbacks) and wire styles.
- `cursorAt(x, y)` reports hover and drag cursors. `focusVisible()` indicates when to show keyboard focus. `keyDown(key)` sends an unmodified key.
- `isMounted(node)` checks node ownership. `scrollIntoView(node)` and `focusAndReveal(node, showFocusIndicator)` support nested views, variable-height rows and optional keyboard focus outlines.
- `ProgressBar.fillColor()` and `UiStyle` color getters expose explicit color overrides.

### Changed

- `Dropdown` and `CycleButton` draw customizable indicators separately from labels, with inline or end-aligned placement.
- `FluentNode` methods preserve concrete control types when chaining.
- Theme updates that change only colors or painters reuse existing control bounds when `UiMetrics` is unchanged.

### Fixed

- Replacing click listeners on `Dropdown` or `CycleButton` preserves their built-in menu and cycle actions.

### Breaking changes

- `PaintContext` and `GraphPaintContext` constructors now require `focusVisible`.
- `PaintCanvas.drawText` implementations and `drawSpan` overrides now take a fifth argument, `shadow`.
- `CustomInputHandler.onKeyDown` now receives a `KeyModifiers` bitmask.
- `charTyped` and `onCharTyped` now receive `int` code points.
- `CustomInputHandler.onMouseUp` now receives an `inside` flag.
- `DragHandler.end` now receives a drop target that may be `null`.
- Button colors and the invalid border color moved to `UiTheme`.
- `UiStyle` background color getters gained a `Color` suffix.
- `UiStyle.Builder` color setters, `ProgressBar.fillColor` and `NumberField.invalidBorderColor` now accept nullable `Integer` values.
- Public animation types moved from `dev.aika.guil.ui.animation` to `dev.aika.guil.ui`.
- `Track` and `VisualMotion` are no longer public.
- `UiRuntime.setViewport` was renamed to `viewport`.
- `UiNode.setChildren` was renamed to `replaceChildren`.
- `CustomNode.onPaint` was renamed to `painter`.
- `AnimatedDouble.setTarget` was renamed to `animateTo`.
- `AnimatedOverlay.setOpen` was renamed to `open` and now returns the overlay.
- The `TextArea` constructor is no longer public.
- `Tabs.Tab.label()` now returns `TextContent`.
- `Ui.button`, `Ui.checkbox` and `Ui.collapsible` now accept `TextContent` in place of separate `RichText` and `HostText` overloads.
- `Dropdown.button()` and `CycleButton.button()` now return `IndicatorButton`.

## [0.3.0] - 2026-12-13

### Added

- The optional [`guil-graph`](docs/graph.md) node editor supports dragging, folding, custom ports and controls, context menus and atomic rewiring.
- `UiNode` supports independently scoped subtrees, popups at the pointer and custom scale origins.
- `PaintCanvas` supports polylines and subtree painting hooks. `DragHandler` supports drop targets, capture loss and Escape cancellation.
- Themes can read slider thumb and checkbox indicator bounds and paint text field backgrounds and borders independently.
- `capturesTextInput()` lets hosts avoid shortcut conflicts during text editing.
- Illustrated bilingual guides for [layout](docs/layout.md), [UI](docs/ui.md) and [Minecraft](docs/minecraft.md).

### Changed

- `HostTextNode` and `TextNode` reuse text measurements across width constraints.

### Fixed

- Nodes detached during mounting no longer attach further bindings or children.
- Retrying a failed text wrap no longer reuses results for a different width.

## [0.2.0] - 2026-12-11

### Added

- `guil-layout` provides Flexbox, CSS Grid and Block layout for Java 17 with custom measurement and incremental layout.
- `guil-ui` provides reactive state, controls, CSS styling, themes, overlays and animations.
- Java2D, WebAssembly and Minecraft Fabric 1.20.1 examples, including inventory slot binding and EMI panel exclusions.

[Unreleased]: https://github.com/gizmo-ds/guil/compare/0.5.0...HEAD
[0.5.0]: https://github.com/gizmo-ds/guil/compare/0.4.0...0.5.0
[0.4.0]: https://github.com/gizmo-ds/guil/compare/0.3.0...0.4.0
[0.3.0]: https://github.com/gizmo-ds/guil/compare/0.2.0...0.3.0
[0.2.0]: https://github.com/gizmo-ds/guil/tree/0.2.0
