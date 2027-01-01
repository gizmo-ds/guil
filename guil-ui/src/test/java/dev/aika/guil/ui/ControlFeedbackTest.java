package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class ControlFeedbackTest {
    @Test
    void sliderGestureUsesTheStyledTrackAndThumbIncludingPadding() {
        Slider slider = Ui.slider(0, 100).style(s -> s.size(120, 30).padding(5, 10));
        slider.styleSheet(GcssStyleSheet.parse("""
            slider::part(track) { width: 80%; height: 4px; }
            slider::part(thumb) { width: 20px; height: 12px; }
            """));
        try (UiRuntime runtime = new UiRuntime(scope -> slider, () -> text -> Size.ZERO, 120, 30)) {
            assertEquals(new UiRect(20, 9, 40, 21), slider.thumbBounds());
            assertTrue(runtime.mouseDown(45, 15, 0));
            assertEquals(25, slider.value());
            assertEquals(new UiRect(35, 9, 55, 21), slider.thumbBounds());
            assertTrue(runtime.mouseDrag(90, 15, 0, 45, 0));
            assertTrue(runtime.mouseUp(90, 15, 0));
            assertEquals(100, slider.value());
            assertEquals(100, slider.thumbBounds().right());
        }
    }

    @Test
    void sliderMapsExtremeFiniteRangesInBothDirectionsAndStopsAtTheEnds() {
        double limit = Double.MAX_VALUE;
        List<Double> commits = new ArrayList<>();
        Slider slider = Ui.slider(-limit, limit).value(0).onCommit(commits::add).style(s -> s.size(108, 20));
        try (UiRuntime runtime = new UiRuntime(scope -> slider, () -> text -> Size.ZERO, 108, 20)) {
            assertEquals(50, slider.thumbBounds().left());
            assertTrue(runtime.mouseDown(4, 10, 0));
            assertEquals(-limit, slider.value());
            assertTrue(runtime.mouseDrag(54, 10, 0, 50, 0));
            assertEquals(0, slider.value());
            assertTrue(runtime.mouseDrag(104, 10, 0, 50, 0));
            assertTrue(runtime.mouseUp(104, 10, 0));
            assertEquals(limit, slider.value());
            assertEquals(100, slider.thumbBounds().left());
            assertTrue(runtime.keyDown(UiKey.RIGHT));
            assertEquals(List.of(limit), commits);
            assertTrue(runtime.keyDown(UiKey.LEFT));
            assertEquals(.9, slider.value() / limit, 1e-15);
            assertEquals(95, slider.thumbBounds().left());
            assertEquals(2, commits.size());
        }
    }

    @Test
    void sliderSnapsWithoutOverflowingTheStepCountOrDistanceFromMinimum() {
        double limit = Double.MAX_VALUE;
        Slider slider = Ui.slider(-limit, limit).step(limit);
        assertEquals(0, slider.value(1).value());
        assertEquals(limit, slider.value(limit * .75).value());
        assertEquals(0, slider.step(1).value(0).value());
        assertEquals(1, Ui.slider(0, 1).step(1e-25).value(1).value());
        assertEquals(-limit, slider.value(Double.POSITIVE_INFINITY).value());
    }

    @Test
    void sliderCancellationKeepsLiveChangesButOnlyFiniteReleasesCommit() {
        List<Double> commits = new ArrayList<>();
        List<Boolean> hover = new ArrayList<>();
        Slider slider = Ui.slider(0, 10).onCommit(commits::add).style(s -> s.size(100, 20));
        slider.onHover(hover::add);
        try (UiRuntime runtime = new UiRuntime(scope -> slider, () -> text -> Size.ZERO, 100, 20)) {
            StylePart thumb = slider.partHandle("thumb");
            runtime.mouseMove(1, 10);
            assertTrue(runtime.mouseDown(1, 10, 0));
            assertTrue(thumb.hovered());
            assertTrue(thumb.active());
            runtime.cancelPointerCapture();
            assertFalse(thumb.active());
            assertFalse(thumb.hovered());
            assertEquals(List.of(true, false), hover);
            assertSame(slider, runtime.focused());
            assertFalse(runtime.mouseUp(1, 10, 0));

            assertTrue(runtime.mouseDown(99, 10, 0));
            assertFalse(runtime.mouseUp(Double.NaN, 10, 1));
            assertTrue(thumb.active());
            assertTrue(runtime.mouseUp(99, Double.POSITIVE_INFINITY, 0));
            assertFalse(thumb.active());
            assertEquals(10, slider.value());
            assertTrue(commits.isEmpty());

            assertTrue(runtime.mouseDown(1, 10, 0));
            assertTrue(runtime.mouseDown(99, 10, 0));
            assertTrue(thumb.active());
            assertTrue(runtime.mouseUp(120, 10, 0));
            assertEquals(List.of(10.0), commits);
        }
    }

    @Test
    void controlsEmitSemanticFeedbackAndSliderCommitsPointerAndKeyboardChanges() {
        List<UiHost.Feedback> feedback = new ArrayList<>();
        List<Double> changes = new ArrayList<>();
        List<Double> commits = new ArrayList<>();
        AtomicReference<Button> buttonRef = new AtomicReference<>();
        AtomicReference<Checkbox> checkboxRef = new AtomicReference<>();
        AtomicReference<Slider> sliderRef = new AtomicReference<>();
        UiHost host = new UiHost() {
            @Override public TextMeasurer textMeasurer() { return text -> new Size(text.length() * 6, 10); }
            @Override public void onFeedback(Feedback event, UiNode node) { feedback.add(event); }
        };

        try (UiRuntime runtime = new UiRuntime(scope -> {
            Button button = Ui.button("go");
            Checkbox checkbox = Ui.checkbox("check");
            Slider slider = Ui.slider(0, 10).step(1).value(3).onChange(changes::add).onCommit(commits::add);
            buttonRef.set(button);
            checkboxRef.set(checkbox);
            sliderRef.set(slider);
            return Ui.column(button, checkbox, slider);
        }, host, 160, 90)) {
            click(runtime, buttonRef.get());
            click(runtime, checkboxRef.get());
            assertEquals(List.of(UiHost.Feedback.BUTTON_CLICK, UiHost.Feedback.TOGGLE), feedback);

            Slider slider = sliderRef.get();
            UiRect bounds = slider.bounds();
            assertTrue(runtime.mouseDown(bounds.right() - 1, bounds.top() + bounds.height() / 2.0, 0));
            assertTrue(runtime.mouseDrag(bounds.left() + 1, bounds.top() + bounds.height() / 2.0,
                0, -(bounds.width() - 2), 0));
            assertEquals(List.of(10.0, 0.0), changes);
            assertTrue(commits.isEmpty());
            assertTrue(runtime.mouseUp(bounds.left() + 1, bounds.top() + bounds.height() / 2.0, 0));
            assertEquals(List.of(0.0), commits, "pointer updates are committed once on release");

            assertTrue(runtime.keyDown(UiKey.RIGHT, 0));
            assertEquals(List.of(0.0, 1.0), commits, "keyboard changes commit immediately");
            assertEquals(UiHost.Feedback.SLIDER_STEP, feedback.get(2));
            assertEquals(3, feedback.size(), "feedback is only emitted for actual discrete slider adjustment");
        }
    }

    private static void click(UiRuntime runtime, UiNode node) {
        UiRect bounds = node.bounds();
        double x = (bounds.left() + bounds.right()) / 2.0;
        double y = (bounds.top() + bounds.bottom()) / 2.0;
        assertTrue(runtime.mouseDown(x, y, 0));
        assertTrue(runtime.mouseUp(x, y, 0));
    }
}
