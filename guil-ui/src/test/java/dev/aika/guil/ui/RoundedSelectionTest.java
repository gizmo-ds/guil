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
    void selectedBreakAddsOneSpaceEvenOnAnEmptyLine() {
        for (int radius : new int[]{0, 3}) {
            Pixels p = select("ab\n\nc", radius, 30);
            for (int y : new int[]{5, 15, 25}) {
                int width = y == 5 ? 30 : 10;
                for (int x = 0; x < 40; x++) assertEquals(x < width ? 128 : 0, p.at(x, y));
            }
        }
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
