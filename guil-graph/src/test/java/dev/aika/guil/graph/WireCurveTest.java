package dev.aika.guil.graph;

import dev.aika.guil.Size;
import dev.aika.guil.ui.PaintCanvas;
import dev.aika.guil.ui.PaintContext;
import dev.aika.guil.ui.Ui;
import dev.aika.guil.ui.UiRect;
import dev.aika.guil.ui.UiRuntime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class WireCurveTest {
    private record Stroke(double[] points, double width, int color) { }
    private final List<Stroke> strokes = new ArrayList<>();
    private final PaintCanvas canvas = new PaintCanvas() {
        @Override public void strokePolyline(double[] xy, int count, double width, int color) {
            strokes.add(new Stroke(Arrays.copyOf(xy, count * 2), width, color));
            PaintCanvas.super.strokePolyline(xy, count, width, color);
        }
        @Override public void fillRect(int l, int t, int r, int b, int color) { }
        @Override public void drawText(String text, int x, int y, int color, boolean shadow) { }
        @Override public void pushClip(int l, int t, int r, int b) { }
        @Override public void popClip() { }
    };
    private PaintContext ctx;
    private final WireCurve curve = new WireCurve();
    private final WireStyle orthogonal = WireStyle.builder().path(WirePath.ORTHOGONAL).build();

    @BeforeEach
    void captureViewport() {
        var viewport = Ui.custom(context -> ctx = context).style(s -> s.size(100, 100));
        try (var runtime = new UiRuntime(scope -> viewport, () -> text -> Size.ZERO, 100, 100)) {
            runtime.render(canvas);
            assertEquals(new UiRect(0, 0, 100, 100), ctx.visibleBounds());
        }
    }

    @Test
    void validatesDimensionsAndPreservesBuilderSnapshots() {
        for (double value : new double[] {-1, Double.NaN, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY}) {
            assertThrows(IllegalArgumentException.class, () -> WireStyle.builder().width(value).build());
            assertThrows(IllegalArgumentException.class, () -> WireStyle.builder().outline(value, 1).build());
        }
        assertThrows(IllegalArgumentException.class, () -> WireStyle.builder().width(0).build());
        assertThrows(NullPointerException.class, () -> WireStyle.builder().path(null).build());
        var style = orthogonal.toBuilder().width(3).outline(1, 4).color(7).build();
        assertEquals(style, style.toBuilder().build());
        assertNull(style.toBuilder().color(null).build().color());
        assertEquals(WireStyle.DEFAULT, WireStyle.builder().build());
    }

    @Test
    void defaultBezierInheritsPortColorAndClipsHugeCrossings() {
        curve.draw(ctx, 20, -1e12, 80, 1e12, 1, 7, WireStyle.DEFAULT);
        assertEquals(1, strokes.size());
        Stroke line = strokes.get(0);
        assertEquals(7, line.color);
        assertEquals(2, line.width);
        assertEquals(-2, line.points[1]);
        assertEquals(102, line.points[line.points.length - 1]);
        curve.draw(ctx, -1e12, 50, 1e12, 50, 1, 7, WireStyle.DEFAULT);
        assertEquals(2, strokes.size());
        assertFalse(curve.draw(ctx, -1e12, -500, 1e12, -500, 1, 7, WireStyle.DEFAULT));
        assertFalse(curve.draw(ctx, 200, 20, 300, 80, 1, 7, orthogonal));
        assertEquals(2, strokes.size());
    }

    @Test
    void orthogonalRoutesExitRightAndEnterFromLeft() {
        curve.draw(ctx, 20, 20, 80, 80, 1, 7, orthogonal);
        assertArrayEquals(new double[] {20, 20, 50, 20, 50, 80, 80, 80}, strokes.get(0).points);
        curve.draw(ctx, 50, 20, 50, 80, 1, 7, orthogonal);
        assertArrayEquals(new double[] {50, 20, 66, 20, 66, 50, 34, 50, 34, 80, 50, 80}, strokes.get(1).points);
        curve.draw(ctx, 70, 50, 30, 50, 1, 7, orthogonal);
        assertArrayEquals(new double[] {70, 50, 86, 50, 86, 34, 14, 34, 14, 50, 30, 50}, strokes.get(2).points);
    }

    @Test
    void reverseRouteKeepsTheMiddleCrossingWithoutBridgingOffscreenGaps() {
        assertTrue(curve.draw(ctx, 90, 10, 10, 90, 2, 7, orthogonal));
        assertEquals(288, curve.length());
        assertEquals(new WireRoute.Point(122, 50), curve.pointAt(0.25));
        assertEquals(new WireRoute.Point(50, 50), curve.pointAt(0.5));
        assertEquals(new WireRoute.Point(-22, 50), curve.pointAt(0.75));
        assertEquals(3, strokes.size());
        assertArrayEquals(new double[] {90, 10, 104, 10}, strokes.get(0).points);
        assertArrayEquals(new double[] {104, 50, -4, 50}, strokes.get(1).points);
        assertArrayEquals(new double[] {-4, 90, 10, 90}, strokes.get(2).points);
    }

    @Test
    void samplesTheDrawnBezierThenAStraightWireWithACoincidentElbow() {
        curve.draw(ctx, 20, 10, 80, 90, 1, 7, WireStyle.DEFAULT);
        double[] points = strokes.get(0).points;
        assertEquals(points.length / 2, curve.pointCount());
        for (int i = 0; i < curve.pointCount(); i++) {
            assertEquals(points[2 * i], curve.x(i));
            assertEquals(points[2 * i + 1], curve.y(i));
        }
        assertTrue(curve.length() > 100);
        var middle = curve.pointAt(0.5);
        assertEquals(50, middle.x(), 1e-9);
        assertEquals(50, middle.y(), 1e-9);

        curve.draw(ctx, 20, 40, 80, 40, 1, 7, orthogonal);
        assertEquals(60, curve.length());
        assertEquals(new WireRoute.Point(20, 40), curve.pointAt(0));
        assertEquals(new WireRoute.Point(50, 40), curve.pointAt(0.5));
        assertEquals(new WireRoute.Point(65, 40), curve.pointAt(0.75));
        assertEquals(new WireRoute.Point(80, 40), curve.pointAt(1));
        assertThrows(IndexOutOfBoundsException.class, () -> curve.x(curve.pointCount()));
        assertThrows(IllegalArgumentException.class, () -> curve.pointAt(Double.NaN));
    }

    @Test
    void detachedRunsDrawAllScaledOutlinesBeforeInteriors() {
        var style = orthogonal.toBuilder().width(3).outline(1, 4).color(9).build();
        curve.draw(ctx, 90, 20, 10, 80, 2, 7, style);
        assertEquals(4, strokes.size());
        for (int i = 0; i < 4; i++) {
            Stroke line = strokes.get(i);
            assertEquals(i < 2 ? 4 : 9, line.color);
            assertEquals(i < 2 ? 10 : 6, line.width);
            assertArrayEquals(i % 2 == 0 ? new double[] {90, 20, 110, 20} : new double[] {-10, 80, 10, 80}, line.points);
        }
    }
}
