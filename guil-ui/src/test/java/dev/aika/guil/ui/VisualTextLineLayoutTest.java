package dev.aika.guil.ui;

import dev.aika.guil.Direction;
import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static dev.aika.guil.ui.TextAffinity.*;
import static org.junit.jupiter.api.Assertions.*;

class VisualTextLineLayoutTest {
    private static final String MIXED = "AאבB";
    private static final int[] VISUAL_ORDER = {0, 2, 1, 3};
    private static final TextCaret BEFORE_RUN = new TextCaret(1, UPSTREAM);
    private static final TextCaret INSIDE_RUN = new TextCaret(1, DOWNSTREAM);
    // Physical left to right. The two sides of logical offset 1 are 20 pixels apart.
    private static final List<TextCaret> STOPS = List.of(new TextCaret(0, DOWNSTREAM),
        BEFORE_RUN, new TextCaret(2, DOWNSTREAM), INSIDE_RUN, new TextCaret(4, UPSTREAM));

    private static final class Metrics implements TextMeasurer {
        int calls;
        int selectionCalls;

        @Override public Size measure(String text) { return new Size(text.length() * 10, 10); }

        @Override public TextLineLayout layoutLine(String text, Direction direction) {
            calls++;
            return new VisualTextLineLayout() {
                @Override public float width() { return text.length() * 10; }

                @Override public float caretX(TextCaret caret) {
                    if (text.equals(MIXED)) {
                        if (caret.index() == 1) return caret.equals(BEFORE_RUN) ? 10 : 30;
                        if (caret.index() == 3) return caret.affinity() == UPSTREAM ? 10 : 30;
                    }
                    return caret.index() * 10;
                }

                @Override public List<TextSelectionRange> selectionRanges(int start, int end) {
                    selectionCalls++;
                    if (start == end) return List.of();
                    if (!text.equals(MIXED)) return List.of(new TextSelectionRange(start * 10, end * 10));
                    List<TextSelectionRange> ranges = new ArrayList<>();
                    int first = -1;
                    for (int i = 0; i < VISUAL_ORDER.length; i++) {
                        int index = VISUAL_ORDER[i];
                        if (start <= index && index < end) {
                            if (first < 0) first = i;
                        } else if (first >= 0) {
                            ranges.add(new TextSelectionRange(first * 10, i * 10));
                            first = -1;
                        }
                    }
                    if (first >= 0) ranges.add(new TextSelectionRange(first * 10, width()));
                    return ranges;
                }

                @Override public TextCaret moveLeft(TextCaret caret) { return adjacent(caret, -1); }
                @Override public TextCaret moveRight(TextCaret caret) { return adjacent(caret, 1); }

                private TextCaret adjacent(TextCaret caret, int step) {
                    int next = Math.round(caretX(caret) / 10) + step;
                    return next < 0 || next > text.length() ? null : hitTest(next * 10);
                }

                @Override public TextCaret hitTest(float x) {
                    int stop = Math.max(0, Math.min(text.length(), Math.round(x / 10)));
                    return text.equals(MIXED) ? STOPS.get(stop) : new TextCaret(stop, DOWNSTREAM);
                }
            };
        }
    }

    private static final class Editor implements AutoCloseable {
        final Metrics metrics = new Metrics();
        final UiNode node;
        final UiRuntime runtime;

        Editor(boolean multiline, String text, Direction direction) {
            node = multiline ? new TextArea().text(text).style(s -> s.size(200, 80).direction(direction))
                : new TextField().text(text).style(s -> s.size(200, 30).direction(direction));
            runtime = new UiRuntime(scope -> node, () -> metrics, 200, multiline ? 80 : 30);
            runtime.theme(UiTheme.builder().accentColor(0xff2468ac).build());
            runtime.layout();
        }

        void click(int x) {
            int y = node.contentBounds().top() + 2;
            assertTrue(runtime.mouseDown(node.contentBounds().left() + x, y, 0));
            runtime.mouseUp(node.contentBounds().left() + x, y, 0);
        }

        void expect(TextCaret expected) {
            if (node instanceof TextArea area) {
                assertEquals(expected.index(), area.cursor());
                assertEquals(expected, area.caret());
            } else {
                TextField field = (TextField) node;
                assertEquals(expected.index(), field.cursor());
                assertEquals(expected, field.caret());
            }
        }

        @Override public void close() { runtime.close(); }
    }

    @Test void caretRejectsNegativeIndexAndNullAffinity() {
        assertThrows(IllegalArgumentException.class, () -> new TextCaret(-1));
        assertThrows(IllegalArgumentException.class, () -> new TextCaret(-1, UPSTREAM));
        assertThrows(NullPointerException.class, () -> new TextCaret(0, null));
    }

    @Test void typingAndDeletingPreserveExpectedCaretAffinity() {
        for (boolean multiline : List.of(false, true)) {
            try (Editor editor = new Editor(multiline, MIXED, Direction.LTR)) {
                editor.click(10);
                editor.expect(BEFORE_RUN);
                editor.runtime.charTyped('x');
                editor.expect(new TextCaret(2, UPSTREAM));
                editor.runtime.keyDown(UiKey.BACKSPACE, 0);
                editor.expect(BEFORE_RUN);
                editor.runtime.keyDown(UiKey.DELETE, 0);
                editor.expect(new TextCaret(1, DOWNSTREAM));
                editor.runtime.keyDown(UiKey.BACKSPACE, 0);
                editor.expect(new TextCaret(0, DOWNSTREAM));
                if (multiline) {
                    editor.runtime.keyDown(UiKey.ENTER, 0);
                    editor.expect(new TextCaret(1, DOWNSTREAM));
                }
            }
        }
    }

    @Test void clicksAtTheSameLogicalOffsetKeepDistinctAffinities() {
        for (boolean multiline : List.of(false, true)) {
            try (Editor editor = new Editor(multiline, MIXED, Direction.LTR)) {
                editor.click(10);
                editor.expect(BEFORE_RUN);
                editor.click(30);
                editor.expect(INSIDE_RUN);
                editor.click(10);
                editor.expect(BEFORE_RUN);
            }
        }
    }

    @Test void verticalNavigationAtDocumentEdgesSkipsSameLineHitTest() {
        TextCaret otherSide = new TextCaret(3, UPSTREAM);
        TextMeasurer measurer = new TextMeasurer() {
            @Override public Size measure(String text) { return new Size(text.length() * 10, 10); }
            @Override public TextLineLayout layoutLine(String text, Direction direction) {
                return new VisualTextLineLayout() {
                    @Override public float width() { return text.length() * 10; }
                    @Override public float caretX(TextCaret caret) {
                        return caret.equals(BEFORE_RUN) || caret.equals(otherSide) ? 10 : caret.index() * 10;
                    }
                    @Override public TextCaret hitTest(float x) {
                        return Math.round(x / 10) == 1 ? otherSide : new TextCaret(Math.max(0, Math.min(text.length(), Math.round(x / 10))));
                    }
                    @Override public TextCaret moveLeft(TextCaret caret) { return caret.index() == 0 ? null : new TextCaret(0); }
                    @Override public TextCaret moveRight(TextCaret caret) { return caret.index() == 0 ? BEFORE_RUN : null; }
                    @Override public List<TextSelectionRange> selectionRanges(int start, int end) {
                        return start == end ? List.of() : List.of(new TextSelectionRange(0, 10));
                    }
                };
            }
        };
        TextArea area = new TextArea().text(MIXED).style(s -> s.size(200, 80));
        try (UiRuntime runtime = new UiRuntime(scope -> area, () -> measurer, 200, 80)) {
            runtime.layout();
            runtime.focus(area);
            runtime.keyDown(UiKey.RIGHT, 0);
            assertEquals(BEFORE_RUN, area.caret());
            runtime.keyDown(UiKey.UP, 0);
            assertEquals(BEFORE_RUN, area.caret());
            runtime.keyDown(UiKey.DOWN, KeyModifiers.SHIFT);
            assertEquals(BEFORE_RUN, area.caret());
            // Collapse selection on the edge line without re-hit-testing onto the opposite bidi side.
            runtime.keyDown(UiKey.HOME, 0);
            runtime.keyDown(UiKey.RIGHT, KeyModifiers.SHIFT);
            assertEquals(BEFORE_RUN, area.caret());
            runtime.keyDown(UiKey.UP, 0);
            assertEquals(BEFORE_RUN, area.caret());
        }
    }

    @Test void verticalMovementPreservesPhysicalColumnAndOffsetsLineLocalHits() {
        try (Editor editor = new Editor(true, MIXED + "\nabcd\n" + MIXED, Direction.LTR)) {
            for (int x : List.of(10, 30)) {
                editor.click(x);
                editor.runtime.keyDown(UiKey.DOWN, 0);
                assertEquals(5 + x / 10, ((TextArea) editor.node).cursor());
                editor.runtime.keyDown(UiKey.DOWN, 0);
                editor.expect(new TextCaret(11, x == 10 ? UPSTREAM : DOWNSTREAM));
                editor.runtime.keyDown(UiKey.UP, 0);
                editor.runtime.keyDown(UiKey.UP, 0);
                editor.expect(x == 10 ? BEFORE_RUN : INSIDE_RUN);
            }
        }
    }

    @Test void hostHitInsideSurrogatePairSnapsToCodePointStart() {
        for (boolean multiline : List.of(false, true)) {
            try (Editor editor = new Editor(multiline, "a😀b", Direction.LTR)) {
                editor.click(20);
                editor.expect(new TextCaret(1, DOWNSTREAM));
            }
        }
    }

    @Test void physicalArrowsFollowHostStopsAndStayAtDocumentEdges() {
        for (boolean multiline : List.of(false, true)) {
            for (Direction direction : List.of(Direction.LTR, Direction.RTL)) {
                try (Editor editor = new Editor(multiline, MIXED, direction)) {
                    editor.click(direction == Direction.LTR ? 0 : editor.node.contentBounds().width() - 40);
                    editor.runtime.keyDown(UiKey.LEFT, 0);
                    editor.expect(STOPS.get(0));
                    for (int i = 1; i < STOPS.size(); i++) {
                        editor.runtime.keyDown(UiKey.RIGHT, 0);
                        editor.expect(STOPS.get(i));
                    }
                    editor.runtime.keyDown(UiKey.RIGHT, 0);
                    editor.expect(STOPS.get(4));
                    for (int i = 3; i >= 0; i--) {
                        editor.runtime.keyDown(UiKey.LEFT, 0);
                        editor.expect(STOPS.get(i));
                    }
                }
            }
        }
    }

    @Test void shiftSelectsAcrossReversedRunAndPlainArrowCollapsesToPhysicalEdge() {
        for (boolean multiline : List.of(false, true)) {
            try (Editor editor = new Editor(multiline, MIXED, Direction.LTR)) {
                for (UiKey arrow : List.of(UiKey.LEFT, UiKey.RIGHT)) {
                    editor.click(20);
                    editor.runtime.keyDown(UiKey.RIGHT, KeyModifiers.SHIFT);
                    editor.expect(INSIDE_RUN);
                    editor.runtime.keyDown(arrow, 0);
                    editor.expect(arrow == UiKey.LEFT ? STOPS.get(2) : INSIDE_RUN);
                    editor.runtime.keyDown(UiKey.RIGHT, 0);
                    editor.expect(arrow == UiKey.LEFT ? INSIDE_RUN : STOPS.get(4));
                }
            }
        }
    }

    @Test void crossingLinesEntersOppositePhysicalEdgeInControlDirection() {
        for (Direction direction : List.of(Direction.LTR, Direction.RTL)) {
            try (Editor editor = new Editor(true, MIXED + "\n" + MIXED, direction)) {
                boolean rtl = direction == Direction.RTL;
                editor.click(rtl ? editor.node.contentBounds().width() - 40 : 40);
                editor.expect(STOPS.get(rtl ? 0 : 4));
                editor.runtime.keyDown(rtl ? UiKey.LEFT : UiKey.RIGHT, 0);
                editor.expect(rtl ? new TextCaret(9, UPSTREAM) : new TextCaret(5, DOWNSTREAM));
                editor.runtime.keyDown(rtl ? UiKey.RIGHT : UiKey.LEFT, 0);
                editor.expect(STOPS.get(rtl ? 0 : 4));
            }
        }
    }

    private static final class Highlights implements PaintCanvas {
        final List<TextSelectionRange> ranges = new ArrayList<>();
        final int origin;
        int minY;
        final int accent;

        Highlights(Editor editor) {
            origin = editor.node.contentBounds().left();
            accent = editor.runtime.theme().accentColor();
        }

        @Override public void fillRect(int left, int top, int right, int bottom, int argb) {
            if (top >= minY && argb == accent && right - left > 1) {
                ranges.add(new TextSelectionRange(left - origin, right - origin));
            }
        }

        @Override public void drawText(String text, int x, int y, int argb, boolean shadow) { }
        @Override public void pushClip(int left, int top, int right, int bottom) { }
        @Override public void popClip() { }
    }

    @Test void rightArrowCollapsesDisjointSelectionToRightmostHighlightEdge() {
        for (boolean multiline : List.of(false, true)) {
            try (Editor editor = new Editor(multiline, MIXED, Direction.LTR)) {
                editor.click(0);
                editor.runtime.keyDown(UiKey.RIGHT, KeyModifiers.SHIFT);
                editor.runtime.keyDown(UiKey.RIGHT, KeyModifiers.SHIFT);
                editor.expect(STOPS.get(2));
                editor.runtime.keyDown(UiKey.RIGHT, 0);
                editor.expect(INSIDE_RUN);
                editor.runtime.keyDown(UiKey.RIGHT, 0);
                editor.expect(STOPS.get(4));
            }
        }
    }

    @Test void disjointHighlightsCopyAndCutOneLogicalSubstring() {
        for (boolean multiline : List.of(false, true)) {
            try (Editor editor = new Editor(multiline, MIXED, Direction.LTR)) {
                editor.click(0);
                editor.runtime.keyDown(UiKey.RIGHT, KeyModifiers.SHIFT);
                editor.runtime.keyDown(UiKey.RIGHT, KeyModifiers.SHIFT);
                editor.expect(STOPS.get(2));
                Highlights canvas = new Highlights(editor);
                editor.runtime.render(canvas, 0, 0);
                assertEquals(List.of(new TextSelectionRange(0, 10), new TextSelectionRange(20, 30)),
                    canvas.ranges);
                editor.runtime.keyDown(UiKey.C, KeyModifiers.CONTROL);
                assertEquals("Aא", editor.runtime.clipboardText());
                editor.runtime.clipboardText("");
                editor.runtime.keyDown(UiKey.X, KeyModifiers.CONTROL);
                assertEquals("Aא", editor.runtime.clipboardText());
                assertEquals("בB", editor.node instanceof TextArea area ? area.text() : ((TextField) editor.node).text());
            }
        }
    }

    @Test void roundedSelectionPreservesGapsBetweenVisualRunsAcrossLines() {
        try (Editor editor = new Editor(true, "abc\n" + MIXED, Direction.LTR)) {
            editor.node.styleSheet(GcssStyleSheet.parse("textarea::part(selection) { border-radius: 4px; }"));
            editor.click(0);
            editor.runtime.keyDown(UiKey.DOWN, KeyModifiers.SHIFT);
            editor.runtime.keyDown(UiKey.RIGHT, KeyModifiers.SHIFT);
            editor.runtime.keyDown(UiKey.RIGHT, KeyModifiers.SHIFT);
            Highlights canvas = new Highlights(editor);
            canvas.minY = editor.node.contentBounds().top() + 10;
            editor.runtime.render(canvas);
            assertTrue(canvas.ranges.contains(new TextSelectionRange(0, 10)));
            assertTrue(canvas.ranges.contains(new TextSelectionRange(20, 30)));
            assertTrue(canvas.ranges.stream().noneMatch(r -> r.left() < 15 && r.right() > 15));
            editor.runtime.keyDown(UiKey.C, KeyModifiers.CONTROL);
            assertEquals("abc\nAא", editor.runtime.clipboardText());
        }
    }

    @Test void hitsArrowsAndSelectionPaintingReuseVisualLayoutUntilMetricsChange() {
        for (boolean multiline : List.of(false, true)) {
            try (Editor editor = new Editor(multiline, MIXED, Direction.LTR)) {
                Highlights canvas = new Highlights(editor);
                editor.runtime.render(canvas, 0, 0);
                int initial = editor.metrics.calls;
                assertTrue(initial > 0);
                editor.click(30);
                editor.click(0);
                editor.runtime.keyDown(UiKey.RIGHT, KeyModifiers.SHIFT);
                editor.runtime.keyDown(UiKey.RIGHT, KeyModifiers.SHIFT);
                editor.runtime.render(canvas, 0, 0);
                assertEquals(1, editor.metrics.selectionCalls);
                editor.runtime.render(canvas, 0, 0);
                assertEquals(1, editor.metrics.selectionCalls);
                assertEquals(initial, editor.metrics.calls);
                editor.runtime.invalidateTextMetrics();
                editor.runtime.render(canvas, 0, 0);
                assertEquals(2, editor.metrics.selectionCalls);
                assertTrue(editor.metrics.calls > initial);
            }
        }
    }

    @Test void singleLineTextAreaEditRemeasuresOnlyEditedLineAndRebasesCachedRows() {
        try (Editor editor = new Editor(true, "one\ntwo\nthree\nfour\nfive", Direction.LTR)) {
            TextArea area = (TextArea) editor.node;
            Highlights canvas = new Highlights(editor);
            editor.runtime.render(canvas, 0, 0);
            editor.click(10);
            int callsBeforeEdit = editor.metrics.calls;
            editor.runtime.charTyped('X');
            editor.runtime.render(canvas, 0, 0);
            assertEquals(callsBeforeEdit + 1, editor.metrics.calls);
            assertEquals("oXne\ntwo\nthree\nfour\nfive", area.text());
            // Line 2 ("three") shifted by +1 in document offsets; clicking it reuses its rebased row.
            int line2Y = area.contentBounds().top() + 22;
            assertTrue(editor.runtime.mouseDown(area.contentBounds().left() + 20, line2Y, 0));
            editor.runtime.mouseUp(area.contentBounds().left() + 20, line2Y, 0);
            assertEquals(11, area.cursor());
            assertEquals(callsBeforeEdit + 1, editor.metrics.calls);
            // Deleting from the widest line recomputes maxScrollX from cached widths without relayouting other lines.
            editor.click(20);
            int beforeBackspace = editor.metrics.calls;
            editor.runtime.keyDown(UiKey.BACKSPACE, 0);
            editor.runtime.render(canvas, 0, 0);
            assertEquals(beforeBackspace + 1, editor.metrics.calls);
        }
    }
}
