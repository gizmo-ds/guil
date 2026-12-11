# Changelog

All notable changes to Gizmo's UI Library will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and version numbers follow [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [0.2.0] - 2026-12-11

### Added

- A standalone Java 17 layout engine for Flexbox, CSS Grid, and Block layout, with custom measurement, incremental relayout, and resolved Grid geometry.
- A host-independent UI runtime with reactive state, CSS styling, theme overrides for subtrees, and controls including dropdowns, tabs, progress bars, and multiline text fields.
- Tween, spring, and keyframe animations, plus animated modal entry and exit, anchored overlays, and delayed tooltips.
- A Minecraft Fabric 1.20.1 adapter for standalone and inventory screens, with native text and button skins, slot alignment, and panel exclusion rectangles. The examples also include an EMI integration, a Java2D host, and a WebAssembly host.

### Changed

- Maven artifacts now use the `dev.aika.guil` group. Update dependencies to `dev.aika.guil:guil-layout:0.2.0` or `dev.aika.guil:guil-ui:0.2.0`.
- Layout behavior is aligned with Taffy `6d53ad8f`, with 6,604 generated test cases covering Flexbox, Grid, Block, containment, text direction, and box sizing.
- Nodes now default to `Position.STATIC`. Use relative positioning to apply insets or establish a containing block for absolute descendants. Fixed nodes are positioned relative to the viewport.
- Use `UiScope.state(...)` in place of `useState(...)`. Derived values are read-only, and two-way bindings still require mutable `State`.

### Fixed

- Corrected pixel rounding in nested layouts, intrinsic Grid sizing, and Flexbox measurement reuse during relayout.
- Corrected UI clipping and pointer dispatch, including hit testing for out-of-flow nodes and input release when modals exit.

[Unreleased]: https://github.com/gizmo-ds/guil/compare/0.2.0...main
[0.2.0]: https://github.com/gizmo-ds/guil/tree/0.2.0
