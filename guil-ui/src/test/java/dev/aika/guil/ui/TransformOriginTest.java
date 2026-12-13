package dev.aika.guil.ui;

import dev.aika.guil.Align;
import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class TransformOriginTest {
    private static final UiHost HOST = () -> text -> new Size(text.length(), 8);
    private final Canvas canvas = new Canvas();

    @Test
    void reanchorsWithoutRemeasuringAndUsesTheNewBoxAfterResize() {
        var measures = new AtomicInteger();
        var updates = new AtomicInteger();
        var height = new AtomicInteger(20);
        CustomNode marker = Ui.custom(input -> {
            measures.incrementAndGet();
            return new Size(31, height.get());
        }, null).onLayout(node -> updates.incrementAndGet());
        marker.visual(v -> v.translateX(3).translateY(5).scale(0.5));
        UiNode root = Ui.column(marker).style(s -> s.padding(10).alignItems(Align.START));
        try (UiRuntime runtime = new UiRuntime(scope -> root, HOST, 120, 100)) {
            runtime.render(canvas);
            assertEquals(new Transform(15.75, 15, 0.5), canvas.last);
            var layout = marker.layoutSnapshot();
            int measured = measures.get();
            assertTrue(measured > 0);

            assertSame(marker, marker.transformOrigin(0.5, 1));
            runtime.render(canvas);
            assertSame(layout, marker.layoutSnapshot());
            assertEquals(measured, measures.get());
            assertEquals(new Transform(15.75, 20, 0.5), canvas.last);
            assertEquals(new UiRect(20, 25, 37, 35), marker.visibleBounds());
            int updated = updates.get();
            marker.transformOrigin(0.5, 1);
            runtime.layout();
            assertEquals(updated, updates.get());

            height.set(40);
            marker.invalidateMeasure();
            runtime.render(canvas);
            assertEquals(new Transform(15.75, 30, 0.5), canvas.last);
            assertEquals(marker.bounds().bottom() + 5, marker.visibleBounds().bottom());
        }
    }

    @Test
    void rejectsInvalidChangesAndRetainsTheOriginAcrossRemountsAndBackendChanges() {
        UiNode node = Ui.custom(ctx -> assertThrows(IllegalStateException.class,
                () -> ctx.node().transformOrigin(1, 1)))
            .style(s -> s.size(20, 20)).transformOrigin(0, 0).visual(v -> v.scale(0.5));
        for (double value : new double[]{-0.1, 1.1, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY}) {
            assertThrows(IllegalArgumentException.class, () -> node.transformOrigin(value, 1));
            assertThrows(IllegalArgumentException.class, () -> node.transformOrigin(1, value));
        }
        for (int mount = 0; mount < 2; mount++) {
            try (UiRuntime runtime = new UiRuntime(scope -> node, HOST, 60, 60)) {
                canvas.supported = false;
                runtime.render(canvas);
                assertEquals(node.bounds(), node.visibleBounds());
                canvas.supported = true;
                runtime.render(canvas);
                assertEquals(new UiRect(0, 0, 10, 10), node.visibleBounds());
            }
        }
    }

    @Test
    void rejectsOverflowBeforePaintingAndNonInvertibleNestedScales() {
        UiNode node = Ui.row().style(s -> s.size(20, 20)).transformOrigin(1, 1)
            .visual(v -> v.scale(Double.MAX_VALUE));
        try (UiRuntime runtime = new UiRuntime(scope -> node, HOST, 60, 60)) {
            assertThrows(IllegalArgumentException.class, () -> runtime.render(canvas));
            assertNull(canvas.last);
        }
        var large = new VisualGeometry(0, 0, 1e200);
        var small = new VisualGeometry(0, 0, 1e-200);
        assertThrows(IllegalArgumentException.class, () -> large.append(large));
        assertThrows(IllegalArgumentException.class, () -> small.append(small));
    }

    private record Transform(double x, double y, double scale) {}

    private static final class Canvas implements PaintCanvas {
        boolean supported = true;
        Transform last;

        @Override public boolean supportsTransforms() { return supported; }
        @Override public void pushTransform(double x, double y, double scale, double alpha) {
            last = new Transform(x, y, scale);
        }
        @Override public void fillRect(int l, int t, int r, int b, int argb) {}
        @Override public void drawText(String text, int x, int y, int argb, boolean shadow) {}
        @Override public void pushClip(int l, int t, int r, int b) {}
        @Override public void popClip() {}
    }
}
