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

根滚动视图用 `fill()` 限定在窗口内。正文随宽度换行，长代码行在代码块内横向滚动。

## 支持的写法

- `#` 到 `######` 标题、段落、`---` 或 `***` 分隔线。段内换行合并为空格，行尾两个空格或单个反斜杠表示强制换行。
- `-`、`*`、`+` 和 `1.` 列表。续行和子列表用空格缩进到条目正文位置。引用的每行都要加 `>`。
- 三个或更多反引号或波浪号围成代码块。单反引号包裹行内代码。
- `**粗体**`、`*斜体*`、`~~删除线~~` 和反斜杠转义。下划线原样保留，方便书写标识符。
- `[文字](page:guide)` 和独占一行的 `![说明](assets/icon.png)`。目标可以包含配对的括号，不能带空白。默认只显示链接文字和图片替代文本，目标保留在解析结果中。

不解析原始 HTML、Setext 标题、四空格缩进代码块、引用式链接定义或复杂懒续行。块和行内标记的嵌套上限分别为 16 层和 32 层。

## 宿主与主题

用 `new MarkdownRenderer(theme).render(guide)` 自定义 `MarkdownTheme`。默认标题按原字号绘制，用颜色、粗体和上方间距区分。`headingScale` 指定一级标题的缩放比例，逐级递减到六级的 `1`。设置大于 `1` 的值需要画布支持变换。

字形样式取决于宿主的 `TextMeasurer` 和 `PaintCanvas.drawSpan`。覆写 `renderText` 时，用 `forEachSpan` 取得每段文字的样式和链接目标（链接外为 `null`）。覆写 `renderBlock` 可以将 `MarkdownBlock.Image` 替换为资源节点。
