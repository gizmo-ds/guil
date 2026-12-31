# Gizmo's UI Library — Layout benchmarks

English | [简体中文](README.zh-CN.md) · [Results](../README.md#compatibility-and-benchmarks)

Run from the repository root on Linux with JDK 17 (`java` and `javac` on `PATH`), Bash, curl 7.71+, GNU tar, `sha256sum` and Python 3.8+.

```sh
bash benchmarks/run.sh
```

The script compiles the current `guil-layout` sources alongside [taffy-java](https://github.com/vfyjxf/taffy-java/tree/b27a968e014f65a7d6277f04aba5c2857cdc6a7d) and [Yoga](https://github.com/AppliedEnergistics/yoga/tree/6e419a3e407469e02fadbda6eb1ccce88b626318). [downloads.lock](downloads.lock) pins the source archives and Maven dependencies by URL and SHA-256. Downloads are cached in `benchmarks/build/downloads/`. The comparison runs independently of Gradle.

To check the layouts without timing them, run `bash benchmarks/run.sh --verify-only`. To print the table again after a full run, use `python3 benchmarks/report.py benchmarks/build/results.json`.

## What each operation measures

| [JMH method](src/cmp/Compare.java) | Timed work |
| --- | --- |
| `first` | Lay out a fresh tree and read its root layout. JMH builds the tree before each timed invocation. |
| `changed` | Toggle the first card title between 20 and 40 px tall, invalidate it, run layout and read the root layout. |
| `cached` | Call the root layout API with identical inputs and read the root layout. The caller never skips the call. |
| `build` | Construct the nodes, styles and measurement callbacks without running layout. |

The GC profiler counts setup allocations for `first` even though timing excludes setup. The `cached` result includes each engine's own cache checks and any remaining work.

## Layout checks

All samples use 24 cards with synthetic title measurements. Grid uses 133 nodes at 1280 × 720. Flexbox uses 141 nodes at 1280 × 960, with eight rows of three cards. Yoga only participates in Flexbox. Compare engines within the same layout and operation.

Before JMH starts, [Verify.java](src/cmp/Verify.java) checks each engine against GUIL for 129 passes (one initial layout and 64 pairs of changed and unchanged calls). It compares every node's rounded parent-relative position and size and checks that unchanged calls skip title measurement.

## Reference environment

AMD Ryzen 7 5700X, Fedora Linux 45 x86-64, kernel `7.3.11-300.fc45.x86_64`, Temurin `17.0.21.1+2`, G1 GC. The reference run used `taskset -c 2,4,5,6 bash benchmarks/run.sh`. Omit `taskset` or adjust the CPU list on other machines.

JMH 1.37 runs one worker thread in each of two JVM forks with a fixed 512 MiB heap. Each fork warms up for 5 × 600 ms and measures for 6 × 500 ms. The [report](report.py) takes the median of the 12 iteration means from the raw JSON. It reports `cached` in ns/op and the other operations in µs/op.
