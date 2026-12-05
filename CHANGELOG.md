# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added

- Zero-dependency pure Java 17 layout module (`dev.aika:guil-layout`, package `dev.aika.guil`) with Gradle Wrapper, Javadoc/sources JARs, and `maven-publish` support.
- Host-independent `dev.aika:guil-ui` module with retained rows, columns, scrollable viewports (`ScrollView`), single-line/multi-line/rich text (`TextNode`, `RichText`, `TextSpan`), themeable buttons, checkboxes, sliders, text fields, extensible `CustomNode` (custom measure/painter/layout bridge/input), `UiStyle`, `UiTheme`, dynamic child mutation, reactive `State<T>` bindings, and full pointer/scroll/keyboard/character input.
- Fluent `Node` tree API (`leaf`, `row`, `column`, `flex`, `grid`, `block`), single-parent tree ownership (`add`, `setChildren`, `remove`, `detach`, `moveTo`), dynamic `measure(...)`, `Rect` and `absoluteBounds()` / `absoluteX()` / `absoluteY()`, `MeasureInput` & `AvailableSpace` helper methods, immutable `LayoutStyle` and `LayoutStyle.Builder`, `Length` (including `calc`), `Align`, `Justify`, `Track`, `GridTemplate`, `GridPlacement`, `GridArea`, and `GridAutoFlow`.
- Layout engine ported from Rust Taffy `v0.12.2` (`bb351fcc056c93dbb967292acc4242a5d1c46b3c`): Flexbox, CSS Grid (named lines and areas, `repeat`/`auto-fill`/`auto-fit`, `minmax`, `fit-content`, `columns(int)`, and sparse occupancy fallback for large grids), Block layout, Measured Leaf layout, relative/absolute positioning, hidden subtrees, LTR/RTL direction inheritance, box model, overflow/scrollbar reservation, and pixel rounding (`LayoutOptions`).
- Incremental layout caching, custom `Measure` callbacks with `invalidateMeasure()`, transactional commit/rollback preserving published snapshots on failure, and per-node `layoutRevision()`.
- Offline `generateLayoutTests` task with 4,416 generated layout regression cases across 7 groups, hand-written regression suites, standalone `ci/consumer` verification project, JMH benchmarks (`jmh`), and `README.md` documentation.

[unreleased]: https://github.com/gizmo-ds/guil/commits/main
