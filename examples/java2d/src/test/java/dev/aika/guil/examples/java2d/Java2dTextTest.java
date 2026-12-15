package dev.aika.guil.examples.java2d;

import dev.aika.guil.Direction;
import dev.aika.guil.ui.TextAffinity;
import dev.aika.guil.ui.TextCaret;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class Java2dTextTest {
    private final Java2dText host = new Java2dText();

    @Test
    void mixedLineKeepsBothCaretPositionsAndDisjointHighlights() {
        var line = host.layoutLine("AאבB", Direction.LTR);
        float before = line.caretX(new TextCaret(1, TextAffinity.UPSTREAM));
        float after = line.caretX(new TextCaret(1, TextAffinity.DOWNSTREAM));
        assertTrue(before < after);
        var ranges = line.selectionRanges(0, 2);
        assertEquals(2, ranges.size());
        assertEquals(before, ranges.get(0).right());
        assertEquals(after, ranges.get(1).right());
    }

    @Test
    void clickBetweenLatinLettersReturnsOriginalOffset() {
        for (Direction direction : List.of(Direction.LTR, Direction.RTL)) {
            var line = host.layoutLine("אבג ABC 123", direction);
            assertEquals(5, line.hitTest(line.caretX(5)).index());
        }
    }

    @Test
    void navigationReachesBothPhysicalEdgesWithoutSplittingSurrogates() {
        for (Direction direction : List.of(Direction.LTR, Direction.RTL)) {
            for (String text : List.of("", "a😀ב", "אב😀ג", "سلام ABC 123")) {
                var line = host.layoutLine(text, direction);
                var caret = line.hitTest(0);
                assertNull(line.moveLeft(caret));
                while (line.moveRight(caret) != null) {
                    var next = line.moveRight(caret);
                    assertTrue(line.caretX(next) > line.caretX(caret));
                    assertTrue(next.index() == text.length() || !Character.isLowSurrogate(text.charAt(next.index())));
                    caret = next;
                }
                assertEquals(line.width(), line.caretX(caret), 0.001f);
            }
        }
    }
}
