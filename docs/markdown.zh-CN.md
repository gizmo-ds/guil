# Gizmo's UI Library · Markdown

[返回首页](../README.zh-CN.md) · [English](markdown.md) | 简体中文 · [UI 运行时](ui.zh-CN.md)

[快速上手](#快速上手) · [语法](#语法) · [表格](#表格) · [主题](#主题) · [自定义渲染](#自定义渲染) · [长文档](#长文档)

`guil-markdown` 将 Markdown 子集解析为不可变的 `MarkdownDocument`，并渲染为 GUIL 节点。在当前仓库中添加 `implementation(project(":guil-markdown"))` 即可使用。

## 快速上手

一次性渲染调用 `Markdown.render(source)`；反复打开同一页面建议缓存 `Markdown.parse(source)` 并在每次挂载时重新渲染。`host` 见[接入宿主](ui.zh-CN.md#接入宿主)。

````java
import dev.aika.guil.markdown.Markdown;
import dev.aika.guil.ui.*;

var guide = Markdown.parse("""
    # Project summary
    - **3** `source_files`
    - **2** `test_files`

    > See [Overview](page:overview) for details.

    ```sh
    ./gradlew test
    ```
    """);

Element page = scope -> Ui.scroll(Markdown.render(guide))
    .style(s -> s.fill().padding(8).backgroundColor(0xFF18212C));
var runtime = new UiRuntime(page, host, 320, 120);
````

![项目概览的等宽字体布局示例，包含文件数量、链接和命令](images/markdown.svg)

超出宽度的代码块和表格独立横向滚动，不影响外层页面的垂直滚轮滚动。渲染结果继承布局方向（`Direction.RTL` 下引用、列表和表格自动镜像，围栏代码块保持 LTR）。

## 语法

- **块级：** 标题（`#`–`######`）、段落、强制换行（行尾双空格或 `\`）、分隔线（`---`、`***`、`___`）、引用（每行写 `>`）、围栏代码块（`` ``` `` 或 `~~~`）、管道表格。
- **列表：** 无序列表（`-`、`*`、`+`）、有序列表（`1.`）及只读任务项（`- [ ]`、`- [x]`、`- [X]`）。续行和子列表需缩进到正文列。
- **行内：** `**粗体**`、`*斜体*`、`~~删除线~~`、`` `行内代码` ``、反斜杠转义、链接 `[文字](目标)` 与图片 `![说明](目标)`（含空格的目标用 `<...>` 包裹）。

与 CommonMark / GFM 的主要限制：

- 不支持原始 HTML、HTML 实体、自动链接、引用式链接、链接标题、Setext 标题和四空格缩进代码块。
- 强调仅识别 `*` / `**`（`_` 原样保留，避免误伤标识符）；删除线仅识别 `~~`。
- 不支持引用和列表的懒惰续行；表格每行至少包含一个 `|`。
- 默认渲染器中链接不可点击、图片仅显示替代文本（空替代文本的独立图片会被跳过）。原始目标保留在 AST 中供[自定义渲染](#自定义渲染)使用。

## 表格

```markdown
| Module | Status | Tests | Details |
| :--- | :---: | ---: | --- |
| `parser` | Ready | 24 | [Syntax](page:syntax) |
| `renderer` | Draft | 8 | [Layout](page:layout) |
```

![同一张表在窄视口下滚到最左和最右的效果](images/markdown-table.svg)

列宽按内容自适应，长文本在 `tableCellMaxWidth` 内换行（默认 `240` 逻辑像素，含内边距与边框），超出容器时横向滚动。小于 `13` 的正数按 `13` 处理，扣除内边距与边框后至少留出 `1` 个逻辑像素用于排版。未指定对齐的列（`---`）使用 `START`（RTL 下靠右），显式 `:---` / `---:` 保持物理 `LEFT` / `RIGHT`。

## 主题

用 `MarkdownTheme.builder()` 定制样式，或用 `theme.toBuilder()` 基于已有主题派生。

```java
import dev.aika.guil.markdown.MarkdownRenderer;
import dev.aika.guil.markdown.MarkdownTheme;

var theme = MarkdownTheme.builder()
    .blockGap(8)
    .headingColor(0xFF55AAFF)
    .headingScale(1, 2).headingScale(2, 2) // 点阵字体建议使用整数倍率
    .bulletMarker("•").taskMarkers("□", "■")
    .tableCellMaxWidth(180)
    .tableBorderColor(0xFF52647A)
    .tableHeaderBackground(0xFF263649)
    .build();

var content = new MarkdownRenderer(theme).render(guide);
```

- `headingScale(level, scale)` 设置单级标题（`1`–`6`）；单参数 `headingScale(scale)` 从 H1 线性插值到 H6 的 `1`。倍率大于 `1` 时需要 `PaintCanvas.supportsTransforms()`。
- `bulletMarker` 和 `taskMarkers(unchecked, checked)` 默认为 `•`、`☐`、`☑`。

## 自定义渲染

继承 `MarkdownRenderer` 接入交互或宿主节点：

- **可点击链接：** 覆写 `renderText(content, headingLevel)` 并调用 `forEachSpan(content, headingLevel, (span, target) -> ...)`；非链接片段的 `target` 为 `null`。
- **图片 / 自定义块：** 覆写 `renderBlock(block)` 替换 `MarkdownBlock.Image` 等块，返回 `null` 则跳过。
- **自定义单元格对齐：** 若覆写 `renderText` 返回自定义节点，同时覆写 `renderTableCell(content, alignment)` 处理对齐。
- **自定义列表标记：** 覆写 `renderListMarker(list, index)`（`index` 为从零开始的条目下标，`list.tasks().get(index)` 返回任务状态）：

```java
import dev.aika.guil.Align;
import dev.aika.guil.markdown.MarkdownBlock.ListBlock;

var renderer = new MarkdownRenderer(theme) {
    @Override protected UiNode renderListMarker(ListBlock list, int index) {
        Boolean checked = list.tasks().get(index);
        if (checked == null || list.start() != null) return super.renderListMarker(list, index);
        int color = 0xFF80CFFF;
        return Ui.spacer(5).style(s -> s.justifySelf(Align.END).marginTop(2)
            .border(1).borderColor(color).backgroundColor(checked ? color : 0));
    }
};
```

## 长文档

长文档可用 `Markdown.renderVirtual(guide)`（也支持直接传字符串，或通过 `renderer.renderVirtual(...)` 调用）按需挂载顶层块。它无需 `UiScope`，可以直接在响应式构建器和事件回调中使用。请为返回的垂直 `ScrollView` 限定高度。

```java
var reader = Markdown.renderVirtual(guide)
    .style(s -> s.fill().padding(8));
```

自定义渲染器中，块滚出后再次进入视口会重新构建。需要保留的交互状态请存在节点外，并用 `MarkdownRenderer.BlockId` 关联：

```java
var renderer = new MarkdownRenderer(theme) {
    private final java.util.Set<BlockId> opened = new java.util.HashSet<>();

    @Override protected int estimateBlockHeight(MarkdownBlock block, BlockId id) {
        return block instanceof MarkdownBlock.Image ? 36 : super.estimateBlockHeight(block, id);
    }

    @Override protected UiNode renderBlock(MarkdownBlock block, BlockId id) {
        if (!(block instanceof MarkdownBlock.Image image)) return super.renderBlock(block, id);
        var label = Ui.text(opened.contains(id) ? image.target() : image.alt());
        return Ui.button(label).style(s -> s.height(36)).onClick(() -> {
            opened.add(id);
            label.text(image.target());
        });
    }
};
```

- `estimateBlockHeight(block, id)` 返回不含 `blockGap` 的正整数像素预估高度（默认 `16`）。
- `renderBlock(block, id)` 默认委托给 `renderBlock(block)`。每次 `renderVirtual` 调用为每个顶层块分配独立的 `BlockId`（重新挂载时保持不变，`id.index()` 为从零开始的块序号）。
