package dev.aika.guil.ui;

import dev.aika.guil.Direction;
import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RangeSliderTest {
    private static final UiHost HOST = () -> text -> new Size(text.length() * 6, 10);
    private record Values(double lower, double upper) { }

    private final List<Values> changes = new ArrayList<>();
    private final List<Values> commits = new ArrayList<>();
    private final RangeSlider range = Ui.rangeSlider(0, 100).values(20, 70).step(1)
        .onChange((lo, hi) -> changes.add(new Values(lo, hi)))
        .onCommit((lo, hi) -> commits.add(new Values(lo, hi)))
        .style(s -> s.size(108, 20));

    private UiRuntime mount() {
        return new UiRuntime(scope -> range, HOST, 108, 20);
    }

    @Test
    void valuesAndStepValidateAndSnapWithoutOverflow() {
        assertThrows(IllegalArgumentException.class, () -> Ui.rangeSlider(1, 0));
        assertThrows(IllegalArgumentException.class, () -> Ui.rangeSlider(0, Double.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> range.values(2, 1));
        assertThrows(IllegalArgumentException.class, () -> range.values(Double.NaN, 1));
        assertThrows(IllegalArgumentException.class, () -> range.step(-1));
        range.values(-1, 102).step(1e-25);
        assertEquals(0, range.lower());
        assertEquals(100, range.upper());
        double limit = Double.MAX_VALUE;
        var extremes = Ui.rangeSlider(-limit, limit).step(limit).style(s -> s.size(108, 20));
        try (UiRuntime runtime = new UiRuntime(scope -> extremes, HOST, 108, 20)) {
            assertEquals(-limit, extremes.lower());
            assertEquals(limit, extremes.upper());
            assertTrue(runtime.focus(extremes));
            assertTrue(runtime.keyDown(UiKey.RIGHT));
            assertEquals(0, extremes.lower());
            assertEquals(50, extremes.lowerThumbBounds().left());
            assertTrue(runtime.keyDown(UiKey.END));
            assertEquals(limit, extremes.lower());
        }
    }

    @Test
    void boundFieldsFollowBothThumbsAndExternalEditsWithoutFiringSliderCallbacks() {
        try (UiRuntime runtime = new UiRuntime(scope -> {
            State<Double> lo = scope.state(20.0), hi = scope.state(70.0);
            assertThrows(IllegalArgumentException.class, () -> Ui.rangeSlider(0, 100, lo, lo));
            return Ui.column(Ui.rangeSlider(0, 100, lo, hi).step(1).style(s -> s.size(108, 20))
                    .onChange((a, b) -> changes.add(new Values(a, b)))
                    .onCommit((a, b) -> commits.add(new Values(a, b))),
                Ui.numberField(0, 100, lo), Ui.numberField(0, 100, hi));
        }, HOST, 240, 100)) {
            var slider = (RangeSlider) runtime.root().children().get(0);
            var lo = (NumberField) runtime.root().children().get(1);
            var hi = (NumberField) runtime.root().children().get(2);
            assertTrue(runtime.mouseDown(34, 10, 0));
            assertEquals("30", lo.text());
            assertTrue(runtime.mouseUp(34, 10, 0));
            assertTrue(runtime.keyDown(UiKey.TAB));
            assertTrue(runtime.keyDown(UiKey.RIGHT));
            assertEquals("71", hi.text());
            assertTrue(runtime.focus(lo.textField()));
            runtime.keyDown(UiKey.A, KeyModifiers.CONTROL);
            "99".codePoints().forEach(runtime::charTyped);
            assertEquals(71, slider.lower());
            assertEquals(71, lo.value());
            assertEquals("99", lo.text());
            assertFalse(lo.valid());
            assertTrue(runtime.keyDown(UiKey.ENTER));
            assertEquals("71", lo.text());
            assertTrue(lo.valid());
            slider.values(20, 70);
            assertTrue(runtime.focus(hi.textField()));
            runtime.keyDown(UiKey.A, KeyModifiers.CONTROL);
            "85".codePoints().forEach(runtime::charTyped);
            assertEquals(85, slider.upper());
            assertEquals("85", hi.text());
            assertEquals(List.of(new Values(30, 70), new Values(30, 71)), changes);
            assertEquals(changes, commits);
        }
    }

    @Test
    void batchedMovesUseBothNewBoundsAndWriteCorrectionsBackToTheEditedState() {
        var states = new ArrayList<State<Double>>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            states.add(scope.state(21.0));
            states.add(scope.state(68.0));
            return Ui.rangeSlider(0, 100, states.get(0), states.get(1)).step(5)
                .onChange((lo, hi) -> fail("external update"));
        }, HOST, 108, 20)) {
            RangeSlider slider = (RangeSlider) runtime.root();
            State<Double> lo = states.get(0), hi = states.get(1);
            assertEquals(20, lo.get());
            assertEquals(70, hi.get());
            runtime.batch(() -> { lo.set(80.0); hi.set(95.0); });
            assertEquals(80, slider.lower());
            assertEquals(95, slider.upper());
            hi.set(20.0);
            assertEquals(80, hi.get());
            lo.set(110.0);
            assertEquals(80, lo.get());
            slider.values(10, 30);
            assertEquals(10, lo.get());
            assertEquals(30, hi.get());
        }
    }

    @Test
    void trackPressMovesTheNearestThumbAndCaptureNeverSwapsEnds() {
        try (UiRuntime runtime = mount()) {
            assertTrue(runtime.mouseDown(34, 10, 0));
            assertEquals(30, range.lower());
            assertTrue(runtime.mouseDrag(94, 10, 0, 60, 0));
            assertTrue(runtime.mouseDrag(44, 10, 0, -50, 0));
            assertEquals(List.of(new Values(30, 70), new Values(70, 70), new Values(40, 70)), changes);
            assertTrue(commits.isEmpty());
            assertTrue(runtime.mouseUp(44, 10, 0));

            assertTrue(runtime.mouseDown(64, 10, 0));
            assertEquals(60, range.upper());
            assertTrue(runtime.mouseDrag(14, 10, 0, -50, 0));
            assertTrue(runtime.mouseUp(14, 10, 0));
            assertEquals(List.of(new Values(40, 70), new Values(40, 40)), commits);
        }
    }

    @Test
    void dragDirectionSeparatesCoincidentThumbs() {
        range.values(50, 50);
        try (UiRuntime runtime = mount()) {
            assertTrue(runtime.mouseDown(54, 10, 0));
            assertTrue(runtime.mouseDrag(34, 10, 0, -20, 0));
            assertTrue(runtime.mouseUp(34, 10, 0));
            range.values(50, 50);
            assertTrue(runtime.mouseDown(54, 10, 0));
            assertTrue(runtime.mouseDrag(74, 10, 0, 20, 0));
            assertTrue(runtime.mouseUp(74, 10, 0));
            assertEquals(List.of(new Values(30, 50), new Values(50, 70)), commits);
        }
    }

    @Test
    void rtlMirrorsPointerAndHorizontalKeysButNotVerticalKeys() {
        range.style(s -> s.direction(Direction.RTL));
        try (UiRuntime runtime = mount()) {
            assertEquals(80, range.lowerThumbBounds().left());
            assertEquals(30, range.upperThumbBounds().left());
            assertTrue(runtime.mouseDown(24, 10, 0));
            assertTrue(runtime.mouseUp(24, 10, 0));
            assertTrue(runtime.keyDown(UiKey.LEFT));
            assertTrue(runtime.keyDown(UiKey.DOWN));
            assertTrue(runtime.keyDown(UiKey.RIGHT));
            assertTrue(runtime.keyDown(UiKey.UP));
            assertEquals(List.of(new Values(20, 80), new Values(20, 81), new Values(20, 80),
                new Values(20, 79), new Values(20, 80)), commits);
        }
    }

    @Test
    void tabVisitsBothThumbsInBothDirectionsAndKeysAdjustOnlyTheFocusedEnd() {
        Button before = Ui.button("before");
        Button after = Ui.button("after");
        try (UiRuntime runtime = new UiRuntime(scope -> Ui.column(before, range, after), HOST, 108, 80)) {
            assertTrue(runtime.focus(before));
            assertTrue(runtime.keyDown(UiKey.TAB));
            assertThumbFocus(runtime, true);
            assertTrue(runtime.keyDown(UiKey.RIGHT));
            assertTrue(runtime.keyDown(UiKey.END));
            assertTrue(runtime.keyDown(UiKey.HOME));

            assertTrue(runtime.keyDown(UiKey.TAB));
            assertThumbFocus(runtime, false);
            assertTrue(runtime.keyDown(UiKey.LEFT));
            assertTrue(runtime.keyDown(UiKey.HOME));
            assertTrue(runtime.keyDown(UiKey.END));
            assertEquals(List.of(new Values(21, 70), new Values(70, 70), new Values(0, 70),
                new Values(0, 69), new Values(0, 0), new Values(0, 100)), commits);
            assertEquals(changes, commits);
            assertTrue(runtime.keyDown(UiKey.TAB));
            assertSame(after, runtime.focused());

            assertTrue(runtime.keyDown(UiKey.TAB, KeyModifiers.SHIFT));
            assertThumbFocus(runtime, false);
            assertTrue(runtime.keyDown(UiKey.TAB, KeyModifiers.SHIFT));
            assertThumbFocus(runtime, true);
            assertTrue(runtime.keyDown(UiKey.TAB, KeyModifiers.SHIFT));
            assertSame(before, runtime.focused());
        }
    }

    private void assertThumbFocus(UiRuntime runtime, boolean lower) {
        assertSame(range, runtime.focused());
        StylePart lo = range.partHandle("lower-thumb");
        StylePart hi = range.partHandle("upper-thumb");
        assertEquals(lower, lo.focused());
        assertEquals(lower, lo.focusVisible());
        assertEquals(!lower, hi.focused());
        assertEquals(!lower, hi.focusVisible());
    }

    @Test
    void cancellationAndDisablingDuringCaptureNeverCommit() {
        try (UiRuntime runtime = mount()) {
            assertTrue(runtime.mouseDown(34, 10, 0));
            runtime.cancelPointerCapture();
            assertFalse(range.partHandle("lower-thumb").active());
            assertFalse(runtime.mouseUp(34, 10, 0));
            assertTrue(runtime.mouseDown(84, 10, 0));
            range.disabled(true);
            assertFalse(runtime.mouseUp(84, 10, 0));
            assertFalse(runtime.mouseDown(4, 10, 0));
            runtime.keyDown(UiKey.RIGHT);
            assertEquals(List.of(new Values(30, 70), new Values(30, 80)), changes);
            assertTrue(commits.isEmpty());
        }
    }

    @Test
    void gcssHoverAndActiveBelongOnlyToTheHitAndCapturedThumb() {
        range.styleSheet(GcssStyleSheet.parse("""
            range-slider::part(lower-thumb):hover, range-slider::part(upper-thumb):hover { background: #112233; }
            range-slider::part(lower-thumb):active, range-slider::part(upper-thumb):active { background: #445566; }
            """));
        try (UiRuntime runtime = mount()) {
            StylePart lo = range.partHandle("lower-thumb");
            StylePart hi = range.partHandle("upper-thumb");
            runtime.mouseMove(24, 10);
            assertEquals(0xff112233, lo.style().backgroundColor());
            assertNull(hi.style().backgroundColor());
            assertTrue(runtime.mouseDown(24, 10, 0));
            assertEquals(0xff445566, lo.style().backgroundColor());
            assertNull(hi.style().backgroundColor());
            assertTrue(runtime.mouseUp(24, 10, 0));
            runtime.mouseMove(74, 10);
            assertNull(lo.style().backgroundColor());
            assertEquals(0xff112233, hi.style().backgroundColor());
            assertTrue(runtime.mouseDown(74, 10, 0));
            assertTrue(runtime.mouseDrag(14, 30, 0, -60, 20));
            assertNull(lo.style().backgroundColor());
            assertEquals(0xff445566, hi.style().backgroundColor());
            assertTrue(runtime.mouseUp(14, 30, 0));
            assertFalse(hi.active());
        }
    }

    @Test
    void styledPartsPaintAtTheirBoundsAndFillSpansTheThumbCenters() {
        range.styleSheet(GcssStyleSheet.parse("""
            range-slider::part(track) { width: 92px; height: 6px; background: #112233; }
            range-slider::part(fill) { height: 2px; background: #223344; }
            range-slider::part(lower-thumb) { width: 12px; height: 14px; background: #334455; }
            range-slider::part(upper-thumb) { width: 16px; height: 10px; background: #445566; }
            """));
        try (UiRuntime runtime = mount()) {
            Canvas canvas = new Canvas();
            runtime.render(canvas);
            UiRect lo = range.lowerThumbBounds();
            UiRect hi = range.upperThumbBounds();
            assertEquals(new UiRect(8, 7, 100, 13), range.trackBounds());
            assertEquals(new UiRect(lo.left(), 3, lo.left() + 12, 17), lo);
            assertEquals(new UiRect(hi.left(), 5, hi.left() + 16, 15), hi);
            assertEquals(range.trackBounds(), canvas.fills.get(0xff112233));
            assertEquals(new UiRect(lo.left() + 6, 9, hi.left() + 8, 11), canvas.fills.get(0xff223344));
            assertEquals(lo, canvas.fills.get(0xff334455));
            assertEquals(hi, canvas.fills.get(0xff445566));
        }
    }

    private static final class Canvas implements PaintCanvas {
        final Map<Integer, UiRect> fills = new HashMap<>();

        @Override public void fillRect(int l, int t, int r, int b, int color) {
            fills.put(color, new UiRect(l, t, r, b));
        }
        @Override public void drawText(String text, int x, int y, int color, boolean shadow) { }
        @Override public void pushClip(int l, int t, int r, int b) { }
        @Override public void popClip() { }
    }
}
