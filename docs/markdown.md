# Gizmo's UI Library · Markdown

[Back to README](../README.md) · English | [简体中文](markdown.zh-CN.md) · [UI runtime](ui.md)

`guil-markdown` parses a subset of Markdown into an immutable `MarkdownDocument` and renders it as GUIL nodes. In this checkout, add `implementation(project(":guil-markdown"))` (includes `guil-ui` and `guil-layout`).

## Quick start

Call `Markdown.render(source)` for one-off text, or cache `Markdown.parse(source)` and re-render fresh nodes on each mount. Supply a [UI host](ui.md#connect-a-host) for `host` and call `runtime.close()` when the page closes.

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

Paragraphs wrap to the viewport width. Wide code blocks and tables scroll horizontally on their own while letting the vertical mouse wheel scroll the outer page.

## Supported syntax

- **Blocks:** Headings (`#`–`######`), paragraphs, hard breaks (two trailing spaces or `\`), dividers (`---`, `***`, `___`), blockquotes (`>` on each line), fenced code blocks (`` ``` `` or `~~~`), and pipe tables.
- **Lists & tasks:** Unordered (`-`, `*`, `+`) and ordered (`1.`) lists, plus `- [ ]`, `- [x]`, and `- [X]` read-only task checkboxes (`ListBlock.tasks()` maps zero-based item indices to checked states). Indent continuations and nested lists to the item text column.
- **Inline:** `**bold**`, `*italic*`, `~~strikethrough~~`, `` `code` ``, backslash escapes, `[label](target)`, and `![alt](target)`. Wrap targets containing spaces in angle brackets (`<...>`).

By default, links render as non-clickable text and images display their alt text (standalone images with blank alt text are omitted). All parsed targets remain in the document for [custom renderers](#custom-renderers).

### Notable differences from CommonMark / GFM

- **Unsupported:** Setext headings, 4-space indented code blocks, reference links, link titles, autolinks (`<https://...>` or bare URLs), raw HTML, and HTML entities.
- **Inline emphasis:** Only `*` and `**` are parsed (`_` stays literal for identifiers); strikethrough requires `~~`.
- **No lazy continuations:** Repeat `>` on every quoted line, and indent list continuations to the text column.
- **Tables & standalone images:** Every table row requires at least one `|`. An image on its own line parses as a standalone `MarkdownBlock.Image` (and ends any preceding table); inline images parse as `MarkdownInline.InlineImage`.
- **Line breaks:** Soft line breaks inside a paragraph join with a single space.

## Tables

```markdown
| Module | Status | Tests | Details |
| :--- | :---: | ---: | --- |
| `parser` | Ready | 24 | [Syntax](page:syntax) |
| `renderer` | Draft | 8 | [Layout](page:layout) |
```

![The same narrow viewport scrolled to the left and right edges of a table](images/markdown-table.svg)

Columns size to their contents and wrap up to `tableCellMaxWidth` (default `240` logical pixels, including padding and borders). Tables exceeding the available width scroll horizontally. `MarkdownBlock.Table.Alignment` distinguishes `NONE` (`---`), `LEFT` (`:---`), `CENTER` (`:---:`), and `RIGHT` (`---:`).

## Themes

Use `MarkdownTheme.builder()` to customize spacing, colors, heading scales, list markers, and table appearance, or `theme.toBuilder()` to derive a variant.

```java
import dev.aika.guil.markdown.MarkdownRenderer;
import dev.aika.guil.markdown.MarkdownTheme;

var theme = MarkdownTheme.builder()
    .blockGap(8)
    .headingColor(0xFF55AAFF)
    .headingScale(1, 2).headingScale(2, 2) // integer scales for bitmap fonts
    .bulletMarker("•").taskMarkers("□", "■")
    .tableCellMaxWidth(180)
    .tableBorderColor(0xFF52647A)
    .tableHeaderBackground(0xFF263649)
    .build();

var content = new MarkdownRenderer(theme).render(guide);
```

- `headingScale(level, scale)` sets one heading level (`1`–`6`); single-argument `headingScale(scale)` linearly interpolates all six levels from H1 down to `1` at H6. Scales above `1` require canvas transform support.
- `bulletMarker` and `taskMarkers(unchecked, checked)` default to `•`, `☐`, and `☑`. Ordered tasks keep their number before the checkbox.

## Custom renderers

Subclass `MarkdownRenderer` to add interactivity or host-specific nodes:

- **Interactive links:** Override `renderText(content, headingLevel)` and call `forEachSpan(content, headingLevel, (span, target) -> ...)`. `forEachSpan` applies `linkColor` and underlining and passes the link target (`null` outside links); the host handles hit-testing and activation.
- **Custom blocks / images:** Override `renderBlock(block)` to replace `MarkdownBlock.Image` (or any other block) with a custom node, or return `null` to omit it.
- **Custom table cells:** Override `renderTableCell(content, alignment)` if `renderText` returns custom nodes that need column alignment.
- **Custom list markers:** Override `renderListMarker(list, index)` to return a node for the marker cell (`index` is the original zero-based item index):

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
