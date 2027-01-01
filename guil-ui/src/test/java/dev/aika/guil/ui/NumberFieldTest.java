package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class NumberFieldTest {
    private static final UiHost HOST = () -> text -> new Size(text.length() * 6, 10);

    @Test
    void rejectsInvalidRangesAndSteps() {
        assertThrows(IllegalArgumentException.class, () -> new NumberField(1, 0));
        assertThrows(IllegalArgumentException.class, () -> new NumberField(Double.NaN, 1));
        assertThrows(IllegalArgumentException.class, () -> new NumberField(0, Double.POSITIVE_INFINITY));

        NumberField field = new NumberField(0, 10);
        assertThrows(IllegalArgumentException.class, () -> field.step(0));
        assertThrows(IllegalArgumentException.class, () -> field.step(-0.5));
        assertThrows(IllegalArgumentException.class, () -> field.step(Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> field.step(Double.POSITIVE_INFINITY));
    }

    @Test
    void startsAtMinWithFormattedText() {
        NumberField field = new NumberField(2.5, 10);
        assertEquals(2.5, field.value());
        assertEquals("2.5", field.text());
        assertEquals(1.0, field.step());
        assertTrue(field.valid());
    }

    @Test
    void typingInRangeUpdatesValueAndBoundState() {
        AtomicReference<State<Double>> stateRef = new AtomicReference<>();
        AtomicReference<NumberField> fieldRef = new AtomicReference<>();
        List<Double> changes = new ArrayList<>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            stateRef.set(scope.state(2.0));
            NumberField field = new NumberField(0, 10).value(stateRef.get()).onChange(changes::add);
            fieldRef.set(field);
            return field;
        }, HOST, 240, 40)) {
            NumberField field = fieldRef.get();
            assertEquals(2.0, field.value());
            assertEquals("2", field.text());

            replaceText(runtime, field, "7.5");
            assertEquals(7.5, field.value());
            assertEquals(7.5, stateRef.get().get());
            assertTrue(field.valid());
            assertEquals(7.5, changes.get(changes.size() - 1));

            runtime.keyDown(UiKey.ENTER, 0);
            assertEquals("7.5", field.text());
        }
    }

    @Test
    void synchronousNormalizationNotifiesOnlyForANetChange() {
        for (boolean bindFirst : List.of(false, true)) {
            var changes = new ArrayList<Double>();
            NumberField field = new NumberField(0, 10).onChange(changes::add);
            try (UiRuntime runtime = new UiRuntime(scope -> {
                State<Double> state = scope.state(2.0);
                if (bindFirst) field.value(state);
                field.bind(state, value -> {
                    if (value == 3.0) state.set(2.0);
                    if (value == 5.0) state.set(4.0);
                });
                if (!bindFirst) field.value(state);
                return field;
            }, HOST, 240, 40)) {
                replaceText(runtime, field, "3");
                assertEquals(2.0, field.value());
                assertEquals("2", field.text());
                assertTrue(changes.isEmpty());
                replaceText(runtime, field, "5");
                assertEquals(4.0, field.value());
                assertEquals("4", field.text());
                assertEquals(List.of(4.0), changes);
            }
        }
    }

    @Test
    void batchedStateEchoPreservesTheUserDraft() {
        AtomicReference<State<Double>> stateRef = new AtomicReference<>();
        AtomicReference<NumberField> fieldRef = new AtomicReference<>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            stateRef.set(scope.state(0.0));
            NumberField field = new NumberField(0, 10).value(stateRef.get());
            fieldRef.set(field);
            return field;
        }, HOST, 240, 40)) {
            NumberField field = fieldRef.get();
            runtime.batch(() -> replaceText(runtime, field, "07"));

            assertEquals(7.0, field.value());
            assertEquals(7.0, stateRef.get().get());
            assertEquals("07", field.text(), "a deferred numeric echo must not normalize the draft");
            assertTrue(field.valid());
        }
    }

    @Test
    void uiFactoryBuildsAWorkingNumberField() {
        AtomicReference<State<Double>> stateRef = new AtomicReference<>();
        AtomicReference<NumberField> fieldRef = new AtomicReference<>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            stateRef.set(scope.state(2.0));
            NumberField field = Ui.numberField(0, 10, stateRef.get()).step(0.5);
            fieldRef.set(field);
            return field;
        }, HOST, 240, 40)) {
            NumberField field = fieldRef.get();
            assertEquals(2.0, field.value());
            assertEquals("2", field.text());

            replaceText(runtime, field, "4.5");
            assertEquals(4.5, field.value());
            assertEquals(4.5, stateRef.get().get());
        }
    }

    @Test
    void intermediateTextStaysValidAndKeepsCommittedValue() {
        NumberField field = new NumberField(0, 10);
        try (UiRuntime runtime = new UiRuntime(scope -> field, HOST, 240, 40)) {
            replaceText(runtime, field, "-");
            assertTrue(field.valid(), "a lone minus sign is intermediate input");
            assertEquals(0.0, field.value());

            replaceText(runtime, field, "1e");
            assertTrue(field.valid(), "an unfinished exponent is intermediate input");
            assertEquals(1.0, field.value());

            replaceText(runtime, field, ".");
            assertTrue(field.valid(), "a lone decimal point is intermediate input");
            assertEquals(1.0, field.value());
        }
    }

    @Test
    void invalidAndOutOfRangeTextDoNotCorruptValue() {
        NumberField field = new NumberField(0, 10);
        try (UiRuntime runtime = new UiRuntime(scope -> field, HOST, 240, 40)) {
            replaceText(runtime, field, "abc");
            assertFalse(field.valid());
            assertEquals(0.0, field.value(), "unparseable text leaves the committed value alone");

            replaceText(runtime, field, "11");
            assertFalse(field.valid());
            assertEquals(1.0, field.value(), "the last in-range keystroke remains committed");

            runtime.keyDown(UiKey.ENTER, 0);
            assertTrue(field.valid());
            assertEquals("1", field.text());
            assertEquals(1.0, field.value());
        }
    }

    @Test
    void enterNormalizesValidText() {
        NumberField field = new NumberField(0, 10);
        try (UiRuntime runtime = new UiRuntime(scope -> field, HOST, 240, 40)) {
            replaceText(runtime, field, "05.50");
            assertEquals(5.5, field.value());
            assertEquals("05.50", field.text());

            runtime.keyDown(UiKey.ENTER, 0);
            assertTrue(field.valid());
            assertEquals("5.5", field.text());
            assertEquals(5.5, field.value());
        }
    }

    @Test
    void undoRestoresDraftAcrossNormalizationAndStepsWithoutDuplicateNotifications() {
        var changes = new ArrayList<Double>();
        var field = Ui.numberField(0, 10).onChange(changes::add);
        try (UiRuntime runtime = new UiRuntime(scope -> field, HOST, 240, 40)) {
            replaceText(runtime, field, "007");
            runtime.keyDown(UiKey.ENTER);
            assertEquals("7", field.text());
            runtime.keyDown(UiKey.Z, KeyModifiers.CONTROL);
            assertEquals("007", field.text());
            assertEquals(7, field.value());
            click(runtime, field.incrementButton());
            assertEquals("8", field.text());
            assertTrue(runtime.focus(field.textField()));
            runtime.keyDown(UiKey.Z, KeyModifiers.CONTROL);
            assertEquals("007", field.text());
            assertEquals(7, field.value());
            runtime.keyDown(UiKey.Y, KeyModifiers.CONTROL);
            assertEquals("8", field.text());
            assertEquals(List.of(7.0, 8.0, 7.0, 8.0), changes);
        }
    }

    @Test
    void undoToAnIncompleteOrInvalidDraftRestoresTheLastCommittedNumber() {
        for (String draft : List.of("-", "x", "99")) {
            var state = new AtomicReference<State<Double>>();
            var changes = new ArrayList<Double>();
            var field = Ui.numberField(0, 10).onChange(changes::add);
            try (UiRuntime runtime = new UiRuntime(scope -> {
                state.set(scope.state(5.0));
                return field.value(state.get());
            }, HOST, 240, 40)) {
                assertTrue(runtime.focus(field.textField()));
                runtime.keyDown(UiKey.A, KeyModifiers.CONTROL);
                runtime.clipboardText(draft);
                runtime.keyDown(UiKey.V, KeyModifiers.CONTROL);
                assertEquals(5, field.value());
                var box = field.textField().bounds();
                assertTrue(runtime.mouseScroll(box.left() + 1, box.top() + 1, 0, 1));
                assertEquals(6, field.value());
                runtime.keyDown(UiKey.Z, KeyModifiers.CONTROL);
                assertEquals(draft, field.text());
                assertEquals(draft.equals("-"), field.valid());
                assertEquals(5, field.value());
                assertEquals(5.0, state.get().get());
                runtime.keyDown(UiKey.Y, KeyModifiers.CONTROL);
                assertEquals("6", field.text());
                assertEquals(List.of(6.0, 5.0, 6.0), changes);
            }
        }
    }

    @Test
    void rebindingTheSameNumberCannotUndoIntoThePreviousModel() {
        var next = new AtomicReference<State<Double>>();
        var field = Ui.numberField(0, 10);
        try (UiRuntime runtime = new UiRuntime(scope -> {
            next.set(scope.state(7.0));
            return field.value(scope.state(3.0));
        }, HOST, 240, 40)) {
            replaceText(runtime, field, "7");
            field.value(next.get());
            runtime.keyDown(UiKey.Z, KeyModifiers.CONTROL);
            assertEquals("7", field.text());
            assertEquals(7.0, next.get().get());
        }
    }

    @Test
    void stepButtonsCommitAndClamp() {
        List<Double> changes = new ArrayList<>();
        NumberField field = new NumberField(0, 1).step(0.25).onChange(changes::add);
        try (UiRuntime runtime = new UiRuntime(scope -> field, HOST, 240, 40)) {
            field.value(0.5);

            click(runtime, field.incrementButton());
            assertEquals(0.75, field.value());
            assertEquals("0.75", field.text());

            click(runtime, field.incrementButton());
            assertEquals(1.0, field.value());
            assertEquals("1", field.text());

            click(runtime, field.incrementButton());
            assertEquals(1.0, field.value(), "stepping above max is clamped");
            assertEquals(List.of(0.75, 1.0), changes, "no change notification at the boundary");

            click(runtime, field.decrementButton());
            assertEquals(0.75, field.value());
            assertEquals(List.of(0.75, 1.0, 0.75), changes);
        }
    }

    @Test
    void wheelStepsOnlyWithFocusAndPositiveDeltaIncrements() {
        List<UiHost.Feedback> feedback = new ArrayList<>();
        UiHost host = new UiHost() {
            @Override public TextMeasurer textMeasurer() { return text -> new Size(text.length() * 6, 10); }
            @Override public void onFeedback(Feedback event, UiNode node) { feedback.add(event); }
        };
        NumberField field = new NumberField(0, 10).step(2);
        try (UiRuntime runtime = new UiRuntime(scope -> field, host, 240, 40)) {
            field.value(4);
            UiRect bounds = field.textField().bounds();
            double x = (bounds.left() + bounds.right()) / 2.0;
            double y = (bounds.top() + bounds.bottom()) / 2.0;

            assertFalse(runtime.mouseScroll(x, y, 0, 1),
                "the wheel is ignored while focus is outside the field");
            assertEquals(4.0, field.value());
            assertTrue(feedback.isEmpty(), "an ignored wheel event emits no feedback");

            assertTrue(runtime.focus(field.textField()));
            assertTrue(runtime.mouseScroll(x, y, 0, 1));
            assertEquals(6.0, field.value(), "a positive delta increments");
            assertTrue(runtime.mouseScroll(x, y, 0, 1));
            assertEquals(8.0, field.value());
            assertTrue(runtime.mouseScroll(x, y, 0, 1));
            assertEquals(10.0, field.value());
            assertTrue(runtime.mouseScroll(x, y, 0, 1));
            assertEquals(10.0, field.value(), "wheel stepping is clamped");
            assertTrue(runtime.mouseScroll(x, y, 0, -1));
            assertEquals(8.0, field.value(), "a negative delta decrements");

            assertTrue(runtime.focus(field.incrementButton()));
            assertTrue(runtime.mouseScroll(x, y, 0, 1));
            assertEquals(10.0, field.value(), "a focused step button also enables the wheel");
            assertTrue(runtime.focus(field.decrementButton()));
            assertTrue(runtime.mouseScroll(x, y, 0, -1));
            assertEquals(8.0, field.value());

            assertEquals(List.of(UiHost.Feedback.SLIDER_STEP, UiHost.Feedback.SLIDER_STEP,
                UiHost.Feedback.SLIDER_STEP, UiHost.Feedback.SLIDER_STEP,
                UiHost.Feedback.SLIDER_STEP, UiHost.Feedback.SLIDER_STEP), feedback,
                "feedback is emitted for each actual wheel step, not for a clamped no-op");
        }
    }

    @Test
    void steppingAtExtremeBoundsClampsInsteadOfWrapping() {
        NumberField field = new NumberField(-Double.MAX_VALUE, Double.MAX_VALUE).step(Double.MAX_VALUE);
        field.textField().style(style -> style.width(80));
        try (UiRuntime runtime = new UiRuntime(scope -> field, HOST, 240, 40)) {
            field.value(Double.MAX_VALUE);
            click(runtime, field.incrementButton());
            assertEquals(Double.MAX_VALUE, field.value(),
                "an overflowing step clamps to max instead of wrapping to min");

            click(runtime, field.decrementButton());
            assertEquals(0.0, field.value(), "max - max is zero");

            field.value(-Double.MAX_VALUE);
            click(runtime, field.decrementButton());
            assertEquals(-Double.MAX_VALUE, field.value(),
                "an underflowing step clamps to min instead of wrapping to max");

            click(runtime, field.incrementButton());
            assertEquals(0.0, field.value(), "min + max is zero");
        }
    }

    @Test
    void externalStateWritesClampAndDoNotFireOnChange() {
        AtomicReference<State<Double>> stateRef = new AtomicReference<>();
        List<Double> changes = new ArrayList<>();
        AtomicReference<NumberField> fieldRef = new AtomicReference<>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            stateRef.set(scope.state(5.0));
            NumberField field = new NumberField(0, 10).value(stateRef.get()).onChange(changes::add);
            fieldRef.set(field);
            return field;
        }, HOST, 240, 40)) {
            NumberField field = fieldRef.get();
            assertEquals(5.0, field.value());
            assertEquals("5", field.text());

            stateRef.get().set(12.0);
            assertEquals(10.0, field.value());
            assertEquals("10", field.text());

            stateRef.get().set(-3.0);
            assertEquals(0.0, field.value());
            assertEquals("0", field.text());
            assertTrue(changes.isEmpty(), "external state writes are not user changes");
        }
    }

    @Test
    void programmaticValueClampsWithoutNotifyingOrSnapping() {
        List<Double> changes = new ArrayList<>();
        NumberField field = new NumberField(0, 10).step(2).onChange(changes::add);
        try (UiRuntime runtime = new UiRuntime(scope -> field, HOST, 240, 40)) {
            field.value(5.5);
            assertEquals(5.5, field.value(), "typed/programmatic values are not snapped to the step grid");
            assertEquals("5.5", field.text());

            field.value(20);
            assertEquals(10.0, field.value());
            assertEquals("10", field.text());

            field.value(Double.NaN);
            assertEquals(0.0, field.value());
            assertEquals("0", field.text());
            assertTrue(changes.isEmpty());
        }
    }

    @Test
    void disabledPropagatesToEditorAndButtons() {
        NumberField field = new NumberField(0, 10);
        try (UiRuntime runtime = new UiRuntime(scope -> field, HOST, 240, 40)) {
            field.disabled(true);
            assertTrue(field.disabled());
            assertTrue(field.textField().disabled());
            assertTrue(field.decrementButton().disabled());
            assertTrue(field.incrementButton().disabled());

            field.disabled(false);
            assertFalse(field.disabled());
            assertFalse(field.textField().disabled());
            assertFalse(field.decrementButton().disabled());
            assertFalse(field.incrementButton().disabled());
        }
    }

    @Test
    void invalidTextDrawsTheInvalidOutlineAroundTheEditor() {
        int invalid = 0xffb22222;
        NumberField field = new NumberField(0, 10).invalidBorderColor(invalid);
        try (UiRuntime runtime = new UiRuntime(scope -> field, HOST, 240, 40)) {
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas);
            assertFalse(canvas.fillColors.contains(invalid));

            replaceText(runtime, field, "abc");
            assertFalse(field.valid());
            canvas.clear();
            runtime.render(canvas);

            UiRect editor = field.textField().bounds();
            UiRect composite = field.bounds();
            assertTrue(canvas.hasFill(new UiRect(editor.left(), editor.top(), editor.right(), editor.top() + 1),
                invalid), "invalid text is outlined with the configured color");
            assertTrue(canvas.hasFill(new UiRect(editor.left(), editor.top() + 1, editor.left() + 1, editor.bottom() - 1),
                invalid));
            assertFalse(canvas.hasFill(new UiRect(composite.left(), composite.top(), composite.right(), composite.top() + 1),
                invalid), "the outline follows the editor, not the whole composite");
        }
    }

    @Test
    void invalidOutlineInheritsThemeUnlessExplicitlyOverridden() {
        int themed = 0xFF234567;
        UiTheme theme = UiTheme.builder().invalidBorderColor(themed).build().toBuilder().build();
        assertEquals(themed, theme.invalidBorderColor());
        NumberField field = new NumberField(0, 10);
        try (UiRuntime runtime = new UiRuntime(scope -> field, HOST, 240, 40)) {
            runtime.theme(theme);
            replaceText(runtime, field, "abc");
            assertInvalidOutline(runtime, field, themed);
            field.invalidBorderColor(0xFFABCDEF);
            assertEquals(0xFFABCDEF, field.invalidBorderColor());
            assertInvalidOutline(runtime, field, 0xFFABCDEF);
            field.invalidBorderColor(0);
            assertEquals(0, field.invalidBorderColor());
            RecordingCanvas transparent = new RecordingCanvas();
            runtime.render(transparent);
            assertFalse(transparent.fillColors.contains(themed));
            assertFalse(transparent.fillColors.contains(0));
            field.invalidBorderColor(null);
            assertNull(field.invalidBorderColor());
            assertInvalidOutline(runtime, field, themed);
        }
    }

    private static void assertInvalidOutline(UiRuntime runtime, NumberField field, int color) {
        RecordingCanvas canvas = new RecordingCanvas();
        runtime.render(canvas);
        UiRect editor = field.textField().bounds();
        assertTrue(canvas.hasFill(new UiRect(editor.left(), editor.top(), editor.right(), editor.top() + 1), color));
    }

    @Test
    void invalidOutlineFollowsTheEditorPaintTransform() {
        int invalid = 0xffdb3020;
        NumberField field = new NumberField(0, 10).invalidBorderColor(invalid);
        field.textField().visual(visual -> visual.translateX(10).translateY(5).scale(0.5));
        try (UiRuntime runtime = new UiRuntime(scope -> field, HOST, 240, 40)) {
            replaceText(runtime, field, "abc");
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas);

            UiRect expected = field.textField().localGeometry.screenRect(field.textField().bounds());
            assertTrue(canvas.hasFill(new UiRect(expected.left(), expected.top(), expected.right(), expected.top() + 1),
                invalid), "the invalid outline follows the editor's paint transform");
        }
    }

    @Test
    void bareNumberHasNoDecorationEvenWhenInvalidAndPartsKeepTheirActions() {
        NumberField field = Ui.numberField(0, 9).value(3);
        try (UiRuntime runtime = new UiRuntime(scope -> field, HOST, 180, 50)) {
            replaceText(runtime, field, "oops");
            assertFalse(field.valid());
            assertTrue(runtime.focus(null));
            RecordingCanvas canvas = new RecordingCanvas();
            runtime.render(canvas);
            assertTrue(canvas.fillColors.isEmpty());
            assertEquals(field.textField().bounds(), field.textField().contentBounds());
            field.styleSheet(GcssStyleSheet.parse("""
                number::part(input) { padding: 2px; border: 1px solid #123456; background: #abcdef; }
                number::part(increment) { width: 23px; background-color: #102030; }
                number::part(decrement) { width: 17px; background-color: #405060; }
                """));
            runtime.render(canvas);
            assertEquals(3, field.textField().contentBounds().left() - field.textField().bounds().left());
            assertTrue(canvas.fillColors.contains(0xff123456));
            assertTrue(canvas.fillColors.contains(0xffabcdef));
            assertEquals(23, field.incrementButton().bounds().width());
            assertEquals(17, field.decrementButton().bounds().width());
            assertTrue(canvas.hasFill(field.incrementButton().bounds(), 0xff102030));
            assertTrue(canvas.hasFill(field.decrementButton().bounds(), 0xff405060));
            click(runtime, field.incrementButton());
            assertEquals(4, field.value());
            assertTrue(field.valid());
            click(runtime, field.decrementButton());
            assertEquals(3, field.value());
        }
    }

    private static void replaceText(UiRuntime runtime, NumberField field, String text) {
        assertTrue(runtime.focus(field.textField()), "the editor must be focusable");
        assertTrue(runtime.keyDown(UiKey.A, KeyModifiers.CONTROL), "select-all must be handled by the editor");
        text.codePoints().forEach(runtime::charTyped);
    }

    private static void click(UiRuntime runtime, UiNode node) {
        runtime.layout();
        UiRect bounds = node.bounds();
        double x = (bounds.left() + bounds.right()) / 2.0;
        double y = (bounds.top() + bounds.bottom()) / 2.0;
        assertTrue(runtime.mouseDown(x, y, 0));
        assertTrue(runtime.mouseUp(x, y, 0));
    }

    private static final class RecordingCanvas implements PaintCanvas {
        final List<Integer> fillColors = new ArrayList<>();
        final List<UiRect> fillRects = new ArrayList<>();
        private final List<double[]> transformStack = new ArrayList<>();
        private double translateX;
        private double translateY;
        private double scaleX = 1.0;
        private double scaleY = 1.0;

        @Override public boolean supportsTransforms() { return true; }

        @Override public void pushTransform(double translateX, double translateY, double scale, double opacity) {
            transformStack.add(new double[] {this.translateX, this.translateY, scaleX, scaleY});
            this.translateX += scaleX * translateX;
            this.translateY += scaleY * translateY;
            scaleX *= scale;
            scaleY *= scale;
        }

        @Override public void popTransform() {
            double[] previous = transformStack.remove(transformStack.size() - 1);
            translateX = previous[0];
            translateY = previous[1];
            scaleX = previous[2];
            scaleY = previous[3];
        }

        @Override public void fillRect(int left, int top, int right, int bottom, int argb) {
            fillColors.add(argb);
            fillRects.add(new UiRect(
                (int) Math.round(translateX + scaleX * left),
                (int) Math.round(translateY + scaleY * top),
                (int) Math.round(translateX + scaleX * right),
                (int) Math.round(translateY + scaleY * bottom)));
        }

        @Override public void drawText(String text, int x, int y, int argb, boolean shadow) { }

        @Override public void pushClip(int left, int top, int right, int bottom) { }

        @Override public void popClip() { }

        boolean hasFill(UiRect rect, int color) {
            for (int i = 0; i < fillRects.size(); i++) {
                if (fillColors.get(i) == color && fillRects.get(i).equals(rect)) return true;
            }
            return false;
        }

        void clear() {
            fillColors.clear();
            fillRects.clear();
            transformStack.clear();
            translateX = 0;
            translateY = 0;
            scaleX = 1.0;
            scaleY = 1.0;
        }
    }
}
