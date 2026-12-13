package dev.aika.guil.ui;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PolylineTest {
    private static final int COLOR = 0x804080ff;

    @Test
    void mergesThickCornersRetracingAndCrossingsBeforeBlending() {
        Canvas canvas = new Canvas();
        canvas.strokePolyline(new double[]{-8,-8, 8,8, -8,8, 8,-8, -8,8}, 5, 3, COLOR);
        assertTrue(canvas.covers(0, 0));
        assertTrue(canvas.covers(-5, -5));
        assertTrue(canvas.covers(5, -5));
        assertTrue(canvas.covers(9, 9));
        assertTrue(canvas.covers(0, 7));
        assertFalse(canvas.covers(0, -8));
    }

    @Test
    void batchesLongAxesAndShallowDiagonals() {
        Canvas canvas = new Canvas();
        canvas.strokePolyline(new double[]{0,0, 100000,0, 100000,100000}, 3, 4, COLOR);
        assertEquals(2, canvas.fills.size());
        assertTrue(canvas.covers(100001, 99999));
        canvas.fills.clear();
        canvas.strokePolyline(new double[]{1000,0, 0,5}, 2, 0.5, COLOR);
        assertEquals(6, canvas.fills.size());
        for (int x = 0; x <= 1000; x++) {
            int column = x;
            assertTrue(canvas.fills.stream().anyMatch(r -> r.left() <= column && column < r.right()));
        }
    }

    @Test
    void validatesOnlyUsedPairsBeforePainting() {
        Canvas canvas = new Canvas();
        double[] xy = {1,2, 1,2, Double.NaN,0};
        assertThrows(NullPointerException.class, () -> canvas.strokePolyline(null, 0, 1, COLOR));
        for (int count : new int[]{-1, 3, Integer.MAX_VALUE}) {
            assertThrows(IllegalArgumentException.class, () -> canvas.strokePolyline(xy, count, 1, COLOR));
        }
        for (double width : new double[]{0, -1, Double.NaN, Double.POSITIVE_INFINITY}) {
            assertThrows(IllegalArgumentException.class, () -> canvas.strokePolyline(xy, 2, width, COLOR));
        }
        canvas.strokePolyline(xy, 1, 1, COLOR);
        assertTrue(canvas.fills.isEmpty());
        canvas.strokePolyline(xy, 2, 1, COLOR);
        assertEquals(List.of(new UiRect(1, 2, 2, 3)), canvas.fills);
    }

    @Test
    void forwardsNativeStrokeInLocalCoordinates() {
        double[] points = {1.25,2, 3,4, 5,6};
        Canvas backend = new Canvas() {
            @Override public void strokePolyline(double[] xy, int count, double width, int argb) {
                assertSame(points, xy);
                assertEquals(2, count);
                assertEquals(1.5, width);
                assertEquals(COLOR, argb);
                fills.add(UiRect.EMPTY);
            }
        };
        new TransformedPaintCanvas(backend, new VisualGeometry(10, 20, 2))
                .strokePolyline(points, 2, 1.5, COLOR);
        assertEquals(List.of(UiRect.EMPTY), backend.fills);
    }

    private static class Canvas implements PaintCanvas {
        final List<UiRect> fills = new ArrayList<>();

        boolean covers(int x, int y) {
            return fills.stream().anyMatch(r -> r.contains(x, y));
        }

        @Override public void fillRect(int left, int top, int right, int bottom, int argb) {
            assertEquals(COLOR, argb);
            assertTrue(left < right && top < bottom);
            for (UiRect r : fills) {
                assertTrue(right <= r.left() || left >= r.right() || bottom <= r.top() || top >= r.bottom());
            }
            fills.add(new UiRect(left, top, right, bottom));
        }

        @Override public void drawText(String text, int x, int y, int argb, boolean shadow) { }
        @Override public void pushClip(int left, int top, int right, int bottom) { }
        @Override public void popClip() { }
    }
}
