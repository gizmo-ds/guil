package dev.aika.guil.minecraft.fabric;

import dev.aika.guil.ui.TextAffinity;
import dev.aika.guil.ui.TextCaret;
import dev.aika.guil.ui.TextSelectionRange;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MinecraftTextLineTest {
    @Test
    void clickAndNavigationFollowVisualOrderInBothLanguages() {
        for (boolean rtl : List.of(false, true)) {
            var line = new MinecraftTextLine("אבג ABC 123", rtl, glyph -> glyph.equals("A") ? 7 : 4);
            var hit = line.hitTest(7);
            assertEquals(5, hit.index());
            assertEquals(7, line.caretX(hit));
            assertEquals(4, line.moveLeft(hit).index());
            assertEquals(6, line.moveRight(hit).index());
        }
    }

    @Test
    void distinguishesRunEdgesAndSplitsLogicalSelections() {
        var line = new MinecraftTextLine("AאבB", false, glyph -> 6);
        assertEquals(6, line.caretX(new TextCaret(1, TextAffinity.UPSTREAM)));
        assertEquals(18, line.caretX(new TextCaret(1, TextAffinity.DOWNSTREAM)));
        assertEquals(List.of(new TextSelectionRange(0, 6), new TextSelectionRange(12, 18)),
            line.selectionRanges(0, 2));
        assertTrue(line.selectionRanges(1, 1).isEmpty());
    }

    @Test
    void shapedLigaturesKeepOriginalOffsets() {
        var line = new MinecraftTextLine("سلام ABC", true, glyph -> 6);
        assertEquals(42, line.width());
        assertEquals(6, line.hitTest(6).index());
        assertEquals(33, line.caretX(2));
        assertEquals(List.of(new TextSelectionRange(30, 36)), line.selectionRanges(1, 3));
    }

    @Test
    void visualStepsStayOnCodePointBoundaries() {
        for (String text : List.of("", "a😀ב", "אב😀ג", "سلام ABC 123", "ﻟﺎ ABC", "ﻻ لا", "لَا", "abc (שלום)")) {
            var line = new MinecraftTextLine(text, true, glyph -> 5);
            var caret = line.hitTest(-1);
            assertNull(line.moveLeft(caret));
            int steps = 0;
            while (line.moveRight(caret) != null) {
                var next = line.moveRight(caret);
                assertTrue(line.caretX(next) > line.caretX(caret));
                assertTrue(next.index() == text.length() || !Character.isLowSurrogate(text.charAt(next.index())));
                caret = next;
                steps++;
            }
            assertEquals(text.codePointCount(0, text.length()), steps);
            assertEquals(line.width(), line.caretX(caret));
        }
    }
}
