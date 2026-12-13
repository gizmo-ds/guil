package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class CycleButtonTest {
    @Test
    void replacingClickListenerPreservesCycleAction() {
        CycleButton<String> cycle = Ui.cycleButton("First", "Second");
        Button trigger = cycle.button();
        List<String> clicks = new ArrayList<>();
        trigger.onClick(() -> fail("replaced listener")).onClick(() -> clicks.add(cycle.selected()));
        assertTrue(trigger.onKeyDown(UiKey.ENTER, 0));
        assertEquals(List.of("Second"), clicks);
    }

    @Test
    void keyboardAndPointerCycleAndWrapThroughBoundOptions() {
        AtomicReference<State<Integer>> selected = new AtomicReference<>();
        List<Integer> changes = new ArrayList<>();
        CycleButton<Integer> cycle = Ui.cycleButton(List.of(10, 20, 30), value -> "Speed " + value)
            .onChange(changes::add);

        try (UiRuntime runtime = new UiRuntime(scope -> {
            selected.set(scope.state(1));
            return cycle.selectedIndex(selected.get());
        }, () -> text -> new Size(text.length(), 10), 120, 45)) {
            assertEquals(20, cycle.selected());
            assertTrue(runtime.focus(cycle.button()));
            assertTrue(runtime.keyDown(UiKey.SPACE, 0));
            assertEquals(2, selected.get().get());

            UiRect bounds = cycle.button().bounds();
            assertTrue(runtime.mouseDown(bounds.left() + 1, bounds.top() + 1, 0));
            assertTrue(runtime.mouseUp(bounds.left() + 1, bounds.top() + 1, 0));
            assertEquals(0, selected.get().get());
            assertEquals(10, cycle.selected());
            assertEquals(List.of(30, 10), changes);

            selected.get().set(2);
            assertEquals(30, cycle.selected());
            selected.get().set(-1);
            cycle.disabled(true);
            assertFalse(runtime.focus(cycle.button()));
            assertEquals(30, cycle.selected());
            assertEquals(List.of(30, 10), changes);
        }
        assertThrows(IllegalArgumentException.class, () -> Ui.cycleButton());
    }
}
