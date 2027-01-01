package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class ColorAreaTest {
    @Test
    void hsvRoundTripsAllSectorsAndRetainsUndefinedComponents() {
        int[] wheel = {0xffff0000, 0xffffff00, 0xff00ff00, 0xff00ffff, 0xff0000ff, 0xffff00ff, 0xffff0000};
        for (int i = 0; i < wheel.length; i++) {
            assertEquals(wheel[i], ColorMath.argb(60 * i, 1, 1, 255));
            assertEquals(60 * (i % 6), ColorMath.hue(wheel[i], 42));
        }
        ColorArea area = new ColorArea();
        for (int color : new int[] {0x00000000, 0x7f315273, 0x00ff0080, 0x902f9a12, 0xffeeeeee}) {
            area.value(color);
            assertEquals(color, area.hsv(area.hue(), area.saturation(), area.brightness()).value());
        }
        area.value(0x800000ff).value(0x80808080);
        assertEquals(240, area.hue());
        assertEquals(0, area.saturation());
        area.hsv(210, .75, 1).value(0x40000000);
        assertEquals(210, area.hue());
        assertEquals(.75, area.saturation());
        assertEquals(0, area.brightness());
        assertEquals(0x40ff0000, area.hsv(360, 1, 1).value());
        assertEquals(360, area.hue());
        assertThrows(IllegalArgumentException.class, () -> area.hsv(0, Double.NaN, 0));
        assertEquals(0x40ff0000, area.value());
    }

    @Test
    void pointerSelectsBothAxesClampsOutsideAndOnlyCommitsOnRelease() {
        List<Integer> changes = new ArrayList<>();
        List<Integer> commits = new ArrayList<>();
        ColorArea area = new ColorArea().value(0x8000ff00).onChange(changes::add).onCommit(commits::add)
            .style(s -> s.size(121, 61).padding(5, 10));
        try (UiRuntime runtime = new UiRuntime(scope -> area, () -> text -> Size.ZERO, 121, 61)) {
            assertFalse(runtime.mouseDown(60, 30, 1));
            assertTrue(runtime.mouseDown(60, 30, 0));
            assertSame(area, runtime.focused());
            assertTrue(area.partHandle("cursor").active());
            assertEquals(.5, area.saturation());
            assertEquals(.5, area.brightness());
            assertEquals(0x80408040, area.value());
            assertTrue(runtime.mouseDrag(150, -10, 0, 90, -40));
            assertEquals(List.of(0x80408040, 0x8000ff00), changes);
            assertTrue(commits.isEmpty());
            assertTrue(runtime.mouseUp(150, -10, 0));
            assertEquals(List.of(0x8000ff00), commits);
            assertFalse(area.partHandle("cursor").active());
            assertTrue(runtime.mouseDown(10, 55, 0));
            runtime.cancelPointerCapture();
            assertEquals(0x80000000, area.value());
            assertEquals(List.of(0x8000ff00), commits);
            assertFalse(runtime.mouseUp(10, 55, 0));
        }
    }

    @Test
    void cancelledDragDoesNotLeakACommitIntoAnHsvOnlyGesture() {
        List<Integer> commits = new ArrayList<>();
        ColorArea area = Ui.colorArea(0xffffffff).onCommit(commits::add).style(s -> s.size(101, 51));
        try (UiRuntime runtime = new UiRuntime(scope -> area, () -> text -> Size.ZERO, 101, 51)) {
            assertTrue(runtime.mouseDown(0, 50, 0));
            runtime.cancelPointerCapture();
            assertEquals(0xff000000, area.value());
            assertTrue(runtime.mouseDown(50, 50, 0));
            assertTrue(runtime.mouseDrag(100, 50, 0, 50, 0));
            assertTrue(runtime.mouseUp(100, 50, 0));
            assertEquals(1, area.saturation());
            assertEquals(0xff000000, area.value());
            assertTrue(commits.isEmpty());
        }
    }

    @Test
    void keyboardUpdatesExactHsvEvenAtBlackAndBindsOnlyArgbChanges() {
        AtomicReference<State<Integer>> state = new AtomicReference<>();
        List<Integer> changes = new ArrayList<>();
        List<Integer> commits = new ArrayList<>();
        List<Double> samples = new ArrayList<>();
        ColorArea area = new ColorArea().onChange(changes::add).onCommit(commits::add);
        area.onHsvChange(() -> {
            samples.add(area.saturation());
            samples.add(area.brightness());
        });
        try (UiRuntime runtime = new UiRuntime(scope -> {
            state.set(scope.state(0x40000000));
            return area.value(state.get());
        }, () -> text -> Size.ZERO, 120, 80)) {
            area.hsv(120, .25, 0);
            assertTrue(runtime.keyDown(UiKey.TAB));
            assertSame(area, runtime.focused());
            assertTrue(runtime.keyDown(UiKey.RIGHT));
            assertEquals(List.of(.26, 0.0), samples);
            assertTrue(changes.isEmpty());
            assertTrue(commits.isEmpty());
            assertTrue(runtime.keyDown(UiKey.UP, KeyModifiers.SHIFT));
            assertEquals(List.of(.26, 0.0, .26, .1), samples);
            assertEquals(List.of(0x40131a13), changes);
            assertEquals(changes, commits);
            assertEquals(area.value(), state.get().get());
            assertEquals(.26, area.saturation());
            assertEquals(.1, area.brightness());
            state.get().set(0xa0000000);
            assertEquals(120, area.hue());
            assertEquals(.26, area.saturation());
            assertEquals(0, area.brightness());
            assertTrue(runtime.keyDown(UiKey.DOWN));
            assertEquals(4, samples.size());
            area.disabled(true);
            assertFalse(runtime.keyDown(UiKey.UP));
            assertFalse(runtime.mouseDown(10, 10, 0));
            assertEquals(0xa0000000, area.value());
        }
    }

    @Test
    void paintsTwoFullGradientsAndAStyledCursorInsidePadding() {
        ColorArea area = new ColorArea().value(0x200000ff).hsv(240, .5, .5)
            .style(s -> s.size(105, 55).padding(2));
        area.styleSheet(GcssStyleSheet.parse("color-area::part(cursor) { width: 9px; height: 5px; background: #123456; }"));
        List<Gradient> gradients = new ArrayList<>();
        Canvas canvas = new Canvas() {
            @Override public void fillGradientRect(int l, int t, int r, int b, int from, int to, boolean horizontal) {
                gradients.add(new Gradient(new UiRect(l, t, r, b), from, to, horizontal));
            }
        };
        try (UiRuntime runtime = new UiRuntime(scope -> area, () -> text -> Size.ZERO, 105, 55)) {
            runtime.render(canvas);
            UiRect field = new UiRect(2, 2, 103, 53);
            assertEquals(List.of(new Gradient(field, 0xffffffff, 0xff0000ff, true),
                new Gradient(field, 0, 0xff000000, false)), gradients);
            assertEquals(new UiRect(48, 25, 57, 30), area.cursorBounds());
            assertEquals(List.of(new Fill(area.cursorBounds(), 0xff123456)), canvas.fills);
            area.hsv(240, 1, 0);
            assertEquals(new UiRect(94, 48, 103, 53), area.cursorBounds());
        }
    }

    @Test
    void transformedGradientsUseTheHostUnlessOpacityMustBeAppliedAfterInterpolation() {
        List<Gradient> gradients = new ArrayList<>();
        Canvas host = new Canvas() {
            @Override public void fillGradientRect(int l, int t, int r, int b, int from, int to, boolean horizontal) {
                gradients.add(new Gradient(new UiRect(l, t, r, b), from, to, horizontal));
            }
        };
        var geometry = new VisualGeometry(10, 20, 2);
        var transformed = new TransformedPaintCanvas(host, geometry);
        transformed.fillGradientRect(1, 2, 4, 8, 0xffffffff, 0xff0000ff, true);
        transformed.fillGradientRect(1, 2, 4, 8, 0, 0xff000000, false);
        UiRect bounds = new UiRect(1, 2, 4, 8);
        assertEquals(List.of(new Gradient(bounds, 0xffffffff, 0xff0000ff, true),
            new Gradient(bounds, 0, 0xff000000, false)), gradients);
        assertTrue(host.fills.isEmpty());

        var tinted = new TransformedPaintCanvas(host, VisualGeometry.IDENTITY, .5);
        tinted.fillGradientRect(0, 0, 1, 72, 0, 0xff000000, false);
        assertEquals(2, gradients.size());
        // Row 3: round(round(255 * 3 / 71) * .5) = 6, but rounding the endpoint first gives 5.
        assertEquals(new Fill(new UiRect(0, 3, 1, 4), 0x06000000), host.fills.get(2));
    }

    @Test
    void swatchBindsWithoutFocusAndTilesOnlyItsContentBehindTranslucentColor() {
        AtomicReference<State<Integer>> state = new AtomicReference<>();
        ColorSwatch swatch = new ColorSwatch().style(s -> s.size(15, 11).padding(1));
        Canvas canvas = new Canvas();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            state.set(scope.state(0x80204060));
            return swatch.value(scope.derived(state.get(), color -> color));
        }, () -> text -> Size.ZERO, 15, 11)) {
            assertFalse(runtime.focus(swatch));
            runtime.render(canvas);
            UiRect content = new UiRect(1, 1, 14, 10);
            assertTrue(canvas.fills.stream().allMatch(fill -> content.contains(fill.bounds)));
            assertEquals(new Fill(content, 0x80204060), canvas.fills.remove(canvas.fills.size() - 1));
            assertEquals(2, canvas.fills.stream().map(Fill::color).distinct().count());
            assertTrue(canvas.fills.stream().allMatch(fill -> (fill.color >>> 24) == 255));
            canvas.fills.clear();
            state.get().set(0xffff8800);
            runtime.render(canvas);
            assertEquals(List.of(new Fill(content, 0xffff8800)), canvas.fills);
        }
    }

    @Test
    void transformedCheckerboardKeepsLocalGeometryAndTintsBothColors() {
        record Checker(UiRect bounds, int size, int base, int tile) { }
        List<Checker> calls = new ArrayList<>();
        Canvas host = new Canvas() {
            @Override public void fillCheckerboard(UiRect bounds, int size, int base, int tile) {
                calls.add(new Checker(bounds, size, base, tile));
            }
        };
        UiRect bounds = new UiRect(-3, 2, 10, 9);
        var canvas = new TransformedPaintCanvas(host, new VisualGeometry(10, 20, 2), .5);
        canvas.fillCheckerboard(bounds, 3, 0xff123456, 0x80456789);
        assertEquals(List.of(new Checker(bounds, 3, 0x80123456, 0x40456789)), calls);
        assertTrue(host.fills.isEmpty());
    }

    @Test
    void checkerboardFallbackClipsAlternatingTilesWithoutOverflow() {
        Canvas canvas = new Canvas();
        UiRect bounds = new UiRect(-5, -3, 2, 2);
        canvas.fillCheckerboard(bounds, 4, 0xffeeeeee, 0xffaaaaaa);
        assertEquals(List.of(new Fill(bounds, 0xffeeeeee),
            new Fill(new UiRect(-5, -3, -1, 1), 0xffaaaaaa),
            new Fill(new UiRect(-1, 1, 2, 2), 0xffaaaaaa)), canvas.fills);

        canvas.fills.clear();
        UiRect small = new UiRect(2, 3, 5, 7);
        canvas.fillCheckerboard(small, Integer.MAX_VALUE, -1, 0xff000000);
        assertEquals(List.of(new Fill(small, -1), new Fill(small, 0xff000000)), canvas.fills);
    }

    @Test
    void checkerboardFallbackSkipsEmptyBoundsAndRejectsNonPositiveTiles() {
        Canvas canvas = new Canvas();
        canvas.fillCheckerboard(new UiRect(1, 2, 1, 5), 4, -1, 0);
        canvas.fillCheckerboard(new UiRect(1, 5, 3, 2), 4, -1, 0);
        UiRect bounds = new UiRect(0, 0, 5, 5);
        assertThrows(IllegalArgumentException.class, () -> canvas.fillCheckerboard(bounds, 0, -1, 0));
        assertThrows(IllegalArgumentException.class, () -> canvas.fillCheckerboard(bounds, -1, -1, 0));
        assertTrue(canvas.fills.isEmpty());
    }

    @Test
    void gradientFallbackUsesPremultipliedRowsOrColumnsAndHandlesDegenerateBounds() {
        Canvas canvas = new Canvas();
        canvas.fillGradientRect(1, 2, 4, 8, 0xffff0000, 0x000000ff, true);
        assertEquals(List.of(new Fill(new UiRect(1, 2, 2, 8), 0xffff0000),
            new Fill(new UiRect(2, 2, 3, 8), 0x80ff0000)), canvas.fills);
        canvas.fills.clear();
        canvas.fillGradientRect(-2, 3, 5, 6, 0xff00ff00, 0xff0000ff, false);
        assertEquals(List.of(new Fill(new UiRect(-2, 3, 5, 4), 0xff00ff00),
            new Fill(new UiRect(-2, 4, 5, 5), 0xff008080), new Fill(new UiRect(-2, 5, 5, 6), 0xff0000ff)), canvas.fills);
        canvas.fills.clear();
        canvas.fillGradientRect(0, 0, 0, 5, -1, 0, false);
        canvas.fillGradientRect(0, 5, 3, 2, -1, 0, true);
        canvas.fillGradientRect(0, 0, 1, 5, -1, 0, true);
        assertEquals(List.of(new Fill(new UiRect(0, 0, 1, 5), -1)), canvas.fills);
    }

    private record Gradient(UiRect bounds, int from, int to, boolean horizontal) { }
    private record Fill(UiRect bounds, int color) { }

    private static class Canvas implements PaintCanvas {
        final List<Fill> fills = new ArrayList<>();
        @Override public void fillRect(int l, int t, int r, int b, int color) {
            fills.add(new Fill(new UiRect(l, t, r, b), color));
        }
        @Override public void drawText(String text, int x, int y, int color, boolean shadow) { }
        @Override public void pushClip(int l, int t, int r, int b) { }
        @Override public void popClip() { }
    }
}
