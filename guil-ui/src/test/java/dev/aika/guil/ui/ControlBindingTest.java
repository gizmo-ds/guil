package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class ControlBindingTest {
    @Test
    void checkboxRebindingReplacesItsTwoWayState() {
        AtomicReference<State<Boolean>> first = new AtomicReference<>();
        AtomicReference<State<Boolean>> second = new AtomicReference<>();
        AtomicReference<Checkbox> checkboxRef = new AtomicReference<>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            first.set(scope.state(false));
            second.set(scope.state(true));
            Checkbox checkbox = Ui.checkbox("check", first.get());
            checkboxRef.set(checkbox);
            return checkbox;
        }, () -> text -> new Size(text.length(), 10), 100, 30)) {
            Checkbox checkbox = checkboxRef.get();
            checkbox.checked(second.get());
            assertTrue(checkbox.checked(), "rebinding applies the replacement state's current value");

            first.get().set(true);
            first.get().set(false);
            assertTrue(checkbox.checked(), "the previous state no longer controls the checkbox");

            UiRect bounds = checkbox.bounds();
            assertTrue(runtime.mouseDown(bounds.left() + 2, bounds.top() + 2, 0));
            assertTrue(runtime.mouseUp(bounds.left() + 2, bounds.top() + 2, 0));
            assertFalse(second.get().get(), "user changes are routed to the replacement state");
        }
    }

    @Test
    void boundCheckboxReservesTextAndGapOnlyAfterAddingALabel() {
        try (var runtime = new UiRuntime(scope -> Ui.row(Ui.checkbox(scope.state(true)).style("gap: 6px"))
            .style("align-items: center"), () -> text -> new Size(text.length(), 20), 100, 30)) {
            var box = (Checkbox) runtime.root().children().get(0);
            assertTrue(box.checked());
            assertEquals(box.indicatorBounds(), box.bounds());
            box.label("Keep");
            runtime.layout();
            assertEquals(box.indicatorBounds().right() + 6, box.children().get(1).bounds().left());
            assertEquals(20, box.bounds().height());
            assertTrue(box.checked());
        }
    }

    @Test
    void sliderRebindingReplacesItsTwoWayState() {
        AtomicReference<State<Double>> first = new AtomicReference<>();
        AtomicReference<State<Double>> second = new AtomicReference<>();
        AtomicReference<Slider> sliderRef = new AtomicReference<>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            first.set(scope.state(1.0));
            second.set(scope.state(8.0));
            Slider slider = Ui.slider(0, 10, first.get());
            sliderRef.set(slider);
            return slider;
        }, () -> text -> new Size(text.length(), 10), 120, 30)) {
            Slider slider = sliderRef.get();
            slider.value(second.get());
            assertEquals(8.0, slider.value());

            first.get().set(2.0);
            assertEquals(8.0, slider.value(), "the previous state no longer controls the slider");

            UiRect bounds = slider.bounds();
            assertTrue(runtime.mouseDown(bounds.right() - 1, bounds.top() + bounds.height() / 2.0, 0));
            assertEquals(10.0, second.get().get(), "user changes are routed to the replacement state");
        }
    }

    @Test
    void textFieldRebindingReplacesItsTwoWayState() {
        AtomicReference<State<String>> first = new AtomicReference<>();
        AtomicReference<State<String>> second = new AtomicReference<>();
        AtomicReference<TextField> fieldRef = new AtomicReference<>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            first.set(scope.state("first"));
            second.set(scope.state("second"));
            TextField field = Ui.textField(first.get());
            fieldRef.set(field);
            return field;
        }, () -> text -> new Size(text.length(), 10), 120, 30)) {
            TextField field = fieldRef.get();
            field.text(second.get());
            assertEquals("second", field.text());

            first.get().set("stale");
            assertEquals("second", field.text(), "the previous state no longer controls the text field");

            assertTrue(runtime.keyDown(UiKey.TAB, 0));
            assertTrue(runtime.charTyped('!'));
            assertEquals("!second", second.get().get(), "user edits are routed to the replacement state");
        }
    }

    @Test
    void customNodeRebindingReplacesItsDisabledState() {
        AtomicReference<State<Boolean>> first = new AtomicReference<>();
        AtomicReference<State<Boolean>> second = new AtomicReference<>();
        AtomicReference<CustomNode> nodeRef = new AtomicReference<>();
        try (UiRuntime runtime = new UiRuntime(scope -> {
            first.set(scope.state(false));
            second.set(scope.state(true));
            CustomNode node = Ui.custom().disabled(first.get());
            nodeRef.set(node);
            return node;
        }, () -> text -> new Size(text.length(), 10), 60, 20)) {
            CustomNode node = nodeRef.get();
            node.disabled(second.get());
            assertTrue(node.disabled());
            first.get().set(true);
            first.get().set(false);
            assertTrue(node.disabled(), "the previous state no longer controls the custom node");
        }
    }
}
