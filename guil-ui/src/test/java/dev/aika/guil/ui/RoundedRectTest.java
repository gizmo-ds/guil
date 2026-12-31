package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RoundedRectTest {
    private static final int COLOR = 0x804080ff;

    @Test
    void fillAndStrokeCoverTheGcssShapeExactlyOnce() {
        for (int width : new int[]{1, 2, 5, 8, 13}) {
            for (int height : new int[]{1, 2, 5, 8, 13}) {
                for (double radius : new double[]{0, .75, 2, 3.5, 6, 100}) {
                    UiRect bounds = new UiRect(-3, -4, width - 3, height - 4);
                    BoxShape outer = BoxShape.rounded(bounds, radius);
                    Canvas canvas = new Canvas();
                    canvas.fillRoundedRect(bounds.left(), bounds.top(), bounds.right(), bounds.bottom(), radius, COLOR);
                    assertEquals(coverage(outer, null), canvas.pixels);
                    for (int pen = 1; pen <= 8; pen++) {
                        canvas = new Canvas();
                        canvas.strokeRoundedRect(bounds.left(), bounds.top(), bounds.right(), bounds.bottom(), radius, pen, COLOR);
                        assertEquals(coverage(outer, outer.inset(pen, pen, pen, pen)), canvas.pixels);
                    }
                }
            }
        }
    }

    @Test
    void fallbackMergesStraightRowsAndRoundsThinStrokesUpToOnePixel() {
        Canvas canvas = new Canvas();
        canvas.fillRoundedRect(0, 0, 20, 1_000, 4, COLOR);
        assertTrue(canvas.fills <= 9, () -> "fills: " + canvas.fills);
        Canvas thin = new Canvas();
        thin.strokeRoundedRect(0, 0, 9, 9, 3, .2, COLOR);
        Canvas one = new Canvas();
        one.strokeRoundedRect(0, 0, 9, 9, 3, 1, COLOR);
        assertEquals(one.pixels, thin.pixels);
    }

    @Test
    void rejectsInvalidGeometryAndSkipsInvisibleShapes() {
        Canvas canvas = new Canvas();
        for (double value : new double[]{-1, Double.NaN, Double.POSITIVE_INFINITY}) {
            assertThrows(IllegalArgumentException.class, () -> canvas.fillRoundedRect(0, 0, 4, 4, value, 0));
            assertThrows(IllegalArgumentException.class, () -> canvas.strokeRoundedRect(0, 0, 4, 4, value, 1, 0));
            assertThrows(IllegalArgumentException.class, () -> canvas.strokeRoundedRect(0, 0, 4, 4, 1, value, 0));
        }
        assertThrows(IllegalArgumentException.class, () -> canvas.strokeRoundedRect(0, 0, 4, 4, 1, 0, COLOR));
        canvas.fillRoundedRect(4, 0, 4, 4, 1, COLOR);
        canvas.strokeRoundedRect(0, 4, 4, 0, 1, 1, COLOR);
        canvas.fillRoundedRect(0, 0, 4, 4, 1, 0x4080ff);
        canvas.strokeRoundedRect(0, 0, 4, 4, 1, 1, 0x4080ff);
        assertTrue(canvas.pixels.isEmpty());
    }

    @Test
    void forwardsNativeShapesInLocalCoordinatesWithOpacityAppliedOnce() {
        NativeCanvas backend = new NativeCanvas();
        PaintCanvas canvas = new TransformedPaintCanvas(backend, new VisualGeometry(10, 20, 2), .5);
        canvas.fillRoundedRect(1, 2, 11, 12, 3.5, COLOR);
        canvas.strokeRoundedRect(1, 2, 11, 12, 3.5, 1.5, COLOR);
        assertEquals(List.of(new Shape(new UiRect(1, 2, 11, 12), 3.5, 0, 0x404080ff),
            new Shape(new UiRect(1, 2, 11, 12), 3.5, 1.5, 0x404080ff)), backend.shapes);
        assertTrue(backend.pixels.isEmpty());
    }

    @Test
    void gcssUsesNativeShapesForSolidFillsBordersAndOutlines() {
        NativeCanvas canvas = render("background: #f00; border: 2px solid #0f0; border-radius: 6px;"
            + "outline: 1px solid #00f; outline-offset: -4px", 20, 16, 16);
        assertEquals(List.of(new Shape(new UiRect(0, 0, 20, 16), 6, 0, 0xffff0000),
            new Shape(new UiRect(0, 0, 20, 16), 6, 2, 0xff00ff00),
            new Shape(new UiRect(3, 3, 17, 13), 3, 1, 0xff0000ff)), canvas.shapes);
        assertTrue(canvas.pixels.isEmpty());

        assertEquals(List.of(new Shape(new UiRect(0, 0, 20, 16), 8, 0, 0xffff0000)),
            render("background: #f00; border-radius: 999px", 20, 16, 16).shapes);
    }

    @Test
    void gcssKeepsUnsupportedShapesOnTheRectanglePath() {
        for (String gcss : List.of("background: #f00",
            "background: #f00; border-radius: 6px 6px 0 0",
            "background: #f00; border-radius: 6px / 3px",
            "border: 1px dashed #f00; border-radius: 6px",
            "border: 1px solid #f00; border-left-width: 3px; border-radius: 6px",
            "border: 1px solid #f00; border-left-color: #0f0; border-radius: 6px")) {
            NativeCanvas canvas = render(gcss, 20, 16, 16);
            assertTrue(canvas.shapes.isEmpty(), gcss);
            assertFalse(canvas.pixels.isEmpty(), gcss);
        }
    }

    @Test
    void clippedGcssBoxesCropHiddenRowsWithoutMovingVisibleCorners() {
        NativeCanvas canvas = render("background: #f00; border-radius: 6px", 20, 10_000, 30);
        assertEquals(List.of(new Shape(new UiRect(0, 0, 20, 36), 6, 0, 0xffff0000)), canvas.shapes);
        assertEquals(List.of(new UiRect(0, 0, 20, 30)), canvas.shapeClips);
    }

    private static NativeCanvas render(String gcss, int width, int height, int viewportHeight) {
        UiNode box = Ui.row().style(gcss).style(s -> s.size(width, height).flexShrink(0));
        UiNode root = Ui.column(box).style(s -> s.size(width, viewportHeight).clip());
        try (UiRuntime runtime = new UiRuntime(scope -> root, () -> text -> Size.ZERO, width, viewportHeight)) {
            NativeCanvas canvas = new NativeCanvas();
            runtime.render(canvas, -1, -1);
            return canvas;
        }
    }

    private static Map<Pixel, Integer> coverage(BoxShape outer, BoxShape inner) {
        Map<Pixel, Integer> expected = new HashMap<>();
        UiRect b = outer.bounds();
        for (int y = b.top(); y < b.bottom(); y++) {
            for (int x = outer.left(y); x < outer.right(y); x++) {
                boolean hole = inner != null && inner.covers(y) && x >= inner.left(y) && x < inner.right(y);
                if (!hole) expected.put(new Pixel(x, y), COLOR);
            }
        }
        return expected;
    }

    private record Pixel(int x, int y) { }

    /** A zero width marks a fill. */
    private record Shape(UiRect bounds, double radius, double width, int argb) { }

    private static class Canvas implements PaintCanvas {
        final Map<Pixel, Integer> pixels = new HashMap<>();
        final ArrayDeque<UiRect> clips = new ArrayDeque<>();
        int fills;

        @Override public void fillRect(int left, int top, int right, int bottom, int argb) {
            assertTrue(left < right && top < bottom);
            fills++;
            for (int y = top; y < bottom; y++) {
                for (int x = left; x < right; x++) {
                    Pixel pixel = new Pixel(x, y);
                    assertNull(pixels.put(pixel, argb), pixel::toString);
                }
            }
        }

        @Override public void drawText(String text, int x, int y, int argb, boolean shadow) { }
        @Override public void pushClip(int left, int top, int right, int bottom) {
            clips.push(new UiRect(left, top, right, bottom));
        }
        @Override public void popClip() { clips.pop(); }
    }

    private static final class NativeCanvas extends Canvas {
        final List<Shape> shapes = new ArrayList<>();
        final List<UiRect> shapeClips = new ArrayList<>();

        @Override
        public void fillRoundedRect(int left, int top, int right, int bottom, double radius, int argb) {
            add(new Shape(new UiRect(left, top, right, bottom), radius, 0, argb));
        }

        @Override
        public void strokeRoundedRect(int left, int top, int right, int bottom, double radius, double width, int argb) {
            add(new Shape(new UiRect(left, top, right, bottom), radius, width, argb));
        }

        private void add(Shape shape) {
            shapes.add(shape);
            if (!clips.isEmpty()) shapeClips.add(clips.peek());
        }
    }
}
