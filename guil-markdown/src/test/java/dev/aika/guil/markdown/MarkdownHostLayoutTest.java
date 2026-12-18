package dev.aika.guil.markdown;

import dev.aika.guil.Direction;
import dev.aika.guil.Size;
import dev.aika.guil.ui.*;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** A renderer using only the public host contract; no UI-internal cascade or pointer access. */
class MarkdownHostLayoutTest implements PaintCanvas, HostTextLayoutEngine {
    private final List<String> opened = new ArrayList<>();
    private int layouts;
    private int clips;
    private ResolvedText painted;
    private TextLayoutRequest request;
    private int ink;

    @Test
    void nativeHeadingSharesNestedCssAndReusesGeometryForColorButNotFontChanges() {
        var renderer = new MarkdownRenderer(MarkdownTheme.builder().headingScale(1, 2).build()) {
            @Override protected UiNode renderText(MarkdownText text) {
                return Ui.hostText(text.content(), MarkdownHostLayoutTest.this).wrap(true).scale(text.scale())
                    .onRunClick(index -> {
                        String target = text.linkTarget(index);
                        if (target != null) opened.add(target);
                    });
            }
        };
        var page = renderer.render("# [**go**](page:go)!").styleSheet(CssStyleSheet.parse("""
            markdown h1 { font-size: 10px; padding: 2px }
            markdown a { --ink: #123456; font-size: 1.5em }
            markdown a > strong { color: var(--ink); text-transform: uppercase; font-size: 2em }
            markdown h1 > strong { color: red }
            markdown.hot a { --ink: #654321; text-decoration: underline }
            markdown.wide a strong { font-weight: bold }
            """));
        var node = (HostTextNode) page.children().get(0);
        try (var runtime = new UiRuntime(scope -> page, () -> text -> new Size(text.length() * 4, 10), 120, 100)) {
            runtime.render(this);
            assertEquals(0, clips);
            assertEquals(2, request.scale());
            assertEquals(58, request.maxWidth());
            assertTrue(request.wrap());
            assertEquals("GO", painted.run(0).text());
            assertEquals(3, painted.run(0).relativeScale(), 0.001);
            assertEquals(0xff123456, ink);
            assertEquals(-1, node.spanIndexAt(1, 4));
            assertEquals(0, node.spanIndexAt(49, 4));
            assertEquals(1, node.spanIndexAt(51, 4));
            int prepared = layouts;
            var initial = painted;
            page.addClass("hot");
            runtime.render(this);
            assertEquals(0xff654321, ink);
            assertTrue(painted.run(0).span().underline());
            assertEquals(initial.metricsRevision(), painted.metricsRevision());
            assertTrue(painted.paintRevision() > initial.paintRevision());
            assertEquals(prepared, layouts);
            runtime.mouseDown(4, 4, 0);
            runtime.mouseUp(51, 4, 0);
            assertTrue(opened.isEmpty());
            page.addClass("wide");
            runtime.render(this);
            assertTrue(painted.metricsRevision() > initial.metricsRevision());
            assertTrue(layouts > prepared);
            assertEquals(0, node.spanIndexAt(51, 4));
            runtime.mouseDown(51, 4, 0);
            runtime.mouseUp(51, 4, 0);
            assertEquals(List.of("page:go"), opened);
            page.style(s -> s.direction(Direction.RTL));
            runtime.render(this);
            assertEquals(Direction.RTL, request.direction());
            assertEquals(TextHorizontalAlign.END, request.align());
            assertEquals(-1, node.spanIndexAt(4, 4));
            assertEquals(1, node.spanIndexAt(116, 4));
            long revision = request.metricsRevision();
            runtime.invalidateTextMetrics();
            runtime.render(this);
            assertTrue(request.metricsRevision() > revision);
        }
        assertEquals(-1, node.spanIndexAt(4, 4));
        assertNull(node.resolvedText());
    }

    @Override public HostTextLayout layout(ResolvedText text, TextLayoutRequest constraints) {
        layouts++;
        var boxes = new ArrayList<UiRect>();
        int x = 0;
        for (int i = 0; i < text.runCount(); i++) {
            var run = text.run(i);
            int width = Math.round(run.text().length() * (run.span().bold() ? 6 : 4) * run.relativeScale());
            boxes.add(new UiRect(x, 0, x + width, 30));
            x += width;
        }
        var size = new Size(x, 30);
        int offset = constraints.align() == TextHorizontalAlign.END && Float.isFinite(constraints.maxWidth())
            ? (int) constraints.maxWidth() - x : 0;
        return new HostTextLayout() {
            @Override public Size size() { return size; }
            @Override public void paint(PaintContext context, UiRect bounds, ResolvedText current) {
                assertTrue(clips > 0);
                request = constraints;
                painted = current;
                for (int i = 0; i < current.runCount(); i++) {
                    context.canvas().drawSpan(current.run(i).span(), bounds.left() + boxes.get(i).left() + offset,
                        bounds.top(), context.textColor());
                }
            }
            @Override public int runIndexAt(float x, float y) {
                for (int i = 0; i < boxes.size(); i++) if (boxes.get(i).contains(x - offset, y)) return i;
                return -1;
            }
        };
    }

    @Override public void drawText(String text, int x, int y, int color, boolean shadow) {
        if (text.equals("GO")) ink = color;
    }
    @Override public boolean supportsTransforms() { return true; }
    @Override public void pushClip(int left, int top, int right, int bottom) { clips++; }
    @Override public void popClip() { clips--; }
    @Override public void fillRect(int l, int t, int r, int b, int color) { }
}
