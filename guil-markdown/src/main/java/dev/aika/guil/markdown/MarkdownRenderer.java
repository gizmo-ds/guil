package dev.aika.guil.markdown;

import dev.aika.guil.Direction;
import dev.aika.guil.Display;
import dev.aika.guil.Length;
import dev.aika.guil.Track;
import dev.aika.guil.ui.HostTextNode;
import dev.aika.guil.ui.PaintCanvas;
import dev.aika.guil.ui.PaintContext;
import dev.aika.guil.ui.ScrollView;
import dev.aika.guil.ui.TextHorizontalAlign;
import dev.aika.guil.ui.TextNode;
import dev.aika.guil.ui.Ui;
import dev.aika.guil.ui.UiNode;
import dev.aika.guil.ui.UiRect;

import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.stream.IntStream;

import static dev.aika.guil.markdown.MarkdownBlock.*;

/**
 * Builds a fresh node tree on each render. The default nodes show non-interactive link labels and image alt text.
 * Both renderers expose a {@code markdown} root with {@code h1}–{@code h6}, {@code p}, {@code blockquote},
 * {@code pre}, {@code table}, {@code ul}, {@code ol} and {@code li} descendants. Inline {@code strong},
 * {@code em}, {@code del}, {@code a} and {@code code} are semantic elements inside their text node.
 * Formatting comes from the caller's stylesheet or explicit theme, not the Markdown syntax.
 */
public class MarkdownRenderer {
    public static final MarkdownRenderer DEFAULT = new MarkdownRenderer(MarkdownTheme.DEFAULT);
    private static final String[] TEXT_TYPES = {"p", "h1", "h2", "h3", "h4", "h5", "h6"};
    private static final String EMPTY_DOCUMENT = "guil.markdown.emptyDocument";
    private static final int TABLE_LINE_WIDTH = 1;
    private final MarkdownTheme theme;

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
        return Ui.column(blocks).styleType("markdown").defaultStyle(s -> {
            s.minWidth(0).fillWidth();
            if (theme.blockGap() > 0) s.gap(theme.blockGap());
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
     * Use descendant selectors: virtual rows introduce wrappers between the root and its blocks.
     * To skip gaps around omitted blocks, theme spacing is top padding on {@code markdown-row} wrappers,
     * not a list gap. CSS {@code gap} on the viewport adds space between all rows, even omitted ones.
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
                    : Ui.column(child).styleType("markdown-row").defaultStyle(s -> s.minWidth(0).fillWidth().paddingTop(gap));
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
                    if (row != null) row.defaultStyle(s -> s.paddingTop(0));
                    pendingGap = null;
                }
            }
        }
        var rows = new Rows();
        return Ui.variableVirtualList(ids, rows::estimate, id -> id, rows::build)
            .styleType("markdown").defaultStyle(s -> s.minWidth(0).fillWidth());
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

    private float headingGap(MarkdownBlock block) {
        return block instanceof Heading h ? theme.headingGap(h.level()) : 0;
    }

    private UiNode spaceHeading(UiNode child, MarkdownBlock block, boolean first) {
        if (child == null || first) return child;
        float gap = headingGap(block);
        return gap == 0 ? child : child.defaultStyle(s -> s.paddingTop(gap));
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
        if (block instanceof Paragraph p) return textBlock(p.content(), 0);
        if (block instanceof Heading h) return textBlock(h.content(), h.level());
        if (block instanceof Divider) return Ui.column().styleType("hr");
        if (block instanceof CodeBlock code) return renderCode(code);
        if (block instanceof Table table) return renderTable(table);
        if (block instanceof Image image) return image.alt().isBlank() ? null : Ui.multilineText(image.alt()).styleType("img");
        if (block instanceof Quote quote) return renderQuote(quote);
        return renderList((ListBlock) block);
    }

    private UiNode textBlock(List<MarkdownInline> content, int level) {
        UiNode node = renderText(new MarkdownText(content, level, theme));
        if (node == null) return null;
        if (level > 0 && theme.headingColor() != null) node.defaultStyle(s -> s.textColor(theme.headingColor()));
        return node.styleType(TEXT_TYPES[level]);
    }

    private UiNode renderQuote(Quote quote) {
        UiNode body = render(quote.body());
        if (isEmptyDocument(body)) return null;
        UiNode bar = Ui.column().styleType("blockquote-bar").defaultStyle(s -> {
            s.flexShrink(0);
            if (theme.quoteBarColor() != null) s.width(1).backgroundColor(theme.quoteBarColor());
        });
        return Ui.row(bar, body.styleType("blockquote-body")).styleType("blockquote")
            .defaultStyle(s -> s.minWidth(0).fillWidth());
    }

    private UiNode renderCode(CodeBlock code) {
        String[] lines = code.code().split("\n", -1);
        UiNode[] rows = new UiNode[lines.length];
        for (int i = 0; i < lines.length; i++) rows[i] = Ui.text(lines[i]);
        UiNode body = Ui.column(rows).styleType("code").defaultStyle(s -> s.flexShrink(0));
        return horizontalBlock(body).styleType("pre").defaultStyle(s -> {
            s.direction(Direction.LTR);
            if (theme.codeBackground() != null) s.backgroundColor(theme.codeBackground());
            if (theme.codeColor() != null) s.textColor(theme.codeColor());
        });
    }

    private static ScrollView horizontalBlock(UiNode content) {
        return Ui.scrollHorizontal(content).verticalWheelAsHorizontal(false)
            .reserveHorizontalScrollbar(true).defaultStyle(s -> s.minWidth(0));
    }

    private UiNode renderList(ListBlock list) {
        UiNode[] cells = new UiNode[list.items().size() * 2];
        int count = 0;
        for (int i = 0; i < list.items().size(); i++) {
            UiNode body = render(list.items().get(i));
            if (isEmptyDocument(body) && !list.tasks().containsKey(i)) continue;
            cells[count++] = Objects.requireNonNull(renderListMarker(list, i), "renderListMarker returned null");
            cells[count++] = body.styleType("li");
        }
        if (count == 0) return null;
        return Ui.grid(renderedNodes(cells, count)).styleType(list.start() == null ? "ul" : "ol").defaultStyle(s -> {
            s.columnTracks(Track.maxContent(), Track.minmax(Track.px(0), Track.fr(1))).minWidth(0);
            if (theme.blockGap() > 0) s.gapY(theme.blockGap() / 2);
        });
    }

    /**
     * Returns a fresh node for the entire marker cell, including any ordered list number.
     * The index is zero-based in the original list, before empty items are skipped.
     */
    protected UiNode renderListMarker(ListBlock list, int index) {
        Boolean checked = list.tasks().isEmpty() ? null : list.tasks().get(index);
        String marker = checked == null ? theme.bulletMarker() : theme.taskMarker(checked);
        if (list.start() != null) marker = (list.start() + index) + "." + (checked == null ? "" : " " + marker);
        return Ui.text(marker).align(TextHorizontalAlign.END).styleType("marker");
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
        boolean rules = theme.tableBorderColor() != null;
        UiNode grid = rules ? Ui.custom(context -> paintTableLines(context, width, rowCount, cells)).add(cells)
            : Ui.grid(cells);
        grid.styleType("table-grid").defaultStyle(s -> {
            s.display(Display.GRID).columnTracks(columns).width(Length.maxContent()).flexShrink(0);
            if (rules) s.gap(TABLE_LINE_WIDTH).border(TABLE_LINE_WIDTH);
        });
        ScrollView view = horizontalBlock(grid).styleType("table");
        if (rules) view.defaultStyle(s -> s.borderColor(theme.tableBorderColor()));
        return view;
    }

    private static void paintTableLines(PaintContext context, int columns, int rows, UiNode[] cells) {
        // The table owns the color, but all rules must scroll and clip with its grid.
        Integer color = context.node().parent().style().borderColor();
        if (color == null) return;
        UiRect area = context.bounds();
        int left = area.left() + TABLE_LINE_WIDTH, right = area.right() - TABLE_LINE_WIDTH;
        int top = area.top() + TABLE_LINE_WIDTH, bottom = area.bottom() - TABLE_LINE_WIDTH;
        if (left >= right || top >= bottom) return;
        UiRect visible = context.visibleBounds();
        PaintCanvas canvas = context.canvas();
        fillClipped(canvas, visible, area.left(), area.top(), area.right(), top, color);
        fillClipped(canvas, visible, area.left(), bottom, area.right(), area.bottom(), color);
        fillClipped(canvas, visible, area.left(), area.top(), left, area.bottom(), color);
        fillClipped(canvas, visible, right, area.top(), area.right(), area.bottom(), color);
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
        TextHorizontalAlign align = switch (alignment) {
            case NONE -> TextHorizontalAlign.START;
            case LEFT -> TextHorizontalAlign.LEFT;
            case CENTER -> TextHorizontalAlign.CENTER;
            case RIGHT -> TextHorizontalAlign.RIGHT;
        };
        UiNode cell = renderTableCell(new MarkdownText(content, 0, theme), align).styleType(header ? "th" : "td");
        float x = theme.tableCellPaddingX(), y = theme.tableCellPaddingY();
        if (x == 0 && y == 0 && theme.tableCellMaxWidth() == null && (!header || theme.tableHeaderBackground() == null)) {
            return cell;
        }
        return cell.defaultStyle(s -> {
            if (x > 0 || y > 0) s.padding(y, x);
            if (theme.tableCellMaxWidth() != null) {
                float borders = theme.tableBorderColor() == null ? 0 : 2 * TABLE_LINE_WIDTH;
                s.maxWidth(Math.max(2 * x + 1, theme.tableCellMaxWidth() - borders));
            }
            if (header && theme.tableHeaderBackground() != null) s.backgroundColor(theme.tableHeaderBackground());
        });
    }

    /** Override to apply column alignment to a custom text node. */
    protected UiNode renderTableCell(MarkdownText content, TextHorizontalAlign alignment) {
        UiNode node = renderText(content);
        if (node instanceof TextNode text) text.align(alignment);
        if (node instanceof HostTextNode text) text.align(alignment);
        return node;
    }

    /** Override to supply a native layout or handle links using source run indices. */
    protected UiNode renderText(MarkdownText text) {
        return Ui.inlineText(text.content()).wrap(true).scale(text.scale());
    }
}
