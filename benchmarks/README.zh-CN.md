# Gizmo's UI Library — 布局基准测试

[English](README.md) | 简体中文 · [测试结果](../README.zh-CN.md#兼容性与基准测试)

在 Linux 上进入仓库根目录。需要 JDK 17（`PATH` 中有 `java` 和 `javac`）、Bash、curl 7.71+、GNU tar、`sha256sum` 和 Python 3.8+。

```sh
bash benchmarks/run.sh
```

脚本将当前检出的 `guil-layout` 源码与 [taffy-java](https://github.com/vfyjxf/taffy-java/tree/b27a968e014f65a7d6277f04aba5c2857cdc6a7d)、[Yoga](https://github.com/AppliedEnergistics/yoga/tree/6e419a3e407469e02fadbda6eb1ccce88b626318) 一起编译。[downloads.lock](downloads.lock) 固定了上游源码包和 Maven 依赖的下载地址与 SHA-256。下载文件缓存在 `benchmarks/build/downloads/`。对照测试独立于 Gradle 构建。

只验证布局时运行 `bash benchmarks/run.sh --verify-only`。完整测试结束后，可用 `python3 benchmarks/report.py benchmarks/build/results.json` 重新生成结果表。

## 各场景的计时范围

| [JMH 方法](src/cmp/Compare.java) | 计时内容 |
| --- | --- |
| `first` | 首次布局并读取根节点结果。JMH 在每次计时前建好新树。 |
| `changed` | 将第一张卡片的标题高度在 20 和 40 像素之间切换，标记该节点失效，重新布局并读取根节点结果。 |
| `cached` | 输入不变，仍调用根节点布局接口并读取结果。调用方不提前跳过。 |
| `build` | 构建节点、样式和测量回调，不执行布局。 |

`first` 的计时不含建树，但 GC 统计的分配量包含建树。`cached` 的耗时包含各引擎自己的缓存检查和后续处理。

## 布局校验

两组都使用 24 张卡片和模拟的标题尺寸。Grid 组有 133 个节点（1280 × 720）。Flexbox 组有 141 个节点（1280 × 960），共 8 行，每行 3 张卡片。Yoga 只参与 Flexbox 组。请在同一组、同一场景内比较各引擎。

启动 JMH 前，[Verify.java](src/cmp/Verify.java) 以 GUIL 为参照，逐个引擎核对 129 次布局（首次布局，随后交替执行 64 轮单叶重排和无变更调用）。校验内容包括每个节点取整后相对父节点的位置及尺寸，以及无变更时是否跳过标题测量。

## 测试环境

AMD Ryzen 7 5700X、Fedora Linux 45 x86-64、内核 `7.3.11-300.fc45.x86_64`、Temurin `17.0.21.1+2`、G1 GC。本次运行使用 `taskset -c 2,4,5,6 bash benchmarks/run.sh`。在其他机器上可省略 `taskset` 或调整 CPU 编号。

JMH 1.37 为每项测试启动 2 个 JVM，每个 JVM 使用 1 个工作线程和固定的 512 MiB 堆，预热 5 × 600 ms，测量 6 × 500 ms。[汇总脚本](report.py) 从原始 JSON 中读取 12 次迭代的平均耗时，取其中位数。`cached` 用 ns/op，其余场景用 µs/op。
