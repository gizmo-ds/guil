# Gizmo's UI Library · Changelog

[Back to README](README.md) · English | [简体中文](CHANGELOG.zh-CN.md)

All notable changes to GUIL are documented here.
The format follows [Keep a Changelog 1.1.0](https://keepachangelog.com/en/1.1.0/).
GUIL follows [Semantic Versioning](https://semver.org/spec/v2.0.0.html). Before `1.0.0`, releases may introduce breaking changes to the public API.

## [Unreleased]

### Added

- The [CSS subset](docs/ui.md#css-subset) adds attribute, sibling and structural selectors, `::part`, logical and viewport lengths, `@media`, box and text styling, transitions and keyframes. Use `CssParser.onDiagnostic(...)` for source locations.
- Compose sheets with `CssStyleSheet.combine(...)`, switch theme and sheet together via `UiRuntime.applyTheme(...)`, batch inline variables with `UiNode.variables(...)`, inspect provenance via `ComputedStyle`, and register typed `CssProperty<T>` extensions.
- Inspect global and local stylesheets with `runtime.styleSheet()` and `node.styleSheet()`.
- Query a node's CSS identity with `id()`, `styleType()`, `hasClass(name)` and `classes()`.
- Controls add form states (`readOnly`, `validator`/`valid`, `Checkbox.indeterminate`), `surfacePainter` / `overlayPainter` / `PaintContext.paintCssBox(...)`, and custom painted `StylePart` handles (`createPart`, `partHandle`).
- Read a painted part's focus state with `focused()` and `focusVisible()`.
- Hosts can select fonts from `TextSpan.fontFamily()` and `fontWeight()`, implement `PaintCanvas` opacity layers for group compositing, and provide native rich-text layout via `HostTextLayoutEngine`, `InlineContent` and `ResolvedText` (with `onRunClick`).
- The optional [`guil-markdown`](docs/markdown.md) module parses and renders Markdown as GUIL nodes, including on-demand virtualized block rendering (`Markdown.renderVirtual(...)` and `MarkdownRenderer.renderVirtual(...)` with `estimateBlockHeight` and `BlockId` hooks).
- Right-to-left (RTL) layout and UI support spans controls, scrolling, text editing, anchored overlays and `guil-markdown`, including host default direction (`UiHost.defaultDirection()`), physical text alignments (`TextHorizontalAlign.LEFT` / `RIGHT`) and custom bidi line geometry (`TextMeasurer.layoutLine()`, `VisualTextLineLayout`).
- [Responsive layout](docs/ui.md#responsive-layout) builders `Ui.responsive(size -> ...)` (width and height) and `Ui.responsiveWidth(width -> ...)` (width only, content-sized height) rebuild subtrees when available size changes.
- `Ui.variableVirtualList(...)` provides variable-height virtual lists with scroll anchoring and `stickToBottom(boolean)`.
- [`Ui.split(...)`](docs/ui.md#split-panes) lets users resize side-by-side or stacked panes by dragging the divider or using the keyboard.
- [`Ui.infiniteCanvas(...)`](docs/ui.md#infinite-canvas) supports panning, pointer-centered zoom and optional two-dimensional virtualization.
- [Graph editors](docs/graph.md#virtualize-cards) can opt into card virtualization with `GraphEditor.builder(graph).virtualize(maxWidth, maxHeight)`.
- Horizontal `ScrollView` supports `verticalWheelAsHorizontal` and `reserveHorizontalScrollbar`.
- `UiNode.cursorResolver(...)` resolves hover cursors by pointer coordinates.
- Update semantic text in place with `TextNode.inlineContent(...)` or bind it to state with `Ui.inlineText(state, formatter)`.
- `TextNode.runIndexAt(x, y)` and `HostTextNode.runIndexAt(x, y)` return the source run index used by `onRunClick`.
- `UiNode.nanoTime()` reads the bound host clock.

### Fixed

- `TextNode` and `HostTextNode` measure wrapped lines using content width so padding and borders no longer clip text in Markdown tables and other layouts.
- `TextNode` uses consistent multiline heights for layout, painting and run hit testing with custom or fractional line heights.
- `UiRuntime.advanceAnimations()` no longer crashes when an exiting overlay closes another overlay.
- `VirtualList` keeps its state consistent when a row updater throws.
- `GraphEditor` uses the host clock for double-click timing and ignores missing or `TITLE_ONLY` collapsed sockets when drawing preview wires.

### Breaking changes

- [CSS styles](docs/ui.md#css-styles) now resolve per property on mounted nodes. Attach sheets with `styleSheet(...)` instead of `styleFor(...)`. `UiStyle` removes `hoverBackgroundColor`, `pressedBackgroundColor`, `disabledBackgroundColor` and `disabledTextColor` — use pseudo-classes for state colors and `::placeholder` for editor hints. `CssParser.register` now takes a `CssProperty<?>` and `parseDeclarations(String)` returns `List<CssDeclaration>`. Sheets support inherited variables and semantic Markdown selectors.
- Controls, Markdown and the graph editor no longer ship a default skin. Set foreground and surface colors together, style control parts and states, and supply any custom painters explicitly. `GraphTheme.titleColor()`, `labelColor()` and `textShadow()` now return nullable `Integer` / `Boolean` (`null` to inherit). See [migration](docs/ui.md#unstyled-controls).
- CSS parsing now recovers from invalid input by default. Use `new CssParser().strict(true)` to fail fast. CSS hex alpha comes **last** (`#RRGGBBAA`); Java colors remain `0xAARRGGBB`.
- `TextEditor.placeholder()`, `NodeType.title()`, `Port.label()` and `Parameter.label()` return `TextContent`. Pass these values directly to `Ui.text` or `Ui.button`. String inputs remain supported.
- `TextHorizontalAlign` adds `LEFT` and `RIGHT`. Before recompiling, update `switch` expressions that cover only the original three values to handle both new constants or add a `default` branch. `HostTextNode` still passes only `START` (left), `CENTER`, or `END` (right) to `HostText.paint`.
- `TextNode.scale` and `HostTextNode.scale` now take `float` values; use `scale(1.25f)` instead of `scale(1.25)`.
- `UiTheme.textAreaPainter()` now replaces full `TextArea` rendering like `textFieldPainter()`; use `textAreaSurfacePainter()` to paint only the background and border.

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

- `PaintContext` and `GraphPaintContext` require the full constructor, including `focusVisible`.
- Hosts must implement five-argument `PaintCanvas.drawText` with `shadow`. Custom `drawSpan` overrides also need five arguments.
- `CustomInputHandler.onKeyDown` takes a `KeyModifiers` bitmask. `charTyped` and `onCharTyped` take `int` code points.
- `CustomInputHandler.onMouseUp` callbacks must accept `inside`. `DragHandler.end` must accept a drop target that may be `null`.
- Read button and invalid border colors from `UiTheme`. `UiStyle` background getters are renamed to `*BackgroundColor()`, and `UiStyle.Builder` color setters, `ProgressBar.fillColor` and `NumberField.invalidBorderColor` accept nullable `Integer` to clear overrides.
- Animation types (`AnimatedDouble`, `Easing`, `Keyframes`, `Motion`, `Presence`, `Transition`, `UiState`, `Visual`) moved from `dev.aika.guil.ui.animation` into `dev.aika.guil.ui`. `Track` (`MotionTrack`) and `VisualMotion` are no longer public.
- Renamed `UiRuntime.setViewport` to `viewport`, `UiNode.setChildren` to `replaceChildren`, `CustomNode.onPaint` to `painter`, `AnimatedDouble.setTarget` to `animateTo`, and `AnimatedOverlay.setOpen` to chainable `open`.
- Construct `TextArea` via `Ui.textArea(...)`; its constructor is no longer public.
- `Tabs.Tab.label()` returns `TextContent`, and `Ui.button`, `Ui.checkbox` and `Ui.collapsible` unify `RichText` / `HostText` overloads on `TextContent`.
- `Dropdown.button()` and `CycleButton.button()` return `IndicatorButton` (exposing `indicatorBounds()`).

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

**First public release.** The earlier `0.1.0` port of Taffy `0.12.2` was never released. This version is based on Taffy `0.16.1+`.

### Added

- `guil-layout` provides Flexbox, CSS Grid and Block layout for Java 17 with custom measurement and incremental layout.
- `guil-ui` provides reactive state, controls, CSS styling, themes, overlays and animations.
- Java2D, WebAssembly and Minecraft Fabric 1.20.1 examples, including inventory slot binding and EMI panel exclusions.

[Unreleased]: https://github.com/gizmo-ds/guil/compare/0.4.0...HEAD
[0.4.0]: https://github.com/gizmo-ds/guil/compare/0.3.0...0.4.0
[0.3.0]: https://github.com/gizmo-ds/guil/compare/0.2.0...0.3.0
[0.2.0]: https://github.com/gizmo-ds/guil/tree/0.2.0
