# Gizmo's UI Library · Markdown

[Back to README](../README.md) · English | [简体中文](markdown.zh-CN.md) · [UI runtime](ui.md)

`guil-markdown` renders guides as ordinary GUIL nodes. In this checkout, add `implementation(project(":guil-markdown"))` to bring in `guil-ui` and `guil-layout`.

## Display a guide

Call `Markdown.render(source)` to create a column. For a page you open repeatedly, cache the immutable `MarkdownDocument` and create fresh nodes on each mount. Supply a [UI host](ui.md#connect-a-host) for `host` below and call `runtime.close()` when the page closes.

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

![Monospaced layout of the project summary with file counts, a link and a command](images/markdown.svg)

`fill()` constrains the root scroll view to the viewport. Paragraphs wrap to fit while long code lines scroll horizontally inside their block.

## Supported syntax

- Headings from `#` to `######`, paragraphs and `---` or `***` dividers. Lines in a paragraph join with a space. End a line with two spaces or a single backslash for a hard break.
- Lists with `-`, `*`, `+` or `1.` markers. Indent continuations and nested lists with spaces up to the item text. Prefix every quoted line with `>`.
- Fence code blocks with at least three backticks or tildes. Use single backticks for inline code.
- `**bold**`, `*italic*`, `~~strikethrough~~` and backslash escapes. Underscores in identifiers stay literal.
- `[label](page:guide)` and standalone `![alt](assets/icon.png)` lines. Targets allow balanced parentheses and exclude whitespace. The default renderer displays link labels and image alt text. The document retains both targets.

The parser skips raw HTML processing, Setext headings, indented code blocks, reference definitions and complex lazy continuations. Nesting is limited to 16 block containers and 32 inline delimiters.

## Hosts and themes

Pass a `MarkdownTheme` to `new MarkdownRenderer(theme).render(guide)`. Default headings use color, bold text and top spacing at the regular font size. `headingScale` sets the level-one scale, which tapers to `1` for level six. Values above `1` require canvas transforms.

Font styles depend on the host's `TextMeasurer` and `PaintCanvas.drawSpan`. Override `renderText` and use `forEachSpan` to receive each styled run and its link target (`null` outside a link). Override `renderBlock` to replace a `MarkdownBlock.Image` with a resource node.
