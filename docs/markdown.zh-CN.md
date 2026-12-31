# Gizmo's UI Library · Markdown

[返回首页](../README.zh-CN.md) · [English](markdown.md) | 简体中文 · [UI 运行时](ui.zh-CN.md)

[快速上手](#快速上手) · [语法](#语法) · [表格](#表格) · [主题](#主题) · [自定义渲染](#自定义渲染) · [长文档](#长文档)

`guil-markdown` 将 Markdown 子集解析为不可变的 `MarkdownDocument`，并渲染为 GUIL 节点。按[安装说明](../README.zh-CN.md#安装)添加 `implementation("dev.aika.guil:guil-markdown:<version>")`，会传递引入同版本的 `guil-ui`。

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
    .style(s -> s.fill().padding(8))
    .styleSheet(GcssStyleSheet.parse("scroll { color: #edf3fa; background-color: #18212c; }"));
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

列宽默认按内容自适应，超出容器时横向滚动。设置 `tableCellMaxWidth` 让长文本换行，用 `tableCellPadding(vertical, horizontal)` 设置内边距，也可通过 GCSS 选中 `th` 和 `td`。未指定对齐的列（`---`）使用 `START`（RTL 下靠右），显式 `:---` / `---:` 保持物理 `LEFT` / `RIGHT`。

用 `markdown table { border-color: #444; }` 绘制外框和单元格分隔线。即使未指定颜色，`table-grid` 也会为每条线预留 1px。设置 `border-width: 0` 可取消外框及其留白，设置 `gap: 0` 可取消分隔线及其留白。

## 主题

派生主题时，传入 `null` 可清除颜色、背景色或单元格宽度限制，例如 `theme.toBuilder().codeColor(null).tableCellMaxWidth(null).build()`。

插图展示的是应用了样式的文档。渲染器不会安装配色方案或样式表。请根据页面背景选择前景色，按需为标题、代码、链接和表格设置外观。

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

`Markdown.render` 和 `Markdown.renderVirtual` 都提供 `markdown` 根节点和语义块类型：`h1`–`h6`、`p`、`blockquote`、`pre`、`table`、`ul`、`ol`、`li`。用[子树样式表](ui.zh-CN.md#gcss-样式)覆盖主题默认值。即使虚拟列表在块外包了一层行节点，后代选择器也能匹配。片段显式指定的颜色仍优先于块的文字颜色。

```java
content.styleSheet(GcssStyleSheet.parse("""
    markdown { --accent: #72d5ff; background: #18212c; color: white; }
    markdown strong { font-weight: bold; }
    markdown em { font-style: italic; }
    markdown del { text-decoration: line-through; }
    markdown a, markdown p code { color: var(--accent); }
    markdown a > strong { text-decoration: underline; }
    markdown h1 { color: var(--accent); }
    markdown blockquote { background-color: #243041; }
    markdown table { border-color: #444; }
    markdown table-grid { gap: 1px; border-width: 1px; }
    """));
```

行内的 `strong`、`em`、`del`、`a` 和 `code` 是语义元素，不是独立布局盒或指针目标。选择器按实际嵌套关系匹配：`a > strong` 匹配 `[**go**](page)`，但不匹配 `**[go](page)**`。变量和相对字号沿同一条链继承。用 `p code` 选中段落内的行内代码，用 `pre > code` 选中围栏代码块的内容。

默认主题不添加块间距、不放大标题，也不限制单元格宽度。未设置时，颜色读取方法和 `tableCellMaxWidth()` 均返回 `null`。

## 自定义渲染

继承 `MarkdownRenderer` 接入交互或宿主节点：

覆写 `renderText(MarkdownText)` 处理段落、标题与表格单元格。使用 `Ui.inlineText(text.content())` 可沿用内置排版，也可以传入 `HostTextLayoutEngine` 使用宿主原生文字。两种节点的 `runIndexAt` 和 `onRunClick` 都使用与 `MarkdownText.linkTarget` 一致的源 run 下标。命中查询返回 `-1` 时不要调用 `linkTarget`。以下示例由宿主提供排版引擎和链接安全策略：

```java
var renderer = new MarkdownRenderer(theme) {
    @Override protected UiNode renderText(MarkdownText text) {
        return Ui.hostText(text.content(), engine).wrap(true).scale(text.scale())
            .onRunClick(index -> {
                String target = text.linkTarget(index);
                if (target != null) openAllowedLink(target);
            });
    }
};
```

`text.content().runs()` 按源文字顺序排列。通过片段的 `elementIndex()` 查找 `elements()` 中的元素，再沿 `parentIndex()` 追溯嵌套关系（`-1` 表示所在块）。非链接片段的 `linkTarget(index)` 为 `null`。图片说明可继承外层链接，但图片资源地址及说明内部的链接都不会成为点击目标。请在打开前校验目标。

排版引擎接收 `ResolvedText` 和 `TextLayoutRequest`。使用各片段转换后的 `text()`、带样式的 `span()`、`style()` 和 `relativeScale()` 排版。返回的 `HostTextLayout` 应让 `size()`、`paint()` 和 `runIndexAt()` 共用同一份行布局。将视觉片段映射回 `sourceIndex()`；命中坐标以绘制区域左上角为原点，未命中返回 `-1`。节点负责裁剪与缩放。宽度单位为缩放前的像素（测量固有尺寸时可能为无穷大）；对齐为物理方向，即使在 RTL 下 `START` 也指左侧。

绘制时读取 `paint()` 收到的最新片段。颜色和文字装饰只更新 `paintRevision()`，不使几何缓存失效。字体和换行变化会更新 `metricsRevision()`，并使排版与命中缓存失效。修订号仅在节点内有效；还需考虑宽度、方向和对齐。宿主字体改变时请调用 `UiRuntime.invalidateTextMetrics()`。

- **图片 / 自定义块：** 覆写 `renderBlock(block)` 替换 `MarkdownBlock.Image` 等块，返回 `null` 则跳过。
- **自定义单元格对齐：** `TextNode` 和 `HostTextNode` 会自动获得列对齐方式。其他节点可覆写 `renderTableCell(MarkdownText, TextHorizontalAlign)` 处理对齐。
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
