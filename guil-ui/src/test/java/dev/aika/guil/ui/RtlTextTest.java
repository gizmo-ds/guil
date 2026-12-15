package dev.aika.guil.ui;

import dev.aika.guil.Direction;
import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RtlTextTest {
    private static final UiHost HOST = () -> text -> new Size(text.length() * 2, 8);

    @Test
    void inheritedAlignmentAndPointerHitsTrackTheSameNode() {
        TextNode node = Ui.multilineText("אבג\nA").style(s -> s.size(20, 16));
        UiNode parent = Ui.row(node).style(s -> s.size(40, 16).direction(Direction.RTL));
        try (UiRuntime runtime = new UiRuntime(scope -> parent, HOST, 40, 16)) {
            assertEquals(List.of(at("אבג", 34, 0), at("A", 38, 8)), paint(runtime));
            assertSame(node, runtime.hitTest(39, 10));
            assertNotSame(node, runtime.hitTest(1, 10));
            node.align(TextHorizontalAlign.END);
            assertEquals(List.of(at("אבג", 20, 0), at("A", 20, 8)), paint(runtime));
            node.align(TextHorizontalAlign.CENTER);
            assertEquals(List.of(at("אבג", 27, 0), at("A", 29, 8)), paint(runtime));
            node.align(TextHorizontalAlign.START);
            parent.style(s -> s.direction(Direction.LTR));
            assertEquals(List.of(at("אבג", 0, 0), at("A", 0, 8)), paint(runtime));
            assertSame(node, runtime.hitTest(1, 10));
        }
    }

    @Test
    void richTextPreservesStylesAndLogicalStringsAcrossMixedRuns() {
        TextSpan hebrew = TextSpan.of("אב").withBold(true);
        TextSpan latin = TextSpan.colored("ab", 0xff00ff00);
        RichText label = RichText.of(hebrew, latin, TextSpan.of("-"), TextSpan.of("12"), TextSpan.of("جد"));
        TextNode node = Ui.richText(label).style(s -> s.size(30, 8).direction(Direction.RTL));
        try (UiRuntime runtime = new UiRuntime(scope -> node, HOST, 30, 8)) {
            assertEquals(List.of(new Draw(hebrew, 26, 0), new Draw(latin, 16, 0),
                at("-", 20, 0), at("12", 22, 0), at("جد", 12, 0)), paint(runtime));
            assertEquals("אבab-12جد", node.text());
            assertSame(label, node.richText());
            node.style(s -> s.direction(Direction.LTR));
            assertEquals(new Draw(hebrew, 0, 0), paint(runtime).get(0));
            node.style(s -> s.direction(Direction.RTL));
            node.richText(RichText.of(TextSpan.of("AB"), TextSpan.of("cd")));
            assertEquals(List.of(at("AB", 22, 0), at("cd", 26, 0)), paint(runtime));
        }
    }

    @Test
    void wrappedRichTextStartsEachLineAtTheRightEdge() {
        TextNode node = Ui.richText(RichText.of(TextSpan.of("אב"), TextSpan.of("גדה"), TextSpan.of("ו")))
            .wrap(true).style(s -> s.size(8, 16).direction(Direction.RTL));
        try (UiRuntime runtime = new UiRuntime(scope -> node, HOST, 8, 16)) {
            assertEquals(List.of(at("אב", 4, 0), at("גד", 0, 0), at("ה", 6, 8), at("ו", 4, 8)), paint(runtime));
        }
    }

    @Test
    void overflowKeepsTheLeadingEdgeAndClipsAtTheNode() {
        TextNode node = Ui.text("אבגד").style(s -> s.size(6, 8).direction(Direction.RTL));
        try (UiRuntime runtime = new UiRuntime(scope -> node, HOST, 6, 8)) {
            Canvas canvas = new Canvas();
            runtime.render(canvas);
            assertEquals(List.of(at("אבגד", -2, 0)), canvas.draws);
            assertEquals(node.bounds(), canvas.clip);
        }
    }

    @Test
    void nativeAlignmentIsResolvedOnceAndPointerCoordinatesStayPhysical() {
        class Native implements HostText {
            TextHorizontalAlign align;
            double mouseX;

            @Override public Size measure(float maxWidth, boolean wrap) { return new Size(4, 8); }
            @Override public void paint(PaintContext context, UiRect area, boolean wrap, TextHorizontalAlign align) {
                this.align = align;
                mouseX = context.mouseX() - area.left();
                assertEquals(Direction.RTL, context.node().direction());
            }
        }
        Native label = new Native();
        HostTextNode node = Ui.hostText(label).style(s -> s.size(30, 16).direction(Direction.RTL));
        try (UiRuntime runtime = new UiRuntime(scope -> node, HOST, 5, 0, 30, 16)) {
            runtime.render(new Canvas(), 31, 1);
            assertEquals(TextHorizontalAlign.END, label.align);
            assertEquals(TextHorizontalAlign.START, node.align());
            assertEquals(26, label.mouseX);
            node.scale(2).align(TextHorizontalAlign.END);
            runtime.render(new Canvas(), 31, 1);
            assertEquals(TextHorizontalAlign.START, label.align);
            assertEquals(13, label.mouseX);
            node.align(TextHorizontalAlign.CENTER);
            runtime.render(new Canvas());
            assertEquals(TextHorizontalAlign.CENTER, label.align);
            node.align(TextHorizontalAlign.LEFT);
            runtime.render(new Canvas());
            assertEquals(TextHorizontalAlign.START, label.align);
            node.align(TextHorizontalAlign.RIGHT);
            runtime.render(new Canvas());
            assertEquals(TextHorizontalAlign.END, label.align);
        }
    }

    @Test
    void physicalAlignmentsStayPinnedAcrossDirectionChangesAndOverflow() {
        TextNode left = Ui.text("אבג").align(TextHorizontalAlign.LEFT).style(s -> s.size(20, 8));
        TextNode right = Ui.text("אבג").align(TextHorizontalAlign.RIGHT).style(s -> s.size(20, 8));
        TextNode overflowRight = Ui.text("אבגד").align(TextHorizontalAlign.RIGHT).style(s -> s.size(6, 8));
        TextNode overflowLeft = Ui.text("אבגד").align(TextHorizontalAlign.LEFT).style(s -> s.size(6, 8));
        UiNode root = Ui.column(left, right, overflowRight, overflowLeft).style(s -> s.size(20, 32).direction(Direction.RTL));
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 20, 32)) {
            assertEquals(List.of(at("אבג", 0, 0), at("אבג", 14, 8), at("אבגד", 12, 16), at("אבגד", 14, 24)),
                paint(runtime));
            root.style(s -> s.direction(Direction.LTR));
            assertEquals(List.of(at("אבג", 0, 0), at("אבג", 14, 8), at("אבגד", 0, 16), at("אבגד", 0, 24)),
                paint(runtime));
        }
    }

    private record Draw(TextSpan span, int x, int y) { }

    private static Draw at(String text, int x, int y) { return new Draw(TextSpan.of(text), x, y); }

    private static List<Draw> paint(UiRuntime runtime) {
        Canvas canvas = new Canvas();
        runtime.render(canvas);
        return canvas.draws;
    }

    private static final class Canvas implements PaintCanvas {
        final List<Draw> draws = new ArrayList<>();
        UiRect clip;

        @Override public boolean supportsTransforms() { return true; }
        @Override public void drawText(String text, int x, int y, int argb, boolean shadow) { draws.add(at(text, x, y)); }
        @Override public void drawSpan(TextSpan span, int x, int y, int argb, boolean shadow) { draws.add(new Draw(span, x, y)); }
        @Override public void fillRect(int left, int top, int right, int bottom, int argb) { }
        @Override public void pushClip(int left, int top, int right, int bottom) { clip = new UiRect(left, top, right, bottom); }
        @Override public void popClip() { }
    }
}
