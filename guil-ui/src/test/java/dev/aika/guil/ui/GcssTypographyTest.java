package dev.aika.guil.ui;

import dev.aika.guil.Align;
import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GcssTypographyTest {
    private static final UiHost HOST = () -> new TextMeasurer() {
        @Override public Size measure(String text) { return new Size(4 * text.codePointCount(0, text.length()), 10); }
        @Override public Size measure(TextSpan span) {
            float advance = span.bold() ? 6 : 4;
            if ("Wide".equals(span.fontFamily())) advance += 2;
            return new Size(advance * span.text().codePointCount(0, span.text().length()), 10);
        }
    };

    @Test
    void inheritedFontPropertiesAndOverridesUpdateBothPaintAndLayout() {
        TextNode node = Ui.text("ab").style("font-weight: 500");
        UiNode row = Ui.row(node).style(s -> s.alignItems(Align.START)).style(
            "font-style: italic; font-weight: bold; font-size: 20px; line-height: 1.5; font-family: Wide");
        try (var runtime = new UiRuntime(scope -> row, HOST, 120, 60)) {
            Canvas canvas = new Canvas();
            runtime.render(canvas);
            assertEquals(24, node.bounds().width());
            assertEquals(30, node.bounds().height());
            Draw draw = canvas.draws.get(0);
            assertEquals("Wide", draw.span.fontFamily());
            assertEquals(500, draw.span.fontWeight());
            assertTrue(draw.span.italic());
            assertEquals(2, draw.scale);
            row.style("font-size: 10px; line-height: 120%; font-family: 'Small Font', sans-serif");
            canvas.draws.clear();
            runtime.render(canvas);
            assertEquals(8, node.bounds().width());
            assertEquals(12, node.bounds().height());
            assertEquals("Small Font, sans-serif", canvas.draws.get(0).span.fontFamily());
            assertFalse(canvas.draws.get(0).span.italic());
        }
    }

    @Test
    void foldingAndTransformPreserveSourceSpanHitTargetsAndStyles() {
        TextSpan first = TextSpan.colored("  ab  ", 0xff334455).withItalic(true);
        TextNode node = Ui.richText(RichText.of(first, TextSpan.of("\n   cd  ").withBold(true)))
            .style("white-space: normal; text-transform: uppercase; width: 15px; text-align: right");
        try (var runtime = new UiRuntime(scope -> Ui.column(node), HOST, 60, 60)) {
            Canvas canvas = new Canvas();
            runtime.render(canvas);
            assertEquals(List.of("AB", "CD"), canvas.texts());
            assertEquals(7, canvas.draws.get(0).x);
            assertEquals(3, canvas.draws.get(1).x);
            assertEquals(0, node.runIndexAt(8, 5));
            assertEquals(1, node.runIndexAt(4, 15));
            assertEquals(first.color(), canvas.draws.get(0).span.color());
            assertTrue(canvas.draws.get(0).span.italic());
            assertTrue(canvas.draws.get(1).span.bold());
            assertSame(first, node.richText().spans().get(0));
        }
    }

    @Test
    void nowrapEllipsisAndBreakWordUseDifferentLineBreaks() {
        TextNode node = Ui.multilineText("abcdef").style("width:12px; white-space:nowrap; text-overflow:ellipsis");
        try (var runtime = new UiRuntime(scope -> Ui.column(node), HOST, 60, 60)) {
            Canvas canvas = new Canvas();
            runtime.render(canvas);
            assertEquals(List.of("ab…"), canvas.texts());
            assertEquals("abcdef", node.text());
            node.style("width:12px; white-space:normal; overflow-wrap: normal");
            canvas.draws.clear();
            runtime.render(canvas);
            assertEquals(List.of("abcdef"), canvas.texts());
            node.style("width:12px; white-space:normal; overflow-wrap:anywhere");
            canvas.draws.clear();
            runtime.render(canvas);
            assertEquals(List.of("abc", "def"), canvas.texts());
            assertEquals(20, node.bounds().height());
        }
    }

    @Test
    void spacingDecorationShadowAndExplicitNewlinesShareMeasuredPositions() {
        TextNode node = Ui.text("a\nbc").style("white-space:pre; line-height:14px; letter-spacing:2px; "
            + "text-decoration: underline 2px #0000ff; text-shadow: 1px 2px #ff0000");
        try (var runtime = new UiRuntime(scope -> Ui.row(node).style(s -> s.alignItems(Align.START)), HOST, 100, 60)) {
            Canvas canvas = new Canvas();
            runtime.render(canvas);
            assertEquals(12, node.bounds().width());
            assertEquals(28, node.bounds().height());
            assertEquals(List.of("a", "a", "b", "b", "c", "c"), canvas.texts());
            assertEquals(0xffff0000, canvas.draws.get(0).color);
            assertEquals(1, canvas.draws.get(0).x);
            assertEquals(4, canvas.draws.get(0).y);
            assertEquals(6, canvas.draws.get(5).x);
            assertEquals(16, canvas.draws.get(5).y);
            assertTrue(canvas.blueLines.contains(new UiRect(0, 24, 12, 26)));
        }
    }

    @Test
    void nestedInlineElementsComposeAndReflowWithoutReplacingSourceText() {
        TextNode node = Ui.inlineText(InlineContent.builder().append("a").open("strong").open("link")
            .append("b").close().close().build()).id("copy");
        UiNode row = Ui.row(node).styleSheet(GcssStyleSheet.parse("""
            #copy > strong { font-weight:bold; --ink:#123456 }
            #copy strong > link { color:var(--ink) }
            #copy > link { color:red }
            """));
        try (var runtime = new UiRuntime(scope -> row, HOST, 80, 40)) {
            Canvas canvas = new Canvas();
            runtime.render(canvas);
            assertEquals(10, node.bounds().width());
            assertEquals(0xff123456, canvas.draws.get(1).color);
            assertTrue(canvas.draws.get(1).span.bold());
            assertEquals(1, node.runIndexAt(9, 5));
            row.styleSheet(null);
            runtime.layout();
            assertEquals(8, node.bounds().width());
            assertEquals(-1, node.runIndexAt(9, 5));
        }
    }

    @Test
    void replacingInlineElementsWithIdenticalTextReflowsAndCancelsTheOldPress() {
        var plain = InlineContent.builder().append("ab").build();
        var strong = InlineContent.builder().open("strong").append("ab").close().build();
        var clicks = new ArrayList<Integer>();
        TextNode node = Ui.inlineText(plain).onRunClick(clicks::add);
        assertSame(plain, node.inlineContent());
        var row = Ui.row(node).styleSheet(GcssStyleSheet.parse("strong { font-weight: bold; color: red; }"));
        try (var runtime = new UiRuntime(scope -> row, HOST, 80, 40)) {
            runtime.layout();
            assertEquals(8, node.bounds().width());
            var before = node.resolvedText();
            assertTrue(runtime.mouseDown(2, 5, 0));
            node.inlineContent(strong);
            var canvas = new Canvas();
            runtime.render(canvas);
            runtime.mouseUp(2, 5, 0);
            assertTrue(clicks.isEmpty());
            assertEquals(12, node.bounds().width());
            assertEquals(0xffff0000, canvas.draws.get(0).color);
            assertEquals(0, node.runIndexAt(11, 5));
            assertSame(strong, node.resolvedText().content());
            assertTrue(node.resolvedText().metricsRevision() > before.metricsRevision());
            assertTrue(runtime.mouseDown(2, 5, 0));
            runtime.mouseUp(2, 5, 0);
            assertEquals(List.of(0), clicks);

            node.richText(strong.richText());
            runtime.layout();
            assertNull(node.inlineContent());
            assertNull(node.resolvedText());
            assertEquals(8, node.bounds().width());
            node.inlineContent(strong).text("ab");
            assertNull(node.inlineContent());
        }
    }

    @Test
    void boundInlineContentTracksRunsAndResubscribesOnRemount() {
        var state = new java.util.concurrent.atomic.AtomicReference<State<String>>();
        UiNode row = Ui.row().styleSheet(GcssStyleSheet.parse("strong { font-weight: bold; }"));
        try (var runtime = new UiRuntime(scope -> {
            state.set(scope.state("a"));
            return row.add(Ui.inlineText(state.get(), value -> InlineContent.builder().append("-")
                .open("strong").append(value).close().build()));
        }, HOST, 80, 40)) {
            TextNode node = (TextNode) row.children().get(0);
            runtime.layout();
            assertEquals("-a", node.text());
            assertEquals(10, node.bounds().width());
            state.get().set("bcd");
            runtime.layout();
            assertEquals("-bcd", node.richText().plainText());
            assertEquals(22, node.bounds().width());
            assertEquals(1, node.runIndexAt(21, 5));
            assertTrue(node.resolvedText().run(1).span().bold());
            row.remove(node);
            state.get().set("e");
            assertEquals("-bcd", node.text());
            row.add(node);
            runtime.layout();
            assertEquals("-e", node.text());
            assertEquals(10, node.bounds().width());
        }
    }

    @Test
    void nativeContentReceivesTheSameFontForLayoutAndPaint() {
        class Native implements HostText {
            UiStyle measured;
            TextHorizontalAlign alignment;
            @Override public Size measure(float maxWidth, boolean wrap) { return new Size(6, 10); }
            @Override public Size measure(float maxWidth, boolean wrap, UiStyle style) {
                assertFalse(wrap);
                measured = style;
                return measure(maxWidth, wrap);
            }
            @Override public void paint(PaintContext context, UiRect bounds, boolean wrap, TextHorizontalAlign align) {
                assertFalse(wrap);
                assertSame(measured, context.node().style());
                alignment = align;
            }
        }
        Native content = new Native();
        HostTextNode node = Ui.hostText(content).wrap(true)
            .style("font-size:20px; font-family:Wide; white-space:nowrap; text-align:right");
        try (var runtime = new UiRuntime(scope -> Ui.row(node).style(s -> s.alignItems(Align.START)), HOST, 100, 40)) {
            runtime.render(new Canvas());
            assertEquals(12, node.bounds().width());
            assertEquals(20, node.bounds().height());
            assertEquals("Wide", content.measured.property("font-family", String.class));
            assertEquals(TextHorizontalAlign.END, content.alignment);
        }
    }

    @Test
    void scaledNativeLabelsKeepEditorPartsAndCenterTheRoundedTrackBoxBeforeClipping() {
        class Native implements HostText {
            PaintContext paint;
            UiRect box;
            TextHorizontalAlign alignment;
            @Override public Size measure(float maxWidth, boolean wrap) {
                assertEquals(Float.POSITIVE_INFINITY, maxWidth);
                assertFalse(wrap);
                return new Size(10.4f, 7.4f);
            }
            @Override public void paint(PaintContext context, UiRect bounds, boolean wrap, TextHorizontalAlign align) {
                assertFalse(wrap);
                paint = context;
                box = bounds;
                alignment = align;
            }
        }
        Native prefix = new Native(), hint = new Native(), track = new Native();
        TextField field = Ui.textField().prefix(prefix).placeholder(hint).style("width:100px; height:28px; direction:rtl");
        Switch toggle = Ui.toggleSwitch().uncheckedLabel(track);
        UiNode root = Ui.column(field, toggle).styleSheet(GcssStyleSheet.parse("""
            input, input::part(prefix), switch::part(track) { font-size:20px }
            switch::part(track) { width:39px; height:24px; text-align:right }
            """));
        try (var runtime = new UiRuntime(scope -> root, HOST, 120, 64)) {
            runtime.render(new Canvas());
            assertSame(field.partHandle("prefix"), prefix.paint.part());
            assertEquals(TextHorizontalAlign.END, prefix.alignment);
            assertEquals(new UiRect(79, 6, 90, 14), prefix.box);
            assertEquals(prefix.box, prefix.paint.visibleBounds());
            assertNull(hint.paint.part());
            assertEquals(TextHorizontalAlign.END, hint.alignment);
            assertEquals(new UiRect(0, 4, 40, 16), hint.box);
            assertEquals(50, hint.paint.bounds().width());

            UiRect rail = toggle.trackBounds();
            assertNull(track.paint.part());
            assertEquals(TextHorizontalAlign.CENTER, track.alignment);
            assertEquals(new UiRect(20, 5, 30, 12).translate(rail.left(), rail.top()), track.box);
            assertEquals(track.box, track.paint.bounds());
            assertEquals(new UiRect(21, 5, 29, 12).translate(rail.left(), rail.top()), track.paint.visibleBounds());
        }
    }

    @Test
    void rtlLabelsRemeasureStyledRunsButOnlyTheTrackUsesTheTallestSpan() {
        UiHost host = () -> text -> new Size(text.length() * 4, text.equals("Ag") ? 10 : 17);
        RichText runs = RichText.of(TextSpan.of("ab"), TextSpan.colored("c", 0xff123456), TextSpan.of("א"));
        TextField field = Ui.textField().prefix(runs).placeholder("x").style("width:80px; height:30px; direction:rtl");
        Switch toggle = Ui.toggleSwitch().uncheckedLabel(runs).style("direction:rtl");
        UiNode root = Ui.column(field, toggle);
        try (var runtime = new UiRuntime(scope -> root, host, 100, 64)) {
            Canvas canvas = new Canvas();
            runtime.render(canvas);
            assertEquals(21, toggle.trackBounds().height());
            assertEquals(68, canvas.draws.get(0).x);
            int width = toggle.trackBounds().width();
            root.styleSheet(GcssStyleSheet.parse("""
                input::part(prefix), switch::part(track) { letter-spacing:2px; text-transform:capitalize }
                """));
            canvas.draws.clear();
            runtime.render(canvas);
            assertEquals(List.of("A", "b", "c", "א", "x", "A", "b", "c", "א"), canvas.texts());
            // The LTR run stays in reading order to the right of the Hebrew span.
            assertEquals(List.of(62, 68, 74, 56, 52), canvas.draws.subList(0, 5).stream().map(Draw::x).toList());
            assertEquals(10, canvas.draws.get(0).y);
            assertEquals(width + 8, toggle.trackBounds().width());
            assertEquals(toggle.trackBounds().top() + 2, canvas.draws.get(5).y);
            assertEquals(18, canvas.draws.get(7).x - canvas.draws.get(8).x);
        }
    }

    @Test
    void rejectedTextDeclarationsLeaveWinningFontShadowAndSolidLinesIntact() {
        TextNode node = Ui.text("x").style("""
            font-weight: bold; font: italic 12px Wide; font-size: -2px;
            text-shadow: 1px 2px; text-shadow: 0 0 -1px red; text-shadow: 0 0 2px red !important;
            text-decoration: underline line-through solid 2px blue; text-decoration: overline wavy dotted red !important;
            """);
        try (var runtime = new UiRuntime(scope -> Ui.row(node), HOST, 100, 30)) {
            Canvas canvas = new Canvas();
            runtime.render(canvas);
            assertEquals(6, node.bounds().width());
            assertEquals(List.of("x", "x"), canvas.texts());
            Draw shadow = canvas.draws.get(0), text = canvas.draws.get(1);
            assertFalse(text.span.italic());
            assertEquals(text.color, shadow.color);
            assertEquals(text.x + 1, shadow.x);
            assertEquals(text.y + 2, shadow.y);
            assertEquals(List.of(new UiRect(0, 8, 6, 10), new UiRect(0, 4, 6, 6)), canvas.blueLines);
        }
    }

    @Test
    void decorationsFollowTheRunAndClipTheLastDash() {
        TextNode node = Ui.text("xx").style("text-decoration: overline double blue");
        try (var runtime = new UiRuntime(scope -> Ui.row(node), HOST, 100, 30)) {
            Canvas canvas = new Canvas();
            runtime.render(canvas);
            assertEquals(List.of(new UiRect(0, 0, 8, 1), new UiRect(0, 2, 8, 3)), canvas.blueLines);
            node.style("text-decoration: underline dotted 2px blue");
            canvas.blueLines.clear();
            runtime.render(canvas);
            assertEquals(List.of(new UiRect(0, 8, 2, 10), new UiRect(4, 8, 6, 10)), canvas.blueLines);
            node.style("text-decoration: line-through dashed 3px blue");
            canvas.blueLines.clear();
            runtime.render(canvas);
            assertEquals(List.of(new UiRect(0, 3, 8, 6)), canvas.blueLines);
        }
    }

    @Test
    void wavyDecorationCoversTheRunOncePerPixelEvenAcrossBuffers() {
        TextNode node = Ui.text("x").style("text-decoration: overline wavy blue");
        try (var runtime = new UiRuntime(scope -> Ui.row(node), HOST, 100, 30)) {
            for (int pen : List.of(1, 2, 3)) {
                node.style("text-decoration: overline wavy " + pen + "px blue");
                for (int width : List.of(1, 23, 512 * pen + 1, 1031 * pen)) {
                    Canvas canvas = new Canvas();
                    GcssTextPaint.draw(canvas, node.style(), TextSpan.of("x"), 5, 7, width, 10, 0, false, 1, null);
                    boolean[][] pixels = new boolean[3 * pen][width];
                    for (UiRect line : canvas.blueLines) {
                        for (int y = line.top(); y < line.bottom(); y++) {
                            for (int x = line.left(); x < line.right(); x++) {
                                assertFalse(pixels[y - 7][x - 5]);
                                pixels[y - 7][x - 5] = true;
                            }
                        }
                    }
                    for (int x = 0; x < width; x++) {
                        boolean covered = false;
                        for (boolean[] row : pixels) covered |= row[x];
                        assertTrue(covered);
                    }
                    if (width > 1) {
                        assertTrue(pixels[0][6 * pen]);
                        assertTrue(pixels[3 * pen - 1][2 * pen]);
                    }
                }
            }
        }
    }

    @Test
    void inlineNoneAndInheritedHardShadowOverrideNativeShadowPerRun() {
        TextNode node = Ui.inlineText(InlineContent.builder().append("a").open("off").append("b").close()
            .open("hard").open("ink").append("c").close().close().build());
        UiNode row = Ui.row(node).style(s -> s.textShadow(true)).styleSheet(GcssStyleSheet.parse("""
            off { text-shadow: none }
            hard { text-shadow: currentColor -1px 2px }
            ink { color: red }
            """));
        try (var runtime = new UiRuntime(scope -> row, HOST, 100, 30)) {
            Canvas canvas = new Canvas();
            runtime.render(canvas);
            assertEquals(List.of("a", "b", "c", "c"), canvas.texts());
            assertEquals(List.of(true, false, false, false), canvas.draws.stream().map(Draw::shadow).toList());
            Draw shadow = canvas.draws.get(2), text = canvas.draws.get(3);
            assertEquals(0xffff0000, shadow.color);
            assertEquals(text.x - 1, shadow.x);
            assertEquals(text.y + 2, shadow.y);
        }
    }

    private record Draw(TextSpan span, int x, int y, int color, double scale, boolean shadow) { }

    private static final class Canvas implements PaintCanvas {
        final List<Draw> draws = new ArrayList<>();
        final List<UiRect> blueLines = new ArrayList<>();
        double scale = 1;
        List<String> texts() { return draws.stream().map(d -> d.span.text()).toList(); }
        @Override public void drawSpan(TextSpan span, int x, int y, int color, boolean shadow) {
            draws.add(new Draw(span, x, y, span.color() == null ? color : span.color(), scale, shadow));
        }
        @Override public void drawText(String text, int x, int y, int color, boolean shadow) {
            draws.add(new Draw(TextSpan.of(text), x, y, color, scale, shadow));
        }
        @Override public void fillRect(int left, int top, int right, int bottom, int color) {
            if (color == 0xff0000ff) blueLines.add(new UiRect(left, top, right, bottom));
        }
        @Override public boolean supportsTransforms() { return true; }
        @Override public void pushTransform(double x, double y, double scale, double opacity) { this.scale = scale; }
        @Override public void popTransform() { scale = 1; }
        @Override public void pushClip(int left, int top, int right, int bottom) { }
        @Override public void popClip() { }
    }
}
