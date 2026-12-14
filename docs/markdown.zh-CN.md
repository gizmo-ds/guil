# Gizmo's UI Library · Markdown

[返回首页](../README.zh-CN.md) · [English](markdown.md) | 简体中文 · [UI 运行时](ui.zh-CN.md)

`guil-markdown` 将 Markdown 子集解析为不可变的 `MarkdownDocument`，并渲染为普通 GUIL 节点。在本仓库中添加 `implementation(project(":guil-markdown"))` 即可同时引入 `guil-ui` 和 `guil-layout`。

## 快速上手

一次性渲染可直接调用 `Markdown.render(source)`；反复打开同一页面时，建议缓存 `Markdown.parse(source)` 的结果，每次挂载时重新创建节点。下例的 `host` 见[接入宿主](ui.zh-CN.md#接入宿主)，页面关闭时调用 `runtime.close()`。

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

正文会随视口宽度自动换行。超出宽度的代码块和表格可独立横向滚动，且不会截断外层页面的垂直滚轮滚动。

## 支持的语法

- **块级元素：** 标题（`#`–`######`）、段落、强制换行（行尾两个空格或 `\`）、分隔线（`---`、`***`、`___`）、引用（每行加 `>`）、围栏代码块（`` ``` `` 或 `~~~`）、管道表格。
- **列表与任务列表：** 无序列表（`-`、`*`、`+`）、有序列表（`1.`）以及 `- [ ]`、`- [x]`、`- [X]` 只读任务复选框（`ListBlock.tasks()` 记录从零开始的条目下标及勾选状态）。续行和子列表需缩进到正文列。
- **行内元素：** `**粗体**`、`*斜体*`、`~~删除线~~`、`` `行内代码` ``、反斜杠转义、链接 `[文字](目标)` 与图片 `![说明](目标)`。含空格的目标用尖括号包裹（`<...>`）。

默认渲染器中，链接不可点击，图片仅显示替代文本（替代文本为空的独立图片会被跳过）。文档仍保留所有链接和图片目标，供[自定义渲染](#自定义渲染)使用。

### 与 CommonMark / GFM 的主要差异

- **不支持：** Setext 标题、四空格缩进代码块、引用式链接、链接标题、自动链接（`<https://...>` 或裸网址）、原始 HTML 与 HTML 实体。
- **强调与删除线：** 仅识别 `*` / `**`（下划线 `_` 原样保留，方便写标识符）；删除线只识别 `~~`。
- **无懒惰续行：** 引用的每一行都要写 `>`，列表续行需缩进到条目正文列。
- **表格与独立图片：** 表格每行至少需要一个 `|`；独占一行的图片会解析为独立块 `MarkdownBlock.Image`（并结束前方的表格），行内图片则解析为 `MarkdownInline.InlineImage`。
- **段内换行：** 软换行会合并为一个空格。

## 表格

```markdown
| Module | Status | Tests | Details |
| :--- | :---: | ---: | --- |
| `parser` | Ready | 24 | [Syntax](page:syntax) |
| `renderer` | Draft | 8 | [Layout](page:layout) |
```

![同一张表在窄视口下滚到最左和最右的效果](images/markdown-table.svg)

列宽按内容自适应，长文本在 `tableCellMaxWidth` 内换行（默认 `240` 逻辑像素，含内边距和边框）；总宽超出容器时横向滚动。`MarkdownBlock.Table.Alignment` 区分 `NONE`（`---`）、`LEFT`（`:---`）、`CENTER`（`:---:`）与 `RIGHT`（`---:`）。

## 主题

用 `MarkdownTheme.builder()` 定制间距、颜色、标题缩放、列表标记和表格样式，或用 `theme.toBuilder()` 基于已有主题派生。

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

- `headingScale(level, scale)` 单独设置某一级标题（`1`–`6`）；单参数 `headingScale(scale)` 从 H1 线性插值到 H6 的 `1`。大于 `1` 的倍率需要画布支持变换。
- `bulletMarker` 和 `taskMarkers(unchecked, checked)` 默认依次为 `•`、`☐`、`☑`；有序任务会在复选框前保留编号。

## 自定义渲染

继承 `MarkdownRenderer` 可接入交互或宿主节点：

- **可点击链接：** 覆写 `renderText(content, headingLevel)` 并调用 `forEachSpan(content, headingLevel, (span, target) -> ...)`。`forEachSpan` 会自动应用 `linkColor` 与下划线并传入链接目标（链接外为 `null`），命中检测和跳转由宿主处理。
- **自定义块 / 图片加载：** 覆写 `renderBlock(block)` 将 `MarkdownBlock.Image` 等块替换为自定义节点，返回 `null` 则跳过渲染。
- **自定义单元格对齐：** 若覆写的 `renderText` 返回了自定义文本节点，可同时覆写 `renderTableCell(content, alignment)` 处理列对齐。
- **自定义列表标记：** 覆写 `renderListMarker(list, index)` 返回整个标记单元格节点（`index` 为原始列表从零开始的下标）：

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
