package dev.aika.guil.consumer;

import dev.aika.guil.Size;
import dev.aika.guil.examples.GraphDemo;
import dev.aika.guil.ui.PaintCanvas;
import dev.aika.guil.ui.UiRuntime;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GraphConsumerTest implements PaintCanvas {
    private final List<String> labels = new ArrayList<>();
    private final List<double[]> wires = new ArrayList<>();

    @Test
    void themedDemoUsesOutlinedElbowsAndTheSameGraphActions() {
        try (var runtime = new UiRuntime(GraphDemo::themed, () -> text -> new Size(6 * text.length(), 10), 800, 300)) {
            runtime.render(this);
            assertEquals(4, wires.size());
            var first = wires.get(0);
            assertEquals(8, first.length);
            assertArrayEquals(first, wires.get(1));
            assertEquals(first[1], first[3]);
            assertEquals(first[2], first[4]);
            assertEquals(first[5], first[7]);
            choose(runtime, first[6], first[7], "Disconnect");
            assertEquals(2, wires.size());
            assertTrue(labels.contains("Indicator: 10.0 > 50.0 = false"), labels::toString);
        }
    }

    @Test
    void renderAndDisconnectThresholdDemo() {
        try (var runtime = new UiRuntime(GraphDemo::create, () -> text -> new Size(6 * text.length(), 10), 800, 300)) {
            runtime.render(this);
            assertTrue(labels.contains("Indicator: 75.0 > 50.0 = true"), labels::toString);
            assertEquals(2, wires.size());
            var first = wires.get(0);
            double x = first[first.length - 2], y = first[first.length - 1];
            choose(runtime, x, y, "Disconnect");
            assertEquals(1, wires.size());
            assertTrue(labels.contains("Indicator: 10.0 > 50.0 = false"), labels::toString);

            choose(runtime, 40, 170, "Add number");
            assertEquals(2, labels.stream().filter("Number"::equals).count());
            // The new card was placed at the cursor. Its output has the same offset as the first card's.
            var indicator = runtime.root().children().get(0).bounds();
            double sx = first[0] - 12 + 40, sy = first[1] - 12 - indicator.bottom() + 170;
            assertTrue(runtime.mouseDown(sx, sy, 0));
            assertTrue(runtime.mouseDrag(x, y, 0, x - sx, y - sy));
            assertTrue(runtime.mouseUp(x, y, 0));
            renderFrame(runtime);
            assertEquals(2, wires.size());
            assertTrue(labels.contains("Indicator: 75.0 > 50.0 = true"), labels::toString);
            choose(runtime, 60, 180, "Remove number");
            assertEquals(1, wires.size());
            assertTrue(labels.contains("Indicator: 10.0 > 50.0 = false"), labels::toString);
        }
    }

    private void choose(UiRuntime runtime, double x, double y, String label) {
        assertTrue(runtime.mouseDown(x, y, 1));
        renderFrame(runtime);
        assertTrue(labels.contains(label), labels::toString);
        runtime.mouseUp(x, y, 1);
        assertTrue(runtime.mouseDown(x + 8, y + 8, 0));
        assertTrue(runtime.mouseUp(x + 8, y + 8, 0));
        renderFrame(runtime);
        assertFalse(labels.contains(label));
    }

    private void renderFrame(UiRuntime runtime) {
        labels.clear();
        wires.clear();
        runtime.render(this);
    }

    @Override public boolean supportsTransforms() { return true; }
    @Override public void strokePolyline(double[] xy, int count, double width, int color) {
        wires.add(java.util.Arrays.copyOf(xy, count * 2));
        PaintCanvas.super.strokePolyline(xy, count, width, color);
    }
    @Override public void drawText(String text, int x, int y, int color, boolean shadow) { labels.add(text); }
    @Override public void fillRect(int x, int y, int right, int bottom, int color) { }
    @Override public void pushClip(int x, int y, int right, int bottom) { }
    @Override public void popClip() { }
}
