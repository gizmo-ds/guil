# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added

- Pure Java 17 library setup (`dev.aika:guil-layout:1.0.0-SNAPSHOT`, package `dev.aika.guil`) with Gradle Wrapper, Javadoc/sources JARs, and `maven-publish` support.
- Fluent `Node` tree API (`leaf`, `row`, `column`, `flex`, `grid`, `block`), single-parent tree ownership (`add`, `setChildren`, `remove`, `detach`, `moveTo`), immutable `Style` and `Style.Builder`, `Length` (including `calc`), `Align`, `Justify`, `Track`, `GridTemplate`, `GridPlacement`, `GridArea`, and `GridAutoFlow`.
- Layout engine ported from Rust Taffy `v0.12.2` (`bb351fcc056c93dbb967292acc4242a5d1c46b3c`): Flexbox, CSS Grid (named lines and areas, `repeat`/`auto-fill`/`auto-fit`, `minmax`, `fit-content`, `columns(int)`, and sparse occupancy fallback for large grids), Block layout, Measured Leaf layout, relative/absolute positioning, hidden subtrees, LTR/RTL direction inheritance, box model, overflow/scrollbar reservation, and pixel rounding (`LayoutOptions`).
- Incremental layout caching, custom `Measure` callbacks with `invalidateMeasure()`, transactional commit/rollback preserving published snapshots on failure, and per-node `layoutRevision()`.
- Offline `generateLayoutTests` task with 4,416 generated layout regression cases across 7 groups, hand-written regression suites, standalone `ci/consumer` verification project, JMH benchmarks (`jmh`), and `README.md` documentation.

[unreleased]: https://github.com/gizmo-ds/guil/commits/main
