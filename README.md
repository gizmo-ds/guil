# GUIL

**GUIL** (`dev.aika:guil`) is a pure Java 17 UI layout engine implementing Flexbox, CSS Grid, Block, and Measured Leaf layout, ported from Rust [Taffy](https://github.com/DioxusLabs/taffy) `v0.12.2` (commit `bb351fcc056c93dbb967292acc4242a5d1c46b3c`, Cargo features `std,taffy_tree,flexbox,grid,block_layout,calc,content_size`).

## Installation

Publish or depend on `dev.aika:guil:1.0.0-SNAPSHOT` (Java 17+):

```kotlin
repositories {
    mavenLocal()
    mavenCentral()
}

dependencies {
    implementation("dev.aika:guil:1.0.0-SNAPSHOT")
}
```

## Quick Start

### 1. Flexbox Row Layout

```java
var first = Node.leaf().size(100, 50);
var second = Node.leaf().size(100, 50);
var root = Node.row(first, second).gap(10);

root.computeLayout(800, 600);

// second.layout().x() == 110
// root.layout().width() == 210, root.layout().height() == 50
```

### 2. CSS Grid Layout

```java
var sidebar = Node.leaf().height(40);
var content = Node.leaf().height(40);
var grid = Node.grid(sidebar, content)
        .columnTracks(Track.px(240), Track.fr(1))
        .gapX(12)
        .width(600);

grid.computeLayout(600, 400);

// content.layout().x() == 252, content.layout().width() == 348
```

### 3. Measured Leaf & Invalidation

```java
var text = new StringBuilder("Hi");
var label = Node.leaf(input -> {
    var width = input.availableWidth();
    int perLine = Math.max(1, text.length());
    if (width instanceof AvailableSpace.Definite finite) {
        perLine = Math.max(1, (int) (finite.value() / 10));
    } else if (width == AvailableSpace.Intrinsic.MIN_CONTENT) {
        perLine = 1;
    }
    int lines = Math.max(1, (int) Math.ceil((double) text.length() / perLine));
    return new Size(Math.min(text.length(), perLine) * 10, lines * 20);
}).padding(0, 8);
var root = Node.column(label).width(60);

root.computeLayout(AvailableSpace.available(60), AvailableSpace.maxContent());
// label.layout().height() == 20, label.layout().width() == 60

text.replace(0, text.length(), "Hello GUIL");
label.invalidateMeasure();
root.computeLayout(AvailableSpace.available(60), AvailableSpace.maxContent());
// label.layout().height() == 60, label.layout().width() == 60
```

## Core Concepts

- **Layout Constraints**: `computeLayout(width, height)` or `computeLayout(AvailableSpace, AvailableSpace)` with `AvailableSpace.available(px)`, `AvailableSpace.minContent()`, and `AvailableSpace.maxContent()`.
- **Measurement**: Leaf nodes can supply a `Measure` callback receiving `MeasureInput` (`knownWidth`, `knownHeight`, `availableWidth`, `availableHeight`). Call `node.invalidateMeasure()` when external measured state changes.
- **Snapshot Lifecycle**: `computeLayout(...)` computes and caches layout results on each `Node`. Read rounded coordinates with `node.layout()`, unrounded coordinates with `node.unroundedLayout()`, and track incremental layout updates via `node.layoutRevision()`.

## Taffy Parity & Test Generation

GUIL's test suite includes 4,416 offline generated layout cases ported from Taffy `v0.12.2` across 7 groups:

| Group | Cases |
| --- | ---: |
| `leaf` | 56 |
| `flex` | 2,252 |
| `block` | 868 |
| `grid` | 1,132 |
| `blockflex` | 28 |
| `blockgrid` | 56 |
| `gridflex` | 24 |
| **Total** | **4,416** |

Excluded upstream fixture groups:
- `float` (CSS floats are outside GUIL's layout scope)
- `serde` (serialization fixtures are not layout engine tests)

To regenerate the offline JSON fixtures from a local Taffy `v0.12.2` checkout:

```bash
./gradlew generateLayoutTests -PtaffyReferenceDir=/path/to/taffy
```

## Verification

Run the full build, tests, Javadoc check, and local Maven publish:

```bash
./gradlew clean check javadoc publishToMavenLocal --offline
```

Verify the standalone consumer project against the published `mavenLocal()` artifact:

```bash
./gradlew -p ci/consumer check --offline
```

## Benchmarks

Run JMH benchmarks (`-wi 3 -i 5 -f 1 -prof gc`):

```bash
./gradlew jmh --offline
```

Measured on JDK `17.0.21+9` (OpenJDK 64-Bit Server VM) with JMH `1.37`:

| Benchmark | Mode | Score (`us/op`) | `gc.alloc.rate.norm` (`B/op`) |
| --- | --- | ---: | ---: |
| `GuilLayoutBenchmark.buildTree` | `avgt` | `16.896 ± 1.872` | `159840.020 ± 0.002` |
| `GuilLayoutBenchmark.firstLayout` | `avgt` | `937.769 ± 41.910` | `2404048.569 ± 0.026` |
| `GuilLayoutBenchmark.relayoutUnchanged` | `avgt` | `0.040 ± 0.002` | `79952.009 ± 0.001` |
| `GuilLayoutBenchmark.relayoutSingleLeafDirty` | `avgt` | `781.270 ± 19.383` | `2161564.476 ± 0.235` |
