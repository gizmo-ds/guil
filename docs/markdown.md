# Gizmo's UI Library · Markdown

[Back to README](../README.md) · English | [简体中文](markdown.zh-CN.md) · [UI runtime](ui.md)

[Quick start](#quick-start) · [Syntax](#syntax) · [Tables](#tables) · [Themes](#themes) · [Custom renderers](#custom-renderers) · [Long documents](#long-documents)

`guil-markdown` parses a Markdown subset into an immutable `MarkdownDocument` and renders it as GUIL nodes. In this checkout, add `implementation(project(":guil-markdown"))`.

## Quick start

Use `Markdown.render(source)` for one-off text, or cache `Markdown.parse(source)` and re-render on each mount. Supply a [UI host](ui.md#connect-a-host) for `host`.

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

Wide code blocks and tables scroll horizontally without blocking vertical page scrolling. Rendered documents inherit layout direction (`Direction.RTL` mirrors blockquotes, lists, and tables; fenced code blocks stay LTR).

## Syntax

- **Blocks:** Headings (`#`–`######`), paragraphs, hard breaks (two trailing spaces or `\`), dividers (`---`, `***`, `___`), blockquotes (`>` on each line), fenced code blocks (`` ``` `` or `~~~`), and pipe tables.
- **Lists:** Unordered (`-`, `*`, `+`), ordered (`1.`), and read-only task items (`- [ ]`, `- [x]`, `- [X]`). Indent continuations and nested lists to the item text column.
- **Inline:** `**bold**`, `*italic*`, `~~strikethrough~~`, `` `code` ``, backslash escapes, `[label](target)`, and `![alt](target)` (wrap targets with spaces in `<...>`).

Key limits compared to CommonMark / GFM:

- No raw HTML, HTML entities, autolinks, reference links, link titles, setext headings, or 4-space indented code blocks.
- Emphasis uses `*` / `**` only (`_` stays literal for identifiers), and strikethrough requires `~~`.
- No lazy continuations in quotes or lists; every table row requires at least one `|`.
- Default renderer shows links as plain text and images as alt text (standalone images with blank alt text are omitted). Targets remain in the AST for [custom renderers](#custom-renderers).

## Tables

```markdown
| Module | Status | Tests | Details |
| :--- | :---: | ---: | --- |
| `parser` | Ready | 24 | [Syntax](page:syntax) |
| `renderer` | Draft | 8 | [Layout](page:layout) |
```

![The same narrow viewport scrolled to the left and right edges of a table](images/markdown-table.svg)

Columns auto-size and wrap up to `tableCellMaxWidth` (default `240` logical pixels, including cell padding and outer borders), scrolling horizontally when wider than the container. The renderer treats positive values below `13` as `13` to leave at least one logical pixel for text after padding and borders. Unspecified columns (`---`) align to `START` (right in RTL), while `:---` and `---:` stay physically `LEFT` and `RIGHT`.

## Themes

Customize appearance with `MarkdownTheme.builder()` or derive from an existing theme via `theme.toBuilder()`.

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

- `headingScale(level, scale)` sets one level (`1`–`6`); `headingScale(scale)` interpolates from H1 down to `1` at H6. Scales above `1` require `PaintCanvas.supportsTransforms()`.
- `bulletMarker` and `taskMarkers(unchecked, checked)` default to `•`, `☐`, and `☑`.

## Custom renderers

Subclass `MarkdownRenderer` to add interactivity or host-specific nodes:

- **Clickable links:** Override `renderText(content, headingLevel)` and call `forEachSpan(content, headingLevel, (span, target) -> ...)`; `target` is `null` outside links.
- **Images / custom blocks:** Override `renderBlock(block)` to replace `MarkdownBlock.Image` (or any block), or return `null` to omit it.
- **Custom table cells:** Override `renderTableCell(content, alignment)` when `renderText` returns custom nodes that need alignment.
- **Custom list markers:** Override `renderListMarker(list, index)` (`index` is the zero-based item index; `list.tasks().get(index)` gives task state):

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

## Long documents

Use `Markdown.renderVirtual(guide)` (or pass a `String`, or call `renderer.renderVirtual(...)`) to mount top-level blocks on demand. It works inside responsive builders and event handlers without a `UiScope`. Give the returned vertical `ScrollView` a bounded height.

```java
var reader = Markdown.renderVirtual(guide)
    .style(s -> s.fill().padding(8));
```

For custom renderers, blocks are recreated when scrolled back into view. Store persistent state outside the node, keyed by `MarkdownRenderer.BlockId`:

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

- `estimateBlockHeight(block, id)` returns a positive pixel estimate excluding `blockGap` (default `16`).
- `renderBlock(block, id)` delegates to `renderBlock(block)` by default. Each `renderVirtual` call assigns a distinct `BlockId` per top-level block (stable across remounts; `id.index()` is the zero-based block index).
