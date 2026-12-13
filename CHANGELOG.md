# Gizmo's UI Library · Changelog

[Back to README](README.md) · English | [简体中文](CHANGELOG.zh-CN.md)

All notable changes to GUIL are documented here.
The format follows [Keep a Changelog 1.1.0](https://keepachangelog.com/en/1.1.0/).
GUIL has not declared adherence to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added

- [UI themes](docs/ui.md#apply-a-theme) can set editor text and caret colors and scrollbar thickness. Custom painters can read each progress bar's explicit `fillColor()`.
- [Graph editor themes](docs/graph.md#theme-an-editor) customize each view's canvas, cards, ports, spacing and wires. Try outlined orthogonal connections in **UI → Themed Graph**.
- `Tabs` shows left and right arrows when labels overflow. The arrows scroll the strip without changing the selection. Selecting a tab brings its label into view, and Home or End reveals the first or last tab even if it’s already selected. Themes can customize the buttons with `tabArrowWidth` and `tabArrowPainter`.

## [0.3.0] - 2026-12-13

### Added

- The optional [`dev.aika.guil:guil-graph`](docs/graph.md) module adds a node editor with draggable and collapsible nodes (including title-only collapse), header icons, custom ports and controls, context menus, customizable input, and a graph model with atomic rewiring. Try **UI → Node Graph** in the Fabric example.
- `UiNode.showPopup` mounts a scoped `Element` at the pointer and adjusts placement near viewport edges.
- `PaintCanvas.strokePolyline` draws connected segments with a rectangle fallback. `UiNode.DragHandler` can receive the drop target, handle capture loss and opt into Escape cancellation.
- `UiNode.transformOrigin(x, y)` sets the visual scale origin. Use `(0.5, 1)` to keep the bottom center fixed.
- `UiNode.mount(Element)` appends a subtree with its own scope and returns its root. A failed mount cleans up the new scope and removes the failed child.
- Paint backends can wrap selected subtrees with `PaintCanvas.interceptsSubtree` and `PaintCanvas.paintSubtree` for effects such as offscreen rendering.
- Theme painters can position artwork using `Slider.thumbBounds()` and `Checkbox.indicatorBounds()`.
- `UiTheme.Builder.textFieldSurfacePainter` lets themes draw a text field’s background and border while keeping the built-in text, selection and caret.
- `UiRuntime.capturesTextInput()` lets hosts suppress shortcuts while a text editor has focus. Custom editors can opt in through `CustomInputHandler.capturesTextInput`.
- Illustrated [layout](docs/layout.md), [UI](docs/ui.md) and [Minecraft](docs/minecraft.md) guides with Java examples and in-game screenshots.

### Changed

- `HostTextNode` and `TextNode` reuse text measurements when layout alternates between unconstrained and fixed widths, reducing calls to the host font engine.

### Fixed

- If a binding detaches a node during mounting, GUIL stops attaching bindings and children to that node.
- Retrying a failed text wrap no longer reuses lines measured for a different width.

## [0.2.0] - 2026-12-11

**`0.2.0` was the first public release of GUIL.** The earlier port of Taffy `0.12.2` used version `0.1.0` and was never released. We chose `0.2.0` to distinguish the new port of Taffy `0.16.1+` from the earlier one.

### Added

- `dev.aika.guil:guil-layout` provides Flexbox, CSS Grid and Block layout for Java 17, with custom content measurement and incremental layout.
- `dev.aika.guil:guil-ui` provides reactive state, built-in controls, CSS styling, themes, overlays and animations.
- Java2D, WebAssembly and Minecraft Fabric 1.20.1 examples show how to integrate GUIL. The Fabric example includes inventory slot binding and EMI panel exclusions.

[Unreleased]: https://github.com/gizmo-ds/guil/compare/0.3.0...HEAD
[0.3.0]: https://github.com/gizmo-ds/guil/compare/0.2.0...0.3.0
[0.2.0]: https://github.com/gizmo-ds/guil/tree/0.2.0
