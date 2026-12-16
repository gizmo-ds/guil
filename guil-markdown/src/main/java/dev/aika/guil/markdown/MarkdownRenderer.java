package dev.aika.guil.markdown;

import dev.aika.guil.Direction;
import dev.aika.guil.Display;
import dev.aika.guil.Length;
import dev.aika.guil.Track;
import dev.aika.guil.ui.HostTextNode;
import dev.aika.guil.ui.PaintCanvas;
import dev.aika.guil.ui.PaintContext;
import dev.aika.guil.ui.RichText;
import dev.aika.guil.ui.ScrollView;
import dev.aika.guil.ui.TextHorizontalAlign;
import dev.aika.guil.ui.TextNode;
import dev.aika.guil.ui.TextSpan;
import dev.aika.guil.ui.Ui;
import dev.aika.guil.ui.UiNode;
import dev.aika.guil.ui.UiRect;

import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.stream.IntStream;

import static dev.aika.guil.markdown.MarkdownBlock.*;
import static dev.aika.guil.markdown.MarkdownInline.*;

/** Builds a fresh node tree on each render. The default nodes show non-interactive link labels and image alt text. */
public class MarkdownRenderer {
    public static final MarkdownRenderer DEFAULT = new MarkdownRenderer(MarkdownTheme.DEFAULT);
    private static final TextSpan BODY = TextSpan.of("");
    private static final String EMPTY_DOCUMENT = "guil.markdown.emptyDocument";
    private static final int TABLE_LINE_WIDTH = 1;
    private static final int CELL_PADDING_X = 5;
    private final MarkdownTheme theme;
    private final TextSpan heading;

    /**
     * Identity of one top-level occurrence in one virtual view. The same object is supplied
     * on every remount. Other views get independent IDs even for the same document.
     */
    public static final class BlockId {
        private final int index;
        private boolean omitted;

        private BlockId(int index) { this.index = index; }

        /** Zero-based position in the parsed document, including omitted blocks. */
        public int index() { return index; }
    }

    public MarkdownRenderer(MarkdownTheme theme) {
        this.theme = Objects.requireNonNull(theme);
        heading = TextSpan.colored("", theme.headingColor()).withBold(true);
    }

    public UiNode render(String source) { return render(Markdown.parse(source)); }

    public UiNode render(MarkdownDocument document) {
        UiNode[] children = new UiNode[document.blocks().size()];
        int count = 0;
        for (MarkdownBlock block : document.blocks()) {
            UiNode child = spaceHeading(renderBlock(block), block, count == 0);
            if (child != null) children[count++] = child;
        }
        UiNode[] blocks = renderedNodes(children, count);
        return Ui.column(blocks).style(s -> {
            s.gap(theme.blockGap()).minWidth(0).fillWidth();
            if (blocks.length == 0) s.property(EMPTY_DOCUMENT, true);
        });
    }

    /** Parses the source once and mounts top-level blocks on demand. */
    public ScrollView renderVirtual(String source) {
        return renderVirtual(Markdown.parse(source));
    }

    /**
     * Creates a vertical viewport with naturally measured top-level blocks. Give it a bounded height.
     * Each visit to an unmounted block calls {@link #renderBlock(MarkdownBlock, BlockId)} again.
     * Lists, quotes, code blocks and tables each mount as a unit.
     */
    public ScrollView renderVirtual(MarkdownDocument document) {
        var blocks = document.blocks();
        var ids = IntStream.range(0, blocks.size()).mapToObj(BlockId::new).toList();
        class Rows {
            int first;
            int earliestRendered = blocks.size();
            WeakReference<UiNode> pendingGap;

            int estimate(BlockId id) {
                int height = estimateBlockHeight(blocks.get(id.index), id);
                if (height <= 0) throw new IllegalArgumentException("Block height estimate must be positive");
                return Math.addExact(height, id.index == 0 ? 0 : Math.round(theme.blockGap()));
            }

            UiNode build(BlockId id) {
                int index = id.index;
                MarkdownBlock block = blocks.get(index);
                UiNode child = renderBlock(block, id);
                id.omitted = child == null;
                if (child == null) {
                    if (index == first) advanceFirst();
                    return Ui.spacer(0);
                }
                // Keep both kinds of spacing off the custom child so they can be removed together.
                float gap = index == first ? 0 : theme.blockGap() + headingGap(block);
                UiNode row = gap == 0 ? child
                    : Ui.column(child).style(s -> s.minWidth(0).fillWidth().paddingTop(gap));
                if (index <= earliestRendered) {
                    earliestRendered = index;
                    pendingGap = gap == 0 ? null : new WeakReference<>(row);
                }
                return row;
            }

            void advanceFirst() {
                // A jump can build the first real row before any of its omitted predecessors.
                while (first < ids.size() && ids.get(first).omitted) first++;
                if (first == earliestRendered && pendingGap != null) {
                    UiNode row = pendingGap.get();
                    if (row != null) row.style(s -> s.paddingTop(0));
                    pendingGap = null;
                }
            }
        }
        var rows = new Rows();
        return Ui.variableVirtualList(ids, rows::estimate, id -> id, rows::build)
            .style(s -> s.minWidth(0).fillWidth());
    }

    /**
     * Estimates a virtual top-level block in positive pixels, excluding the theme's block gap.
     * Called for all blocks before mounting rows. Keep this cheap and avoid creating nodes.
     */
    protected int estimateBlockHeight(MarkdownBlock block, BlockId id) { return 16; }

    /**
     * Builds a fresh virtual top-level node, or returns null to omit it. Use the ID to look up
     * state outside the node. By default delegates to {@link #renderBlock(MarkdownBlock)}.
     */
    protected UiNode renderBlock(MarkdownBlock block, BlockId id) { return renderBlock(block); }

    private static int headingGap(MarkdownBlock block) {
        return block instanceof Heading h ? 6 - h.level() : 0;
    }

    private static UiNode spaceHeading(UiNode child, MarkdownBlock block, boolean first) {
        if (child != null && !first && block instanceof Heading) {
            child.style(s -> s.paddingTop(headingGap(block)));
        }
        return child;
    }

    private static boolean isEmptyDocument(UiNode body) {
        // A custom renderer may return a leaf that paints the entire document.
        return Boolean.TRUE.equals(body.style().property(EMPTY_DOCUMENT, Object.class)) && body.children().isEmpty();
    }

    private static UiNode[] renderedNodes(UiNode[] nodes, int count) {
        return count == nodes.length ? nodes : Arrays.copyOf(nodes, count);
    }

    /** Override to supply host-specific blocks, including resource images. Return null to omit a block. */
    protected UiNode renderBlock(MarkdownBlock block) {
        if (block instanceof Paragraph p) return renderText(p.content(), 0);
        if (block instanceof Heading h) return renderText(h.content(), h.level());
        if (block instanceof Divider) return Ui.divider();
        if (block instanceof CodeBlock code) return renderCode(code);
        if (block instanceof Table table) return renderTable(table);
        if (block instanceof Image image) return image.alt().isBlank() ? null : Ui.multilineText(image.alt());
        if (block instanceof Quote quote) return renderQuote(quote);
        return renderList((ListBlock) block);
    }

    private UiNode renderQuote(Quote quote) {
        UiNode body = render(quote.body());
        if (isEmptyDocument(body)) return null;
        UiNode bar = Ui.column().style(s -> s.width(2).flexShrink(0).backgroundColor(theme.quoteBarColor()));
        return Ui.row(bar, body).style(s -> s.gapX(5).minWidth(0).fillWidth());
    }

    private UiNode renderCode(CodeBlock code) {
        String[] lines = code.code().split("\n", -1);
        UiNode[] rows = new UiNode[lines.length];
        for (int i = 0; i < lines.length; i++) rows[i] = Ui.text(lines[i]);
        UiNode body = Ui.column(rows).style(s -> s.flexShrink(0).padding(5).textColor(theme.codeColor()));
        return horizontalBlock(body).style(s -> s.direction(Direction.LTR).backgroundColor(theme.codeBackground()));
    }

    private static ScrollView horizontalBlock(UiNode content) {
        return Ui.scrollHorizontal(content).verticalWheelAsHorizontal(false)
            .reserveHorizontalScrollbar(true).style(s -> s.minWidth(0));
    }

    private UiNode renderList(ListBlock list) {
        UiNode[] cells = new UiNode[list.items().size() * 2];
        int count = 0;
        for (int i = 0; i < list.items().size(); i++) {
            UiNode body = render(list.items().get(i));
            if (isEmptyDocument(body) && !list.tasks().containsKey(i)) continue;
            cells[count++] = Objects.requireNonNull(renderListMarker(list, i), "renderListMarker returned null");
            cells[count++] = body;
        }
        if (count == 0) return null;
        return Ui.grid(renderedNodes(cells, count)).style(s -> s
            .columnTracks(Track.maxContent(), Track.minmax(Track.px(0), Track.fr(1)))
            .gap(4, theme.blockGap() / 2).minWidth(0));
    }

    /**
     * Returns a fresh node for the entire marker cell, including any ordered list number.
     * The index is zero-based in the original list, before empty items are skipped.
     */
    protected UiNode renderListMarker(ListBlock list, int index) {
        Boolean checked = list.tasks().isEmpty() ? null : list.tasks().get(index);
        String marker = checked == null ? theme.bulletMarker() : theme.taskMarker(checked);
        if (list.start() != null) marker = (list.start() + index) + "." + (checked == null ? "" : " " + marker);
        return Ui.text(marker).align(TextHorizontalAlign.END);
    }

    private UiNode renderTable(Table table) {
        int width = table.alignments().size();
        int rowCount = table.rows().size();
        Track[] columns = new Track[width];
        Arrays.fill(columns, Track.maxContent());
        UiNode[] cells = new UiNode[width * rowCount];
        int index = 0;
        for (var row : table.rows()) {
            boolean header = index == 0;
            for (int column = 0; column < width; column++) {
                cells[index++] = tableCell(row.get(column).content(), table.alignments().get(column), header);
            }
        }
        UiNode grid = Ui.custom(context -> paintTableLines(context, width, rowCount, cells))
            .add(cells)
            .style(s -> s.display(Display.GRID).columnTracks(columns).gap(TABLE_LINE_WIDTH)
                .border(TABLE_LINE_WIDTH).borderColor(theme.tableBorderColor())
                .width(Length.maxContent()).flexShrink(0));
        return horizontalBlock(grid);
    }

    private void paintTableLines(PaintContext context, int columns, int rows, UiNode[] cells) {
        if (columns <= 1 && rows <= 1) return;
        UiRect area = context.bounds();
        int left = area.left() + TABLE_LINE_WIDTH, right = area.right() - TABLE_LINE_WIDTH;
        int top = area.top() + TABLE_LINE_WIDTH, bottom = area.bottom() - TABLE_LINE_WIDTH;
        if (left >= right || top >= bottom) return;
        UiRect visible = context.visibleBounds();
        int color = theme.tableBorderColor();
        PaintCanvas canvas = context.canvas();
        for (int row = 0; row < rows - 1; row++) {
            int y = cells[row * columns].bounds().bottom();
            fillClipped(canvas, visible, left, y, right, y + TABLE_LINE_WIDTH, color);
        }
        boolean rtl = context.node().isRtl();
        for (int col = 0; col < columns - 1; col++) {
            UiRect cell = cells[col].bounds();
            int x = rtl ? cell.left() - TABLE_LINE_WIDTH : cell.right();
            fillClipped(canvas, visible, x, top, x + TABLE_LINE_WIDTH, bottom, color);
        }
    }

    private static void fillClipped(PaintCanvas canvas, UiRect clip, int left, int top, int right, int bottom, int color) {
        left = Math.max(left, clip.left());
        top = Math.max(top, clip.top());
        right = Math.min(right, clip.right());
        bottom = Math.min(bottom, clip.bottom());
        if (left < right && top < bottom) canvas.fillRect(left, top, right, bottom, color);
    }

    private UiNode tableCell(List<MarkdownInline> content, Table.Alignment alignment, boolean header) {
        if (header) content = List.of(new Styled(Style.STRONG, content));
        TextHorizontalAlign align = switch (alignment) {
            case NONE -> TextHorizontalAlign.START;
            case LEFT -> TextHorizontalAlign.LEFT;
            case CENTER -> TextHorizontalAlign.CENTER;
            case RIGHT -> TextHorizontalAlign.RIGHT;
        };
        return renderTableCell(content, align).style(s -> {
            // The grid owns both borders. Leave at least one content pixel after padding.
            float maxWidth = theme.tableCellMaxWidth() - 2 * TABLE_LINE_WIDTH;
            s.maxWidth(Math.max(2 * CELL_PADDING_X + 1, maxWidth)).padding(3, CELL_PADDING_X);
            if (header) s.backgroundColor(theme.tableHeaderBackground());
        });
    }

    /** Override to apply column alignment to a custom text node. */
    protected UiNode renderTableCell(List<MarkdownInline> content, TextHorizontalAlign alignment) {
        UiNode node = renderText(content, 0);
        if (node instanceof TextNode text) text.align(alignment);
        if (node instanceof HostTextNode text) text.align(alignment);
        return node;
    }

    /** Heading level zero denotes an ordinary paragraph. */
    protected UiNode renderText(List<MarkdownInline> content, int headingLevel) {
        if (headingLevel == 0 && content.size() == 1 && content.get(0) instanceof Text plain && !plain.text().isEmpty()) {
            return Ui.multilineText(plain.text());
        }
        RichText.Builder text = RichText.builder();
        append((span, target) -> text.append(span), content, baseStyle(headingLevel), null, false);
        return Ui.richText(text.build()).wrap(true).scale(textScale(headingLevel));
    }

    protected final double textScale(int headingLevel) {
        return headingLevel == 0 ? 1 : theme.headingScale(headingLevel);
    }

    /** Visits runs with link styling and targets for interactive hosts. The target is null outside a link. */
    protected final void forEachSpan(List<MarkdownInline> content, int headingLevel, BiConsumer<TextSpan, String> out) {
        append(out, content, baseStyle(headingLevel), null, true);
    }

    private TextSpan baseStyle(int headingLevel) {
        return headingLevel > 0 ? heading : BODY;
    }

    private void append(BiConsumer<TextSpan, String> out, List<MarkdownInline> content, TextSpan style,
                        String target, boolean styleLinks) {
        for (MarkdownInline inline : content) {
            if (inline instanceof Styled styled) {
                append(out, styled.content(), switch (styled.style()) {
                    case STRONG -> style.withBold(true);
                    case EMPHASIS -> style.withItalic(true);
                    case STRIKETHROUGH -> style.withStrikethrough(true);
                }, target, styleLinks);
            } else if (inline instanceof Link link) {
                TextSpan label = styleLinks ? style.withUnderline(true).withColor(theme.linkColor()) : style;
                append(out, link.label(), label, styleLinks ? link.target() : target, styleLinks);
            } else if (inline instanceof InlineImage image) {
                // Only an enclosing link is interactive, never a resource or a link inside its alt text.
                append(out, image.alt(), style, target, false);
            } else {
                String value = inline instanceof Code code ? code.text() : ((Text) inline).text();
                Integer color = inline instanceof Code ? Integer.valueOf(theme.codeColor()) : style.color();
                out.accept(new TextSpan(value, color, style.bold(), style.italic(), style.underline(), style.strikethrough()), target);
            }
        }
    }
}
