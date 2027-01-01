package dev.aika.guil.ui;

import dev.aika.guil.Direction;
import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RoundedSelectionTest {
    private static final UiHost HOST = () -> text -> new Size(text.length() * 10, 10);

    @Test
    void stepsRoundBothWaysButStraightSeamsStaySolid() {
        // Including selected newlines, the four rows are 50, 20, 50 and 50 pixels wide.
        Pixels p = select("abcd\na\nabcd\nabcde", 3, 40);
        for (int y : new int[]{9, 20}) {
            assertTrue(p.at(49, y) < 128, "convex corner");
            assertEquals(128, p.at(46, y));
        }
        for (int y : new int[]{10, 19}) {
            assertTrue(p.at(20, y) > 0, "concave corner");
            assertEquals(0, p.at(23, y));
        }
        for (int y = 3; y < 37; y++) assertEquals(128, p.at(0, y));
        for (int y = 27; y < 33; y++) {
            for (int x = 0; x < 50; x++) assertEquals(128, p.at(x, y));
            assertEquals(0, p.at(50, y));
        }
    }

    @Test
    void selectedBreakAddsOneSpaceEvenOnAnEmptyLine() {
        for (int radius : new int[]{0, 3}) {
            Pixels p = select("ab\n\nc", radius, 30);
            for (int y : new int[]{5, 15, 25}) {
                int width = y == 5 ? 30 : 10;
                for (int x = 0; x < 40; x++) assertEquals(x < width ? 128 : 0, p.at(x, y));
            }
            if (radius == 0) {
                assertEquals(128, p.at(29, 9));
                assertEquals(0, p.at(10, 10));
            } else {
                assertTrue(p.at(29, 9) < 128);
                assertTrue(p.at(10, 10) > 0);
            }
        }
    }

    @Test
    void scrollingClipsThroughARowWithoutRoundingTheCut() {
        String text = "ab\nab\nab\nabc";
        Pixels p = select(text, 3, 25);
        Pixels aligned = select(text, 3, 20);
        for (int x = 0; x < 30; x++) {
            assertEquals(128, aligned.at(x, 0), "The row above the viewport still joins its neighbor");
            assertEquals(0, p.at(x, -1));
            assertEquals(128, p.at(x, 0));
            assertEquals(0, p.at(x, 25));
        }
        assertEquals(0, p.at(29, 24));
        assertEquals(128, p.at(15, 24));
    }

    @Test
    void customPainterStillReceivesTheOriginalCharacterRanges() {
        var ranges = new ArrayList<UiRect>();
        TextArea area = Ui.textArea().text("ab\n\nc").showScrollbar(false).style(s -> s.size(80, 30))
            .styleSheet(GcssStyleSheet.parse("textarea::part(selection) { border-radius: 3px; }"))
            .partPainter("selection", ctx -> ranges.add(ctx.bounds()));
        try (UiRuntime runtime = new UiRuntime(scope -> area, HOST, 80, 30)) {
            runtime.focus(area);
            runtime.keyDown(UiKey.A, KeyModifiers.CONTROL);
            runtime.clearFocus();
            runtime.render(new Pixels());
            assertEquals(List.of(new UiRect(0, 0, 20, 10), new UiRect(0, 20, 10, 30)), ranges);
        }
    }

    @Test
    void rtlMirrorsTheContourAndTheSelectedLineBreaks() {
        Pixels left = select("abc\na\n\nabcd", 3, 40);
        Pixels right = select("אבג\nא\n\nאבגד", 3, 40, Direction.RTL);
        for (int y = 0; y < 40; y++) {
            for (int x = 0; x < 80; x++) assertEquals(left.at(x, y), right.at(79 - x, y));
        }
    }

    private static Pixels select(String text, int radius, int height) {
        return select(text, radius, height, Direction.LTR);
    }

    private static Pixels select(String text, int radius, int height, Direction direction) {
        TextArea area = Ui.textArea().text(text).showScrollbar(false)
            .style(s -> s.size(88, height + 8).padding(4).direction(direction));
        area.styleSheet(GcssStyleSheet.parse("""
            textarea { background-color: transparent; focus-outline-color: transparent; }
            textarea::part(caret) { background-color: transparent; }
            textarea::part(selection) { background-color: #9955cc80; border-radius: %dpx; }
            """.formatted(radius)));
        try (UiRuntime runtime = new UiRuntime(scope -> area, HOST, 88, height + 8)) {
            assertTrue(runtime.keyDown(UiKey.TAB, 0));
            assertTrue(runtime.keyDown(UiKey.A, KeyModifiers.CONTROL));
            Pixels pixels = new Pixels();
            runtime.render(pixels);
            return pixels;
        }
    }

    private static final class Pixels implements PaintCanvas {
        private final int[][] alpha = new int[48][88];
        private final ArrayDeque<UiRect> clips = new ArrayDeque<>();

        Pixels() { clips.push(new UiRect(0, 0, 88, 48)); }
        int at(int x, int y) { return alpha[y + 4][x + 4]; }

        @Override public void fillRect(int l, int t, int r, int b, int argb) {
            UiRect rect = clips.peek().intersect(new UiRect(l, t, r, b));
            int a = argb >>> 24;
            for (int y = rect.top(); y < rect.bottom(); y++) {
                for (int x = rect.left(); x < rect.right(); x++) {
                    alpha[y][x] = a + (alpha[y][x] * (255 - a) + 127) / 255;
                    if (alpha[y][x] > 128) fail("Selection overdraw at " + x + "," + y);
                }
            }
        }

        @Override public void pushClip(int l, int t, int r, int b) {
            clips.push(clips.peek().intersect(new UiRect(l, t, r, b)));
        }
        @Override public void popClip() { clips.pop(); }
        @Override public void drawText(String text, int x, int y, int argb, boolean shadow) { }
    }
}
