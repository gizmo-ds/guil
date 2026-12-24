package dev.aika.guil.ui;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class CircleTest {
    private static final int COLOR = 0x804080ff;

    @Test
    void samplesPixelCentersAcrossFractionalNegativeCoordinates() {
        Canvas canvas = new Canvas();
        canvas.fillCircle(-2.25, -0.75, 3.625, COLOR);
        canvas.assertCoverage(-2.25, -0.75, 0, 3.625);
        canvas.pixels.clear();
        canvas.fillRing(-2.25, -0.75, 1.75, 3.625, COLOR);
        canvas.assertCoverage(-2.25, -0.75, 1.75, 3.625);
    }

    @Test
    void includesInnerBoundaryAndExcludesOuterBoundaryEvenOnDiagonal() {
        Canvas canvas = new Canvas();
        canvas.fillRing(0.5, -0.5, 5, 10, COLOR);
        canvas.assertCoverage(0.5, -0.5, 5, 10);
    }

    @Test
    void adjacentTranslucentRingsCoverEachPixelExactlyOnce() {
        Canvas canvas = new Canvas();
        canvas.fillCircle(0.5, 0.5, 2, COLOR);
        canvas.fillRing(0.5, 0.5, 2, 5, COLOR);
        canvas.fillRing(0.5, 0.5, 5, 6.25, COLOR);
        canvas.assertCoverage(0.5, 0.5, 0, 6.25);
    }

    @Test
    void acceptsBoundsTouchingIntegerLimitsWithoutWrapping() {
        int min = Integer.MIN_VALUE, max = Integer.MAX_VALUE;
        Canvas canvas = new Canvas();
        canvas.fillCircle(min + 0.5, max - 0.5, 0.5, COLOR);
        canvas.fillRing(max - 0.5, min + 0.5, 0, 0.5, COLOR);
        assertEquals(Map.of(new Pixel(min, max - 1), COLOR, new Pixel(max - 1, min), COLOR), canvas.pixels);
    }

    @Test
    void rejectsInvalidGeometryBeforePaintingEvenWhenInvisible() {
        Canvas canvas = new Canvas();
        for (double value : new double[]{Double.NaN, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY}) {
            assertThrows(IllegalArgumentException.class, () -> canvas.fillCircle(value, 0, 0, COLOR));
            assertThrows(IllegalArgumentException.class, () -> canvas.fillCircle(0, 0, value, COLOR));
            assertThrows(IllegalArgumentException.class, () -> canvas.fillRing(0, value, 1, 1, COLOR));
            assertThrows(IllegalArgumentException.class, () -> canvas.fillRing(0, 0, value, 2, COLOR));
            assertThrows(IllegalArgumentException.class, () -> canvas.fillRing(0, 0, 1, value, COLOR));
        }
        for (double edge : new double[]{Integer.MIN_VALUE, Integer.MAX_VALUE}) {
            assertThrows(IllegalArgumentException.class, () -> canvas.fillCircle(edge, 0, 0.25, COLOR));
            assertThrows(IllegalArgumentException.class, () -> canvas.fillRing(0, edge, 1, 2, COLOR));
        }
        assertThrows(IllegalArgumentException.class, () -> canvas.fillCircle(0, 0, -1, COLOR));
        assertThrows(IllegalArgumentException.class, () -> canvas.fillRing(0, 0, -1, 2, COLOR));
        assertThrows(IllegalArgumentException.class, () -> canvas.fillRing(0, 0, 2, 1, 0));
        assertTrue(canvas.pixels.isEmpty());
    }

    @Test
    void skipsEmptyAndTransparentShapes() {
        Canvas canvas = new Canvas();
        canvas.fillCircle(0.5, 0.5, 0, COLOR);
        canvas.fillRing(0.5, 0.5, 2, 2, COLOR);
        canvas.fillCircle(0, 0, 3, 0x004080ff);
        canvas.fillRing(0, 0, 1, 3, 0x004080ff);
        assertTrue(canvas.pixels.isEmpty());
    }

    @Test
    void forwardsNativeShapesInLocalCoordinatesWithOpacityAppliedOnce() {
        record Circle(double cx, double cy, double radius, int argb) { }
        record Ring(double cx, double cy, double inner, double outer, int argb) { }
        List<Object> shapes = new ArrayList<>();
        Canvas backend = new Canvas() {
            @Override public void fillCircle(double cx, double cy, double radius, int argb) {
                shapes.add(new Circle(cx, cy, radius, argb));
            }
            @Override public void fillRing(double cx, double cy, double inner, double outer, int argb) {
                shapes.add(new Ring(cx, cy, inner, outer, argb));
            }
        };
        PaintCanvas canvas = new TransformedPaintCanvas(backend, new VisualGeometry(10, 20, 2), 0.5);
        canvas.fillCircle(-1.25, 3.5, 2.75, COLOR);
        canvas.fillRing(4.5, -2.25, 1.5, 3.75, COLOR);
        assertEquals(List.of(new Circle(-1.25, 3.5, 2.75, 0x404080ff),
                new Ring(4.5, -2.25, 1.5, 3.75, 0x404080ff)), shapes);
        assertTrue(backend.pixels.isEmpty());
    }

    private record Pixel(int x, int y) { }

    private static class Canvas implements PaintCanvas {
        final Map<Pixel, Integer> pixels = new HashMap<>();

        void assertCoverage(double cx, double cy, double inner, double outer) {
            Map<Pixel, Integer> expected = new HashMap<>();
            for (int y = (int) Math.floor(cy - outer); y < cy + outer; y++) {
                for (int x = (int) Math.floor(cx - outer); x < cx + outer; x++) {
                    double distance = Math.hypot(x + 0.5 - cx, y + 0.5 - cy);
                    if (inner <= distance && distance < outer) expected.put(new Pixel(x, y), COLOR);
                }
            }
            assertEquals(expected, pixels);
        }

        @Override public void fillRect(int left, int top, int right, int bottom, int argb) {
            assertTrue(left < right && top < bottom);
            for (int y = top; y < bottom; y++) {
                for (int x = left; x < right; x++) {
                    Pixel pixel = new Pixel(x, y);
                    assertNull(pixels.put(pixel, argb), pixel::toString);
                }
            }
        }

        @Override public void drawText(String text, int x, int y, int argb, boolean shadow) { }
        @Override public void pushClip(int left, int top, int right, int bottom) { }
        @Override public void popClip() { }
    }
}
