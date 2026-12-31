package dev.aika.guil.markdown;

import dev.aika.guil.Align;
import dev.aika.guil.Direction;
import dev.aika.guil.Size;
import dev.aika.guil.ui.*;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class MarkdownRtlTest implements PaintCanvas {
    private static final GcssStyleSheet SPACING = GcssStyleSheet.parse("""
        markdown blockquote { column-gap: 5px; }
        markdown blockquote-bar { width: 2px; background-color: #8794a8; }
        markdown pre > code { padding: 5px; }
        markdown ul, markdown ol { column-gap: 4px; }
        """);
    private record Fill(UiRect rect, int color) { }

    private final List<Fill> fills = new ArrayList<>();
    private final Map<String, Integer> textX = new HashMap<>();
    private double tx, sx = 1.0;

    private static final class SwitchableHost implements UiHost {
        Direction direction;

        SwitchableHost(Direction direction) { this.direction = direction; }

        @Override public Direction defaultDirection() { return direction; }
        @Override public TextMeasurer textMeasurer() {
            return text -> new Size(text.codePointCount(0, text.length()) * 5, 9);
        }
    }

    private void clearCanvas() {
        fills.clear();
        textX.clear();
    }

    private List<UiRect> fillsOf(int color) {
        return fills.stream().filter(f -> f.color() == color).map(Fill::rect).toList();
    }

    @Test
    void blockquotesAndNestedQuotesMirrorTheBarAndFollowDirectionChanges() {
        var page = Markdown.render("> outer\n> > inner\n> >\n> > word word word word word").styleSheet(SPACING);
        var root = Ui.scroll(page).style(s -> s.fill().direction(Direction.RTL));
        try (var runtime = new UiRuntime(scope -> root, new SwitchableHost(Direction.LTR), 100, 120)) {
            clearCanvas();
            runtime.render(this);
            var outer = page.children().get(0);
            var outerBar = outer.children().get(0);
            var outerBody = outer.children().get(1);
            var inner = outerBody.children().get(1);
            var innerBar = inner.children().get(0);
            var innerBody = inner.children().get(1);

            assertEquals(100, outerBar.bounds().right());
            assertEquals(98, outerBar.bounds().left());
            assertEquals(93, outerBody.bounds().right());
            assertEquals(0, outerBody.bounds().left());
            assertEquals(outer.bounds().height(), outerBar.bounds().height());
            assertEquals(93 - 25, textX.get("outer"));

            assertEquals(93, innerBar.bounds().right());
            assertEquals(91, innerBar.bounds().left());
            assertEquals(86, innerBody.bounds().right());
            assertEquals(inner.bounds().height(), innerBar.bounds().height());
            assertEquals(86 - 25, textX.get("inner"));
            assertTrue(innerBody.children().get(1).bounds().height() > 9);
            assertEquals(List.of(outerBar.bounds(), innerBar.bounds()), fillsOf(0xFF8794A8));

            root.style(s -> s.direction(Direction.LTR));
            clearCanvas();
            runtime.render(this);
            assertEquals(0, outerBar.bounds().left());
            assertEquals(2, outerBar.bounds().right());
            assertEquals(7, outerBody.bounds().left());
            assertEquals(7, textX.get("outer"));
            assertEquals(7, innerBar.bounds().left());
            assertEquals(9, innerBar.bounds().right());
            assertEquals(14, innerBody.bounds().left());
            assertEquals(14, textX.get("inner"));
        }
    }

    @Test
    void wideCodeAndTablesInsideRtlQuotesStayWithinTheQuoteBody() {
        var page = Markdown.render("> ```\n> 012345678901234567890123456789\n> ```\n>\n> | A | B | C |\n> | --- | --- | --- |\n> | one | two | three hundred |")
            .styleSheet(SPACING);
        var root = Ui.scroll(page).style(s -> s.fill().direction(Direction.RTL));
        try (var runtime = new UiRuntime(scope -> root, new SwitchableHost(Direction.RTL), 70, 120)) {
            runtime.render(this);
            var quote = page.children().get(0);
            var bar = quote.children().get(0);
            var body = quote.children().get(1);
            var code = (ScrollView) body.children().get(0);
            var table = (ScrollView) body.children().get(1);

            assertEquals(70, bar.bounds().right());
            assertEquals(63, body.bounds().right());
            assertEquals(63, code.bounds().width());
            assertEquals(63, table.bounds().width());
            assertTrue(code.maxScrollX() > 0);
            assertTrue(table.maxScrollX() > 0);
            assertEquals(Direction.LTR, code.direction());
            assertEquals(Direction.RTL, table.direction());
        }
    }

    @Test
    void fencedCodeDirectionCanBeOverriddenAndRestoredWithoutChangingTableDirection() {
        var page = Markdown.render("```\n01234567890123456789\n```\n\nA | B\n--- | ---\none | two");
        var root = Ui.scroll(page).style(s -> s.fill().direction(Direction.RTL));
        var code = (ScrollView) page.children().get(0);
        var table = (ScrollView) page.children().get(1);
        try (var runtime = new UiRuntime(scope -> root, new SwitchableHost(Direction.LTR), 70, 120)) {
            runtime.render(this);
            assertEquals(Direction.LTR, code.direction());
            assertEquals(0, textX.get("01234567890123456789"));
            assertEquals(Direction.RTL, table.direction());

            page.styleSheet(GcssStyleSheet.parse("markdown pre { direction: rtl; }"));
            runtime.layout();
            assertEquals(Direction.RTL, code.direction());
            assertEquals(Direction.RTL, table.direction());

            page.styleSheet(SPACING);
            runtime.layout();
            assertEquals(Direction.LTR, code.direction());
            assertEquals(Direction.RTL, table.direction());
        }
    }

    @Test
    void fencedCodeBlocksStayLeftToRightAndScrollFromTheLeftInsideRtlDocuments() {
        var page = Markdown.render("```\n  head\n  01234567890123456789\n```\n\n" + "שורה.\n\n".repeat(8)).styleSheet(SPACING);
        var view = Ui.scroll(page).scrollStep(4).style(s -> s.fill().direction(Direction.RTL));
        var code = (ScrollView) page.children().get(0);
        try (var runtime = new UiRuntime(scope -> view, new SwitchableHost(Direction.RTL), 180, 120)) {
            clearCanvas();
            runtime.render(this);
            assertEquals(Direction.LTR, code.direction());
            assertFalse(code.isRtl());
            assertEquals(0, code.maxScrollX());
            assertEquals(5, textX.get("  head"));
            assertEquals(5, textX.get("  01234567890123456789"));

            runtime.resize(70, 64);
            clearCanvas();
            runtime.render(this);
            assertTrue(code.maxScrollX() > 0);
            assertEquals(0, code.scrollX());
            assertEquals(5, textX.get("  head"));

            assertTrue(runtime.mouseScroll(20, 10, 0, -1));
            assertEquals(4, view.scrollY());
            assertEquals(0, code.scrollX());

            assertTrue(runtime.mouseScroll(20, 10, -1, 0));
            assertTrue(code.scrollX() > 0);
            clearCanvas();
            runtime.render(this);
            assertTrue(textX.get("  head") < 5);
        }
    }

    @Test
    void listsAndNestedListsPlaceMarkersOnTheRightAndAlignNextToTheBody() {
        var theme = MarkdownTheme.builder().bulletMarker("•").taskMarkers("□", "■").build();
        var renderer = new MarkdownRenderer(theme) {
            @Override protected UiNode renderListMarker(MarkdownBlock.ListBlock list, int index) {
                if (list.start() == null && Boolean.TRUE.equals(list.tasks().get(index))) {
                    return Ui.spacer(6).style(s -> s.justifySelf(Align.END).backgroundColor(0xFF123456));
                }
                return super.renderListMarker(list, index);
            }
        };
        var page = renderer.render("- [ ] todo\n  - nested\n- [x] done\n8. first\n9. second\n10. third").styleSheet(SPACING);
        var root = Ui.scroll(page).style(s -> s.fill().direction(Direction.RTL));
        try (var runtime = new UiRuntime(scope -> root, new SwitchableHost(Direction.LTR), 180, 200)) {
            clearCanvas();
            runtime.render(this);

            var bulletList = page.children().get(0);
            var bulletCells = bulletList.children();
            var todoMarker = bulletCells.get(0);
            var todoBody = bulletCells.get(1);
            var doneMarker = bulletCells.get(2);
            var doneBody = bulletCells.get(3);
            assertEquals(180, todoMarker.bounds().right());
            assertEquals(todoBody.bounds().right() + 4, todoMarker.bounds().left());
            assertEquals(todoBody.bounds().right(), doneBody.bounds().right());
            assertEquals(todoMarker.bounds().left(), doneMarker.bounds().left());
            assertEquals(todoBody.bounds().right() - 20, textX.get("todo"));
            assertEquals(doneBody.bounds().right() - 20, textX.get("done"));

            var nestedList = todoBody.children().get(1);
            var nestedMarker = nestedList.children().get(0);
            var nestedBody = nestedList.children().get(1);
            assertEquals(todoBody.bounds().right(), nestedMarker.bounds().right());
            assertEquals(nestedBody.bounds().right() + 4, nestedMarker.bounds().left());
            assertEquals(nestedBody.bounds().right() - 30, textX.get("nested"));

            var orderedList = page.children().get(1);
            var orderedCells = orderedList.children();
            var m8 = orderedCells.get(0);
            var b8 = orderedCells.get(1);
            var m10 = orderedCells.get(4);
            var b10 = orderedCells.get(5);
            assertEquals(180, m10.bounds().right());
            assertEquals(165, m10.bounds().left());
            assertEquals(b8.bounds().right() + 4, m8.bounds().left());
            assertEquals(b8.bounds().right(), b10.bounds().right());
            assertEquals(165, textX.get("8."));
            assertEquals(165, textX.get("9."));
            assertEquals(165, textX.get("10."));
            assertEquals(161 - 25, textX.get("first"));
            assertEquals(161 - 25, textX.get("third"));

            root.style(s -> s.direction(Direction.LTR));
            clearCanvas();
            runtime.render(this);
            assertEquals(0, m10.bounds().left());
            assertEquals(5, textX.get("8."));
            assertEquals(0, textX.get("10."));
            assertEquals(19, textX.get("first"));
        }
    }

    @Test
    void tableReversesColumnsDrawsOnePixelBordersAndDistinguishesDefaultFromPhysicalAlignments() {
        var theme = MarkdownTheme.builder().tableBorderColor(0xFFAABBCC).tableHeaderBackground(0xFF112233)
            .tableCellPadding(3, 5).build();
        var page = new MarkdownRenderer(theme).render(
            "| Default | LeftLabel | MidLabel | RightLabel |\n"
                + "| --- | :--- | :---: | ---: |\n"
                + "| אב | A | B | C |"
        );
        var root = Ui.scroll(page).style(s -> s.fill().direction(Direction.RTL));
        var table = (ScrollView) page.children().get(0);
        var grid = table.children().get(0);
        var cells = grid.children();
        try (var runtime = new UiRuntime(scope -> root, new SwitchableHost(Direction.LTR), 320, 120)) {
            clearCanvas();
            runtime.render(this);

            assertEquals(0, table.maxScrollX());
            assertEquals(320, grid.bounds().right());
            // Columns flow right-to-left: col 0 is rightmost, col 3 is leftmost.
            for (int c = 0; c < 3; c++) {
                assertEquals(cells.get(c).bounds().left() - 1, cells.get(c + 1).bounds().right());
            }
            assertEquals(cells.get(0).bounds().bottom() + 1, cells.get(4).bounds().top());

            // NONE -> START (right in RTL), LEFT -> left, CENTER -> center, RIGHT -> right.
            assertEquals(TextHorizontalAlign.START, ((TextNode) cells.get(4)).align());
            assertEquals(TextHorizontalAlign.LEFT, ((TextNode) cells.get(5)).align());
            assertEquals(TextHorizontalAlign.CENTER, ((TextNode) cells.get(6)).align());
            assertEquals(TextHorizontalAlign.RIGHT, ((TextNode) cells.get(7)).align());

            assertEquals(cells.get(4).bounds().right() - 5 - 10, textX.get("אב"));
            assertEquals(cells.get(5).bounds().left() + 5, textX.get("A"));
            int midContent = cells.get(6).bounds().width() - 10;
            assertEquals(cells.get(6).bounds().left() + 5 + (midContent - 5) / 2, textX.get("B"));
            assertEquals(cells.get(7).bounds().right() - 5 - 5, textX.get("C"));

            // Exact outer 4 borders + 1 horizontal divider + 3 vertical dividers, no double borders.
            UiRect g = grid.bounds();
            List<UiRect> expectedBorders = List.of(
                new UiRect(g.left(), g.top(), g.right(), g.top() + 1),
                new UiRect(g.left(), g.bottom() - 1, g.right(), g.bottom()),
                new UiRect(g.left(), g.top(), g.left() + 1, g.bottom()),
                new UiRect(g.right() - 1, g.top(), g.right(), g.bottom()),
                new UiRect(g.left() + 1, cells.get(0).bounds().bottom(), g.right() - 1, cells.get(0).bounds().bottom() + 1),
                new UiRect(cells.get(0).bounds().left() - 1, g.top() + 1, cells.get(0).bounds().left(), g.bottom() - 1),
                new UiRect(cells.get(1).bounds().left() - 1, g.top() + 1, cells.get(1).bounds().left(), g.bottom() - 1),
                new UiRect(cells.get(2).bounds().left() - 1, g.top() + 1, cells.get(2).bounds().left(), g.bottom() - 1)
            );
            assertEquals(expectedBorders, fillsOf(theme.tableBorderColor()));

            // Flipping to LTR mirrors columns and moves NONE (START) to the left while LEFT/RIGHT stay physical.
            root.style(s -> s.direction(Direction.LTR));
            clearCanvas();
            runtime.render(this);
            assertEquals(0, grid.bounds().left());
            for (int c = 0; c < 3; c++) {
                assertEquals(cells.get(c).bounds().right() + 1, cells.get(c + 1).bounds().left());
            }
            assertEquals(cells.get(4).bounds().left() + 5, textX.get("אב"));
            assertEquals(cells.get(5).bounds().left() + 5, textX.get("A"));
            assertEquals(cells.get(7).bounds().right() - 5 - 5, textX.get("C"));
        }
    }

    @Test
    void rtlTableScrollsFromTheRightEdgeReservesTrackAndResetsWhenItFits() {
        var theme = MarkdownTheme.builder().tableBorderColor(0xFFAABBCC).tableCellPadding(3, 5).blockGap(6).build();
        var page = new MarkdownRenderer(theme).render("| ColA | ColB | ColC |\n| --- | :---: | ---: |\n| First | Middle | Last |\nBelow.");
        var view = Ui.scroll(page).style(s -> s.fill().direction(Direction.RTL));
        view.theme(UiTheme.builder().metrics(m -> m.scrollbarThickness(9)).build());
        var table = (ScrollView) page.children().get(0);
        var grid = table.children().get(0);
        var cells = grid.children();
        var first = cells.get(0);
        var last = cells.get(2);
        try (var runtime = new UiRuntime(scope -> view, new SwitchableHost(Direction.RTL), 220, 100)) {
            runtime.render(this);
            assertEquals(0, table.maxScrollX());
            assertEquals(0, table.bounds().bottom() - grid.bounds().bottom());

            runtime.resize(65, 55);
            runtime.render(this);
            assertEquals(65, table.bounds().width());
            assertTrue(table.maxScrollX() > 0);
            assertEquals(0, table.scrollX());
            assertEquals(9, table.bounds().bottom() - grid.bounds().bottom());
            assertEquals(table.bounds().right() - 1, first.bounds().right());
            assertTrue(last.bounds().right() <= table.bounds().left());

            assertTrue(runtime.mouseScroll(20, 10, 100, 0));
            runtime.render(this);
            assertEquals(table.maxScrollX(), table.scrollX());
            assertEquals(table.bounds().left() + 1, last.bounds().left());
            assertEquals(0, view.scrollY());

            // Drag horizontal thumb back to the right edge (scrollX = 0 in RTL); stay right of the outer RTL vertical bar.
            int trackY = table.bounds().bottom() - 2;
            assertTrue(runtime.mouseDown(12, trackY, 0));
            assertTrue(runtime.mouseDrag(64, trackY, 0, 52, 0));
            runtime.mouseUp(64, trackY, 0);
            runtime.render(this);
            assertEquals(0, table.scrollX());
            assertEquals(table.bounds().right() - 1, first.bounds().right());

            runtime.resize(220, 100);
            runtime.render(this);
            assertEquals(0, table.scrollX());
            assertEquals(0, table.maxScrollX());
            assertEquals(0, table.bounds().bottom() - grid.bounds().bottom());
        }
    }

    @Test
    void hostDefaultDirectionAndInvalidateDirectionReflowMountedMarkdown() {
        var host = new SwitchableHost(Direction.RTL);
        var theme = MarkdownTheme.builder().headingScale(1, 2).build();
        var page = new MarkdownRenderer(theme).render(
            "# אב\n**גד** `id` הו\n![alt](img:a)\n> note\n- item\n```\n  code\n```"
        ).styleSheet(SPACING);
        try (var runtime = new UiRuntime(scope -> Ui.scroll(page).style(s -> s.fill()), host, 180, 200)) {
            clearCanvas();
            runtime.render(this);

            // Scaled heading (2x, "אב" = 10px * 2 = 20px) right-aligns to 180.
            assertEquals(180 - 20, textX.get("אב"));
            // Rich inline spans place RTL runs right-to-left around inline code.
            assertTrue(textX.get("גד") > textX.get("id"));
            assertTrue(textX.get("id") > textX.get(" הו"));
            // Standalone image alt right-aligns.
            assertEquals(180 - 15, textX.get("alt"));
            // Quote bar on right, list marker on right, code stays LTR on left.
            assertEquals(180, page.children().get(3).children().get(0).bounds().right());
            assertEquals(180, page.children().get(4).children().get(0).bounds().right());
            assertEquals(5, textX.get("  code"));

            host.direction = Direction.LTR;
            runtime.invalidateDirection();
            clearCanvas();
            runtime.render(this);
            assertEquals(0, textX.get("אב"));
            assertTrue(textX.get("גד") < textX.get("id"));
            assertTrue(textX.get("id") < textX.get(" הו"));
            assertEquals(0, textX.get("alt"));
            assertEquals(0, page.children().get(3).children().get(0).bounds().left());
            assertEquals(0, page.children().get(4).children().get(0).bounds().left());
            assertEquals(5, textX.get("  code"));
        }
    }

    @Test
    void hostTextTableCellsReceivePhysicalAlignmentInRtlAndLtr() {
        var paintedAligns = new HashMap<String, TextHorizontalAlign>();
        var renderer = new MarkdownRenderer(MarkdownTheme.DEFAULT) {
            @Override protected UiNode renderText(MarkdownText text) {
                String label = text.content().richText().plainText();
                return Ui.hostText(new HostText() {
                    @Override public Size measure(float maxWidth, boolean wrap) {
                        return new Size(label.length() * 5, 9);
                    }

                    @Override public void paint(PaintContext context, UiRect area, boolean wrap, TextHorizontalAlign align) {
                        paintedAligns.put(label, align);
                    }
                }).wrap(true);
            }
        };
        var page = renderer.render("| D | L | C | R |\n| --- | :--- | :---: | ---: |\n| d | l | c | r |");
        var root = Ui.scroll(page).style(s -> s.fill().direction(Direction.RTL));
        try (var runtime = new UiRuntime(scope -> root, new SwitchableHost(Direction.LTR), 200, 80)) {
            runtime.render(this);
            assertEquals(TextHorizontalAlign.END, paintedAligns.get("d"));
            assertEquals(TextHorizontalAlign.START, paintedAligns.get("l"));
            assertEquals(TextHorizontalAlign.CENTER, paintedAligns.get("c"));
            assertEquals(TextHorizontalAlign.END, paintedAligns.get("r"));

            paintedAligns.clear();
            root.style(s -> s.direction(Direction.LTR));
            runtime.render(this);
            assertEquals(TextHorizontalAlign.START, paintedAligns.get("d"));
            assertEquals(TextHorizontalAlign.START, paintedAligns.get("l"));
            assertEquals(TextHorizontalAlign.CENTER, paintedAligns.get("c"));
            assertEquals(TextHorizontalAlign.END, paintedAligns.get("r"));
        }
    }

    @Override public boolean supportsTransforms() { return true; }
    @Override public void pushTransform(double translateX, double translateY, double scale, double alpha) {
        tx = translateX;
        sx = scale;
    }
    @Override public void popTransform() { tx = 0; sx = 1.0; }
    @Override public void fillRect(int l, int t, int r, int b, int color) {
        fills.add(new Fill(new UiRect(l, t, r, b), color));
    }
    @Override public void drawText(String text, int x, int y, int color, boolean shadow) {
        drawSpan(TextSpan.of(text), x, y, color, shadow);
    }
    @Override public void drawSpan(TextSpan span, int x, int y, int color, boolean shadow) {
        textX.put(span.text(), (int) Math.round(tx + x * sx));
    }
    @Override public void pushClip(int l, int t, int r, int b) { }
    @Override public void popClip() { }
}
