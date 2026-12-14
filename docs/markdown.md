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

`fill()` constrains the root scroll view to the viewport. Paragraphs wrap to fit. The vertical wheel scrolls the page even over wide code blocks and tables. To move those blocks sideways, use horizontal scrolling or drag their bottom scrollbar. Only overflowing blocks reserve space below the content for the scrollbar, using the current UI theme's `scrollbarThickness`.

## Supported syntax

Block markers and closing fences allow up to three leading spaces. Deeper indentation cannot start a new block. Full-width spaces remain part of the text. Empty list markers cannot interrupt a paragraph.

- Headings from `#` to `######`, paragraphs and `---`, `***` or `___` dividers. Lines in a paragraph join with a space. End a line with two spaces or a single backslash for a hard break.
- Lists with `-`, `*`, `+` or `1.` markers. The renderer skips empty items without renumbering later items. Each list reserves a column for its widest visible marker so the text stays aligned. Indent continuations and nested lists to the item text column. One to four columns of whitespace after the marker count toward this indent. Tabs advance to the next four-column stop. Prefix every quoted line with `>`.
- Task markers `- [ ]`, `- [x]` and `- [X]` display read-only checkboxes. Ordered tasks keep their numbers. `ListBlock.tasks()` maps zero-based item indices to checked states and omits ordinary items.
- Fence code blocks with at least three backticks or tildes. Only tilde fences allow backticks in the info string. If the opening fence is indented by N spaces, each code line loses up to N leading spaces.
- For inline code, use matching runs of backticks. For example, ``a`b|c`` contains a literal backtick and a pipe. Each line break inside code becomes one space. Adjacent spaces and backslashes are preserved. If the content starts and ends with a space, one space is removed from each end unless the content consists entirely of spaces. The sequence ` ```code``` ` also works at the start of a line.
- `**bold**`, `*italic*`, `~~strikethrough~~` and backslash escapes. Underscores in identifiers stay literal.
- Links and images accept padding around the target, as in `[label]( page:guide )`. Spaces inside the label are preserved. Use balanced parentheses or backslash escapes for punctuation in a target. Enclose a target containing spaces in angle brackets, as in `![alt](<assets/my icon.png>)`. The host receives the unescaped target without the brackets or URL encoding. Link titles are unsupported.
- Default link labels keep the surrounding text style and inline formatting. They are not clickable. The default renderer shows image alt text and skips standalone images with blank alt text. The document retains all targets for custom renderers.

Unmatched style markers stay visible inside a link label or a surrounding style. For example, `[file*.txt](url)` links the full label `file*.txt`, and `**hello ~~world**` renders `hello ~~world` in bold. Markers inside a label cannot close a style outside it.

Standalone images use `MarkdownBlock.Image`. Images in paragraphs, headings and table cells use `MarkdownInline.InlineImage` and display their alt text by default. In `[![map](asset:map)](page:guide)`, the resource is `asset:map` and `forEachSpan` reports `page:guide` as the link target. Write `\![guide](page:guide)` for a literal exclamation mark followed by a link.

Links cannot contain other links. In `[outer [inner](u1)](u2)`, only `inner` links to `u1`. The outer brackets and `(u2)` remain visible.

Image alt text can contain `](`. For example, `![a](b](asset:icon(2))` has the alt text `a](b` and the target `asset:icon(2)`. Escape literal square brackets with `\[` or `\]` when they are unpaired.

## Differences from CommonMark and GFM

GUIL supports a subset of [CommonMark 0.31.2](https://spec.commonmark.org/0.31.2/) and selected [GitHub Flavored Markdown (GFM)](https://github.github.com/gfm/) extensions. These differences matter when importing existing Markdown guides.

### CommonMark syntax

| Syntax | GUIL behavior | Writing tips |
| --- | --- | --- |
| Headings and code blocks | Setext headings are unsupported. A line of `---` below text creates a divider. Four spaces of indentation do not start a code block. | Use `## Heading` and fenced code blocks. |
| Quote and list continuations | Omitting `>` or the required indentation ends the quote or list item, even within a paragraph. | Repeat `>` on each line and indent list continuations to the item text column. |
| Ordered lists | `1)` stays literal. `2. Item` can interrupt a paragraph, where CommonMark requires an ordered list to start at `1`. | Leave a blank line before the list and use a period after the number. |
| List grouping | Switching between `-`, `+` and `*` keeps the same list. GUIL does not distinguish tight and loose lists. An empty marker can take indented text after a blank line as its content. | Use the same bullet throughout and put content on the first line of each item. |
| Emphasis | `_italic_` and `__bold__` stay literal. Simplified punctuation and bracket rules italicize the period in `a*.*b` and leave `**[abc**` unstyled. | Use `*` and `**`. Escape literal markers with a backslash. |
| Nested emphasis | `*例**粗体**说明*` is all italic with no bold text. `***a** b*` leaves visible stars. Mismatched markers favor a matching outer style. | Close each styled run separately, as in `***a*** *b*`. |
| Links and images | Reference links and definitions, optional titles and autolinks such as `<https://example.org>` are unsupported. An unescaped `[` invalidates a bare destination. | Use `[label](target)`. Wrap destinations containing brackets as in `[query](<page:foo?x[]=1>)`. |
| Standalone images | CommonMark treats images as inline content. GUIL gives an image on its own line a separate block even without surrounding blank lines. The alt text in `![**ore**](asset:ore)` keeps the stars. | Use plain alt text and leave blank lines around standalone images. |
| HTML and characters | GUIL does not interpret raw HTML or decode entities such as `&amp;` and `&#42;`. It preserves `U+0000` and backslash escapes in fence info strings. | Enter characters directly and escape Markdown punctuation where needed. |

### GFM extensions

- **Table boundaries.** GFM can treat plain text immediately after a table as its next row's first cell. GUIL requires a delimiting `|` on every row, including a single-column header. A line without one or a standalone image ends the table. Leave a blank line after tables.
- **Code in table cells.** GUIL accepts `a|b` inside a code span. GFM splits cells first, so write `a\|b` for portability.
- **Strikethrough.** GFM accepts one or two tildes on each side. GUIL recognizes `~~text~~` only. Single tildes stay literal and runs of three can leave extra tildes visible.
- **Task lists.** GUIL recognizes `[ ]`, `[x]` and `[X]` on the list marker line. An unchecked box requires one ordinary space between the brackets. GFM also accepts other whitespace characters.
- **Autolinks.** Bare URLs and email addresses stay plain text. Write `[site](https://example.org)` or `[email](mailto:user@example.org)` to create a link.

### Implementation limits and default display

Nesting is limited to 16 block containers and 32 inline delimiters. Each table can add up to 4,096 implicit empty cells. An empty fenced block and one containing a single blank line both produce an empty code string.

The default renderer skips empty quotes and list items while preserving later item numbers. Soft line breaks become a space, even between Chinese characters. Links display only their labels, images display only alt text and task checkboxes are read-only. Heading sizes, syntax highlighting, resource loading and link activation depend on the theme or host. See [Hosts and themes](#hosts-and-themes).

## Tables

```markdown
| Module | Status | Tests | Details |
| :--- | :---: | ---: | --- |
| `parser` | Ready | 24 | [Syntax](page:syntax) |
| `renderer` | Draft | 8 | [Layout](page:layout) |
```

![The same narrow viewport scrolled to the left and right edges of a table](images/markdown-table.svg)

The header and separator must have the same number of columns. Each row needs at least one delimiting `|`. Outer pipes are optional in multi-column tables. Cells support inline styles and links. Write `\|` for a literal pipe in text. In table cells, inline code displays both `a\|b` and `a|b` as `a|b`. Outside tables, inline code preserves the backslash.

`MarkdownBlock.Table.Alignment` preserves the distinction between `---` (unspecified, `NONE`) and `:---` (`LEFT`). The default renderer maps both to `START`. Use `:---:` for `CENTER` and `---:` for `RIGHT`.

Write each data row on one source line. A standalone image ends the table even if its alt text or target contains `|`. Missing cells are filled with blanks and extra cells are ignored. If a row would bring the table above 4,096 automatically inserted cells, normal block parsing resumes at that row.

Columns size to their contents and long text wraps. `tableCellMaxWidth` caps each cell's width including padding and borders. It defaults to 240 logical pixels and must be positive and finite. Tables still scroll horizontally when the combined column widths exceed the available space. Override `MarkdownRenderer.renderTableCell` to align custom text nodes.

For a sidebar with 180 logical pixels available, set the cell limit to 180. Use `tableBorderColor` and `tableHeaderBackground` to style grid lines and header backgrounds independently of quote bars and code blocks.

```java
var sidebarTheme = MarkdownTheme.builder()
    .tableCellMaxWidth(180)
    .tableBorderColor(0xFF52647A)
    .tableHeaderBackground(0xFF263649)
    .build();
```

## Hosts and themes

`MarkdownTheme.builder()` starts with the defaults. Use `toBuilder()` to change individual settings on a copy of an existing theme.

```java
import dev.aika.guil.markdown.MarkdownRenderer;
import dev.aika.guil.markdown.MarkdownTheme;

var theme = MarkdownTheme.builder().blockGap(8).build();
var variant = theme.toBuilder().headingColor(0xFF55AAFF).build();
var content = new MarkdownRenderer(variant).render(guide);
```

Default headings use color and bold text at the regular font size. A heading that starts a document, quote or list item has no extra space above it.

For bitmap fonts, use `headingScale(level, scale)` to set integer scales independently. This theme doubles H1 and H2 while keeping the other headings and body text at their original size.

```java
var pixelTheme = MarkdownTheme.builder()
    .headingScale(1, 2)
    .headingScale(2, 2)
    .build();
```

The single-argument `headingScale(scale)` resets all six levels by interpolating linearly from the given H1 scale to `1` at H6. Intermediate scales can be fractional. Apply individual overrides after this call. Read a level's scale with `theme.headingScale(level)`. `build()` requires a finite, non-negative `blockGap` and finite scales of at least `1`. Values above `1` require canvas transforms.

Font styles depend on the host's `TextMeasurer` and `PaintCanvas.drawSpan`. For interactive links, override `renderText` and use `forEachSpan` to receive styled runs and their targets (`null` outside a link). This helper applies `linkColor` and underlining. The host handles hit testing and activation. Override `renderBlock` to replace a `MarkdownBlock.Image` with a resource node.
