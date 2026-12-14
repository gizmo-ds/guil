# Gizmo's UI Library · Markdown

[返回首页](../README.zh-CN.md) · [English](markdown.md) | 简体中文 · [UI 运行时](ui.zh-CN.md)

`guil-markdown` 把指南渲染为普通 GUIL 节点。在本仓库中添加 `implementation(project(":guil-markdown"))` 即可引入 `guil-ui` 和 `guil-layout`。

## 显示指南

直接调用 `Markdown.render(source)` 可以得到一列节点。反复打开同一页时，缓存不可变的 `MarkdownDocument`，每次挂载时重新创建节点。下例的 `host` 见[接入宿主](ui.zh-CN.md#接入宿主)。关闭页面时调用 `runtime.close()`。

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

根滚动视图用 `fill()` 限定在窗口内。正文随宽度换行。指针停在宽代码块或表格上时，垂直滚轮仍然上下滚动文档。要左右查看内容，可使用横向滚动手势或拖动底部滚动条。代码块和表格仅在横向溢出时，按当前 UI 主题的 `scrollbarThickness` 在内容下方预留滚动条空间。

## 支持的写法

块标记和结束围栏前最多允许三个空格。更深的缩进不会开启新块，全角空格按正文保留。单独的空列表标记不能打断已有段落。

- `#` 到 `######` 标题、段落、`---`、`***` 或 `___` 分隔线。段内换行合并为空格，行尾两个空格或单个反斜杠表示强制换行。
- `-`、`*`、`+` 和 `1.` 列表。渲染时跳过空项，后续条目的编号保持不变。每个列表按最宽的可见标记预留一列，让各项正文对齐。续行和子列表缩进到条目正文所在列。标记后的 1–4 列空白计入缩进，Tab 前进到下一个 4 列制表位。引用的每行都要加 `>`。
- 任务列表支持 `- [ ]`、`- [x]`、`- [X]`，默认显示只读复选框，有序任务保留编号。`ListBlock.tasks()` 以从零开始的条目下标记录勾选状态，普通项不在其中。
- 三个或更多反引号或波浪号围成代码块。只有波浪号围栏的说明文字可包含反引号。起始围栏前有 N 个空格时，每行代码最多去掉 N 个前导空格。
- 行内代码两端使用相同数量的连续反引号。例如，``a`b|c`` 中的反引号和竖线都会原样保留。代码中的每个换行变成一个空格，换行前后的空格和反斜杠原样保留。内容首尾都有空格时，两端各去掉一个空格。全部由空格组成的内容原样保留。行首的 ` ```code``` ` 也按行内代码解析。
- `**粗体**`、`*斜体*`、`~~删除线~~` 和反斜杠转义。下划线原样保留，方便书写标识符。
- 链接和图片允许在目标两侧留空，例如 `[文字]( page:guide )`。标签内的空格保留。目标中的括号可以配对，也可以用反斜杠转义标点。含空格的地址用尖括号包住，例如 `![说明](<assets/my icon.png>)`。宿主收到去掉尖括号并还原转义的目标，不额外做 URL 编码。不支持链接标题。
- 默认渲染的链接文字沿用上下文样式，保留行内格式，不可点击。默认渲染器显示图片的替代文本，跳过替代文本为空或仅含空白的独立图片。解析结果保留所有目标，供自定义渲染器使用。

链接文字或外层样式中未闭合的样式标记原样显示。例如，`[file*.txt](url)` 的链接文字为 `file*.txt`，`**hello ~~world**` 会将 `hello ~~world` 整段加粗。链接文字内的标记不能闭合外层样式。

独占一行的图片使用 `MarkdownBlock.Image`。段落、标题和表格单元格里的图片使用 `MarkdownInline.InlineImage`，默认显示替代文字。对于 `[![地图](asset:map)](page:guide)`，图片资源为 `asset:map`，`forEachSpan` 给宿主的跳转目标为 `page:guide`。要在普通链接前显示感叹号，写成 `\![指南](page:guide)`。

链接不能嵌套。`[外层 [内层](u1)](u2)` 中只有 `内层` 指向 `u1`，外层方括号和 `(u2)` 原样显示。

图片替代文本可包含 `](`。例如，`![a](b](asset:icon(2))` 的替代文本为 `a](b`，目标为 `asset:icon(2)`。单独出现的方括号可以用 `\[` 或 `\]` 转义。

## 与 CommonMark 和 GFM 的差异

GUIL 支持 [CommonMark 0.31.2](https://spec.commonmark.org/0.31.2/) 的一部分语法和部分 [GitHub Flavored Markdown（GFM）](https://github.github.com/gfm/) 扩展。下面列出从其他 Markdown 文档迁移时最容易遇到的差异。

### CommonMark 基础语法

| 语法 | GUIL 的处理方式 | 建议写法 |
| --- | --- | --- |
| 标题与代码块 | 不识别 Setext 标题。标题文字下一行的 `---` 会生成分隔线。缩进四个空格不会生成代码块。 | 用 `## 标题` 和围栏代码块。 |
| 引用与列表续行 | 即使是同一段落，省略 `>` 或缩进也会结束当前引用或列表项。 | 每行重复 `>`，列表续行缩进到正文列。 |
| 有序列表 | `1)` 是正文。紧接段落的 `2. 内容` 也能开启列表，CommonMark 只允许从 `1` 开始的有序列表打断段落。 | 列表前留空行，编号后用句点。 |
| 列表分组 | 切换 `-`、`+`、`*` 不会拆分列表，不区分紧凑与宽松列表。空标记隔一个空行后仍可吸收缩进的正文。 | 同一列表统一符号，首行写出条目内容。 |
| 强调 | `_斜体_`、`__粗体__` 保留原文。星号匹配简化了标点和方括号边界，例如 `a*.*b` 中的句点会倾斜，`**[abc**` 不会加粗。 | 用 `*` 和 `**`，需要显示的标记用反斜杠转义。 |
| 嵌套强调 | `*例**粗体**说明*` 只有斜体。`***a** b*` 会留下星号。标记错配时优先闭合能匹配的外层样式。 | 分段闭合样式，例如 `***a*** *b*`。 |
| 链接与图片 | 不解析引用式链接及其定义、可选标题或 `<https://example.org>` 这类自动链接。未用尖括号包裹的目标中，未转义的 `[` 会使解析失败。 | 用 `[说明](地址)`。含方括号的地址可写成 `[查询](<page:foo?x[]=1>)`。 |
| 独立图片 | CommonMark 把图片作为行内内容。GUIL 把独占一行的图片解析为独立块，即使前后没有空行。`![**矿石**](asset:ore)` 的替代文字保留星号。 | 独立图片用纯文本说明，前后留空行。 |
| HTML 与字符处理 | 不解析原始 HTML，也不解码 `&amp;`、`&#42;` 等实体。保留 `U+0000` 和围栏说明文字中的反斜杠转义。 | 直接输入要显示的字符，必要时转义 Markdown 标点。 |

### GFM 扩展

- **表格**的每行都要有分隔用的 `|`，包括单列表头。GFM 可以把紧跟表格的普通文字放进下一行的第一列。GUIL 遇到没有分隔竖线的行或独立图片就会结束表格。建议表格后留空行。
- **单元格内的行内代码**可以直接写 `a|b`。GFM 会先分列，跨平台文档请写 `a\|b`。
- **删除线**在 GFM 中两侧各用一个或两个波浪号。GUIL 只识别双波浪号 `~~文字~~`，单波浪号保留原文，连续三个可能留下多余的波浪号。
- **任务列表**的 `[ ]`、`[x]` 和 `[X]` 要写在列表标记所在行。未勾选时方括号内只接受一个普通空格，GFM 还允许其他空白字符。
- **裸网址和邮箱地址**不会自动转成链接。需要链接目标时请显式写成 `[网站](https://example.org)` 或 `[邮箱](mailto:user@example.org)`。

### 实现限制与默认显示

块容器与行内标记的嵌套上限分别为 16 层和 32 层。每张表最多自动补 4096 个空单元格。空围栏和只含一个空行的围栏都会得到空代码字符串。

默认渲染器跳过空引用和空列表项，保留后续编号。段内软换行会变成一个空格，中文之间也一样。链接只显示标签，图片只显示替代文字，任务复选框只读。标题字号、代码高亮、资源加载和链接交互由主题或宿主决定，详见[宿主与主题](#宿主与主题)。

## 表格

```markdown
| Module | Status | Tests | Details |
| :--- | :---: | ---: | --- |
| `parser` | Ready | 24 | [Syntax](page:syntax) |
| `renderer` | Draft | 8 | [Layout](page:layout) |
```

![同一张表在窄视口下滚到最左和最右的效果](images/markdown-table.svg)

表头和分隔行的列数必须一致。每行至少要有一个分隔用的 `|`，多列表格可省略行首和行尾的竖线。单元格支持行内样式和链接。普通文字中的竖线写成 `\|`。单元格的行内代码中，`a\|b` 和 `a|b` 都显示为 `a|b`。表格外的行内代码保留反斜杠。

`MarkdownBlock.Table.Alignment` 区分 `---`（未指定，`NONE`）和 `:---`（左对齐，`LEFT`），默认渲染器将两者都映射为 `START`。`:---:` 表示居中（`CENTER`），`---:` 表示右对齐（`RIGHT`）。

每个数据行占一行源码。独占一行的图片会结束表格，即使替代文字或目标中含有 `|`。缺少的单元格补空，多余的忽略。每张表最多自动补 4096 个空单元格，超过时从该行起恢复普通块解析。

列宽按内容确定，长文本自动换行。`tableCellMaxWidth` 设置单元格宽度上限，包含内边距和边框，默认 240 个逻辑像素，须为有限正数。这个上限按列生效，多列总宽超出容器时仍可横向滚动。自定义文本节点可覆写 `MarkdownRenderer.renderTableCell` 处理列对齐。

例如，给可用宽度为 180 个逻辑像素的侧栏设置单元格上限。`tableBorderColor` 和 `tableHeaderBackground` 可独立设置网格线和表头背景，调整引用竖线或代码块背景不会影响表格。

```java
var sidebarTheme = MarkdownTheme.builder()
    .tableCellMaxWidth(180)
    .tableBorderColor(0xFF52647A)
    .tableHeaderBackground(0xFF263649)
    .build();
```

## 宿主与主题

`MarkdownTheme.builder()` 从默认配置开始。要在已有主题上只改一项，可以用 `toBuilder()` 复制配置，原主题保持不变。

```java
import dev.aika.guil.markdown.MarkdownRenderer;
import dev.aika.guil.markdown.MarkdownTheme;

var theme = MarkdownTheme.builder().blockGap(8).build();
var variant = theme.toBuilder().headingColor(0xFF55AAFF).build();
var content = new MarkdownRenderer(variant).render(guide);
```

默认各级标题均按原字号绘制，用颜色和粗体区分。标题位于文档、引用或列表项的首块时，上方不加额外间距。

点阵字体可用 `headingScale(级别, 倍率)` 单独设置整数倍率。例如，下面的主题将一级和二级标题放大两倍，其余标题和正文保持原字号。

```java
var pixelTheme = MarkdownTheme.builder()
    .headingScale(1, 2)
    .headingScale(2, 2)
    .build();
```

单参数 `headingScale(倍率)` 会重设全部六级标题，从一级的指定倍率到六级的 `1` 线性插值，中间可能出现小数。要单独调整某一级，在它之后调用双参数方法。用 `theme.headingScale(级别)` 查询指定级别的倍率。`build()` 要求 `blockGap` 和所有倍率均为有限值，间距不能小于 `0`，倍率不能小于 `1`。大于 `1` 的倍率需要画布支持变换。

字形样式取决于宿主的 `TextMeasurer` 和 `PaintCanvas.drawSpan`。要实现可点击的链接，可覆写 `renderText`，用 `forEachSpan` 取得每段文字的样式和链接目标（链接外为 `null`）。该方法为链接应用 `linkColor` 和下划线，宿主负责命中检测和点击处理。覆写 `renderBlock` 可以将 `MarkdownBlock.Image` 替换为资源节点。
