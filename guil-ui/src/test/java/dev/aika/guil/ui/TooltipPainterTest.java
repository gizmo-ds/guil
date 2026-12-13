package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TooltipPainterTest {
    @Test
    void hostTooltipRespectsDelayAndPaintsLastWithHostCoordinates() {
        long[] now = {0L};
        UiHost host = new UiHost() {
            @Override public TextMeasurer textMeasurer() { return text -> new Size(5 * text.length(), 10); }
            @Override public long nanoTime() { return now[0]; }
        };
        RecordingCanvas canvas = new RecordingCanvas();
        UiNode anchor = Ui.text("base").hostTooltip((backend, x, y) -> {
            assertSame(canvas, backend.unwrap(RecordingCanvas.class));
            canvas.drawText(x + "," + y, x, y, 0);
        }).tooltipDelay(250);
        try (UiRuntime runtime = new UiRuntime(scope -> anchor, host, 100, 50, 60, 40);
             UiOverlay layer = runtime.showOverlay(Ui.text("layer"), 20, 18)) {
            runtime.render(canvas, 104.5, 52.2);
            assertEquals(List.of("base", "layer"), canvas.texts);
            canvas.texts.clear();
            now[0] = 250_000_000L;
            runtime.render(canvas, 105.5, 53.2);
            assertEquals(List.of("base", "layer", "105,53"), canvas.texts);
            assertFalse(runtime.capturesPointerAt(105.5, 53.2));
            canvas.texts.clear();
            runtime.render(canvas);
            assertEquals(List.of("base", "layer"), canvas.texts);
            canvas.texts.clear();
            runtime.render(canvas, 104.5, 52.2);
            assertEquals(List.of("base", "layer"), canvas.texts);
            canvas.texts.clear();
            now[0] = 450_000_000L;
            runtime.mouseMove(155, 85);
            runtime.mouseMove(104.5, 52.2);
            now[0] = 500_000_000L;
            runtime.render(canvas, 104.5, 52.2);
            assertEquals(List.of("base", "layer"), canvas.texts);
        }
    }

    @Test
    void zeroDelaySupportsRetainedTooltipsAndOverridesHostPainter() {
        UiNode anchor = Ui.text("base").hostTooltip((canvas, x, y) -> fail("painted the previous tooltip"))
            .tooltip(() -> Ui.text("tip")).tooltipDelay(0);
        assertThrows(IllegalArgumentException.class, () -> anchor.tooltipDelay(-1));
        try (UiRuntime runtime = new UiRuntime(scope -> anchor, () -> text -> new Size(text.length(), 10), 60, 40)) {
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas, 1, 1);
            assertEquals(List.of("base", "tip"), canvas.texts);
        }
    }

    @Test
    void paintsNativeContentOutsideTheViewportClipBeforeStackedOverlaysAndTooltip() {
        RecordingCanvas canvas = new RecordingCanvas();
        UiNode root = Ui.custom(context -> canvas.events.add("root"))
            .style(style -> style.fill())
            .hostTooltip((backend, x, y) -> canvas.events.add("tooltip")).tooltipDelay(0);
        try (UiRuntime runtime = new UiRuntime(scope -> root, () -> text -> new Size(text.length(), 10), 10, 10, 60, 40);
             UiOverlay first = runtime.showOverlay(Ui.custom(context -> canvas.events.add("first"))
                 .style(style -> style.size(4, 4)), 58, 10);
             UiOverlay second = runtime.showOverlay(Ui.custom(context -> canvas.events.add("second"))
                 .style(style -> style.size(4, 4)), 30, 10)) {
            runtime.render(canvas, 12, 12, () -> canvas.events.add("native"));
            assertEquals(List.of("clip", "root", "unclip", "native", "clip", "1/3", "first", "pop",
                "2/3", "second", "pop", "unclip", "3/3", "tooltip", "pop"), canvas.events);
        }
    }

    private static final class RecordingCanvas implements PaintCanvas {
        private final List<String> texts = new ArrayList<>();
        private final List<String> events = new ArrayList<>();

        @Override public void fillRect(int left, int top, int right, int bottom, int argb) { }
        @Override public void drawText(String text, int x, int y, int argb, boolean shadow) { texts.add(text); }
        @Override public void pushClip(int left, int top, int right, int bottom) { events.add("clip"); }
        @Override public void popClip() { events.add("unclip"); }
        @Override public void pushLayer(int index, int count) { events.add(index + "/" + count); }
        @Override public void popLayer() { events.add("pop"); }
    }
}
