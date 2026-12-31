package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class ProgressBarTest {
    @Test
    void styledTrackAndFillAreCenteredInTheContentBoxAndRespectRtl() {
        ProgressBar bar = Ui.progressBar().value(.25).style(s -> s.size(100, 20).padding(2, 10));
        bar.styleSheet(GcssStyleSheet.parse("""
            progress { direction: rtl; }
            progress::part(track) { width: 50%; height: 10px; background: #123456; }
            progress::part(fill) { height: 6px; color: #abcdef; background: currentColor; }
            """));
        List<UiRect> fills = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        PaintCanvas canvas = new PaintCanvas() {
            @Override public void fillRect(int l, int t, int r, int b, int color) {
                fills.add(new UiRect(l, t, r, b));
                colors.add(color);
            }
            @Override public void drawText(String text, int x, int y, int color, boolean shadow) { }
            @Override public void pushClip(int l, int t, int r, int b) { }
            @Override public void popClip() { }
        };
        try (UiRuntime runtime = new UiRuntime(scope -> bar, () -> text -> Size.ZERO, 100, 20)) {
            runtime.render(canvas);
            assertEquals(List.of(new UiRect(30, 5, 70, 15), new UiRect(60, 7, 70, 13)), fills);
            assertEquals(List.of(0xff123456, 0xffabcdef), colors);
        }
    }

    @Test
    void clearsExplicitFillColor() {
        ProgressBar bar = Ui.progressBar(0, 100);
        assertNull(bar.fillColor());
        assertEquals(0, bar.fillColor(0).fillColor());
        assertNull(bar.fillColor(null).fillColor());
    }

    @Test
    void paintsBoundProgressFromZeroToFullWithoutTakingFocus() {
        AtomicReference<State<Integer>> energy = new AtomicReference<>();
        int fillColor = 0xff1623a0;
        List<UiRect> fills = new ArrayList<>();
        PaintCanvas canvas = new PaintCanvas() {
            @Override public void fillRect(int l, int t, int r, int b, int color) {
                if (color == fillColor) fills.add(new UiRect(l, t, r, b));
            }
            @Override public void drawText(String text, int x, int y, int color, boolean shadow) { }
            @Override public void pushClip(int l, int t, int r, int b) { }
            @Override public void popClip() { }
        };
        try (UiRuntime runtime = new UiRuntime(scope -> {
            energy.set(scope.state(50));
            return Ui.progressBar(0, 200, energy.get()).fillColor(fillColor).style(s -> s.size(100, 10));
        }, () -> text -> new Size(text.length(), 10), 120, 30)) {
            ProgressBar bar = (ProgressBar) runtime.root();
            assertFalse(runtime.focus(bar));
            runtime.render(canvas);
            assertEquals(List.of(new UiRect(0, 0, 25, 10)), fills);

            fills.clear();
            energy.get().set(300);
            runtime.render(canvas);
            assertEquals(List.of(bar.bounds()), fills);

            fills.clear();
            energy.get().set(null);
            runtime.render(canvas);
            assertTrue(fills.isEmpty());
        }
        assertEquals(0.5, Ui.progressBar(-Double.MAX_VALUE, Double.MAX_VALUE).value(0).progress());
        assertThrows(IllegalArgumentException.class, () -> Ui.progressBar(1, 1));
    }
}
