# Gizmo's UI Library · Markdown

[Back to README](../README.md) · English | [简体中文](markdown.zh-CN.md) · [UI runtime](ui.md)

[Quick start](#quick-start) · [Syntax](#syntax) · [Tables](#tables) · [Themes](#themes) · [Custom renderers](#custom-renderers) · [Long documents](#long-documents)

`guil-markdown` parses a Markdown subset into an immutable `MarkdownDocument` and renders it as GUIL nodes. Add `implementation("dev.aika.guil:guil-markdown:<version>")` as described in [Installation](../README.md#installation); it brings in the matching `guil-ui`.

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
    .style(s -> s.fill().padding(8))
    .styleSheet(GcssStyleSheet.parse("scroll { color: #edf3fa; background-color: #18212c; }"));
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

Columns size to content by default, with horizontal scrolling for wide tables. Set `tableCellMaxWidth` to wrap long cells and `tableCellPadding(vertical, horizontal)` for spacing, or target `th` and `td` in GCSS. Unspecified columns (`---`) align to `START` (right in RTL), while `:---` and `---:` stay physically `LEFT` and `RIGHT`.

Set `markdown table { border-color: #444; }` to draw the outer edges and cell dividers. `table-grid` reserves 1px for each even without a color. Set `border-width: 0` to remove the outer space or `gap: 0` to remove the dividers and their space.

## Themes

When deriving a theme, pass `null` to remove a color, background or cell width override, e.g. `theme.toBuilder().codeColor(null).tableCellMaxWidth(null).build()`.

The illustrations show styled documents. The renderer does not install a palette or a stylesheet. Choose a foreground for your page background and explicitly style headings, code, links and table surfaces where needed.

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

Both `Markdown.render` and `Markdown.renderVirtual` expose a `markdown` root and semantic block types: `h1`–`h6`, `p`, `blockquote`, `pre`, `table`, `ul`, `ol`, and `li`. Attach a [scoped sheet](ui.md#gcss-styles) to override theme defaults. Descendant selectors work even when virtual rows wrap the blocks. Explicit span colors still take precedence over the block's text color.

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

Inline `strong`, `em`, `del`, `a` and `code` are semantic elements, not layout boxes or independent pointer targets. Selectors follow actual nesting: `a > strong` matches `[**go**](page)` but not `**[go](page)**`. Variables and relative font sizes inherit through the same chain. Use `p code` for inline code in paragraphs and `pre > code` for a fenced block.

The default theme has no block gap, heading enlargement or table width cap. Color getters and `tableCellMaxWidth()` return `null` when unset.

## Custom renderers

Subclass `MarkdownRenderer` to add interactivity or host-specific nodes:

Override `renderText(MarkdownText)` for paragraphs, headings and table cells. Use `Ui.inlineText(text.content())` for built-in layout or supply a `HostTextLayoutEngine` for native text. Both nodes use the same source run index for `runIndexAt`, `onRunClick` and `MarkdownText.linkTarget`. Check for a miss (`-1`) before calling `linkTarget`. For example, with an engine and a host link policy:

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

`text.content().runs()` keeps source order. Follow a run's `elementIndex()` through `elements()` and `parentIndex()` to inspect nesting (`-1` is the block). `linkTarget(index)` is null outside links. Image alt text can inherit an enclosing link, but neither image resources nor links inside alt text become destinations. Validate targets before opening them.

The engine receives `ResolvedText` and a `TextLayoutRequest`. Use each run's transformed `text()`, styled `span()`, `style()` and `relativeScale()` for native layout. Return a `HostTextLayout` whose `size()`, `paint()` and `runIndexAt()` share the same line geometry. Map visual fragments back to `sourceIndex()`; hits are relative to the paint bounds, with `-1` for a miss. The node applies clipping and scale. Width is in unscaled pixels (possibly infinite for intrinsic measurement); alignment is physical, with `START` on the left even in RTL.

Read the current runs passed to `paint()`: color and decoration changes update `paintRevision()` without invalidating geometry. Font and wrapping changes update `metricsRevision()` and invalidate layout and hits. Revisions are local to a node; width, direction and alignment also matter. Call `UiRuntime.invalidateTextMetrics()` if the host font changes.

- **Images / custom blocks:** Override `renderBlock(block)` to replace `MarkdownBlock.Image` (or any block), or return `null` to omit it.
- **Custom table cells:** `TextNode` and `HostTextNode` receive column alignment automatically. Override `renderTableCell(MarkdownText, TextHorizontalAlign)` for other nodes.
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
