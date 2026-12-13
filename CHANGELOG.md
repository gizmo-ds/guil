# Gizmo's UI Library · Changelog

[Back to README](README.md) · English | [简体中文](CHANGELOG.zh-CN.md)

All notable changes to GUIL are documented here.
The format follows [Keep a Changelog 1.1.0](https://keepachangelog.com/en/1.1.0/).
GUIL follows [Semantic Versioning](https://semver.org/spec/v2.0.0.html). Before `1.0.0`, releases may introduce breaking changes to the public API.

## [Unreleased]

### Added

- `Tabs` supports icons, configurable spacing and overflow scrolling. The selected tab scrolls into view. Only user-initiated changes emit `Feedback.TAB_SELECT`.
- [UI themes](docs/ui.md#apply-a-theme) can style editor text, carets, invalid borders, scrollbar thickness and tab arrows. Size changes trigger layout updates.
- Each [graph editor](docs/graph.md#theme-an-editor) can have its own theme and wire styles.
- `cursorAt(x, y)` reports hover and drag cursors. `focusVisible()` indicates when to show keyboard focus. `keyDown(key)` sends an unmodified key.
- `isMounted(node)` checks node ownership. `scrollIntoView(node)` and `focusAndReveal(node)` support nested views and variable-height rows.
- `ProgressBar.fillColor()` exposes the explicitly set fill color.

### Changed

- `Dropdown` and `CycleButton` draw customizable indicators separately from labels.

### Breaking changes

- `PaintContext` and `GraphPaintContext` require the full constructor, including `focusVisible`.
- Hosts must implement five-argument `PaintCanvas.drawText` with `shadow`. Custom `drawSpan` overrides also need five arguments.
- `CustomInputHandler.onKeyDown` takes a `KeyModifiers` bitmask. `charTyped` and `onCharTyped` take `int` code points.
- `CustomInputHandler.onMouseUp` callbacks must accept `inside`. `DragHandler.end` must accept a drop target that may be `null`.
- Read button and invalid border colors from `UiTheme`. `NumberField.invalidBorderColor` now takes `Integer`.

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

[Unreleased]: https://github.com/gizmo-ds/guil/compare/0.3.0...HEAD
[0.3.0]: https://github.com/gizmo-ds/guil/compare/0.2.0...0.3.0
[0.2.0]: https://github.com/gizmo-ds/guil/tree/0.2.0
