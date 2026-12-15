package dev.aika.guil.ui;

import dev.aika.guil.Direction;
import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.List;

import static dev.aika.guil.ui.TextAffinity.*;
import static org.junit.jupiter.api.Assertions.*;

class VisualTextLineLayoutTest {
    private static final String MIXED = "AאבB";
    private static final TextCaret BEFORE_RUN = new TextCaret(1, UPSTREAM);
    private static final TextCaret INSIDE_RUN = new TextCaret(1, DOWNSTREAM);
    // Physical left to right. The two sides of logical offset 1 are 20 pixels apart.
    private static final List<TextCaret> STOPS = List.of(new TextCaret(0, DOWNSTREAM),
        BEFORE_RUN, new TextCaret(2, DOWNSTREAM), INSIDE_RUN, new TextCaret(4, UPSTREAM));

    private static final class Metrics implements TextMeasurer {
        int calls;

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
}
