package dev.aika.guil.ui;

import dev.aika.guil.Size;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class DropdownTest {
    @Test
    void keyboardSelectsOffscreenRowsAndRestoresTriggerFocus() {
        AtomicReference<State<Integer>> selected = new AtomicReference<>();
        List<Integer> changes = new ArrayList<>();
        List<Integer> options = IntStream.range(0, 20).boxed().toList();
        Dropdown<Integer> dropdown = Ui.dropdown(options, value -> "Option " + value).onChange(changes::add);
        try (UiRuntime runtime = new UiRuntime(scope -> {
            selected.set(scope.state(5));
            return dropdown.selectedIndex(selected.get());
        }, () -> text -> new Size(text.length() * 5, 10), 150, 85)) {
            assertTrue(runtime.focus(dropdown.button()));
            assertTrue(runtime.keyDown(UiKey.ENTER, 0));
            assertTrue(dropdown.isOpen());
            assertTrue(runtime.keyDown(UiKey.END, 0));
            assertTrue(runtime.keyDown(UiKey.UP, 0));
            assertTrue(runtime.keyDown(UiKey.SPACE, 0));
            assertEquals(18, selected.get().get());
            assertEquals(List.of(18), changes);
            assertFalse(dropdown.isOpen());
            assertSame(dropdown.button(), runtime.focused());

            assertTrue(runtime.keyDown(UiKey.SPACE, 0));
            assertTrue(runtime.keyDown(UiKey.HOME, 0));
            assertTrue(runtime.keyDown(UiKey.ESCAPE, 0));
            assertEquals(18, dropdown.selected());
            assertFalse(dropdown.isOpen());
            assertSame(dropdown.button(), runtime.focused());
        }
    }

    @Test
    void pointerOpensAboveAndSelectsOrDismissesWithoutClickThrough() {
        Dropdown<String> dropdown = Ui.dropdown("First", "Second");
        List<String> changes = new ArrayList<>();
        dropdown.onChange(changes::add);
        List<Boolean> clicks = new ArrayList<>();
        dropdown.button().onClick(() -> clicks.add(dropdown.isOpen()));
        Button behind = Ui.button("Behind").onClick(() -> changes.add("behind"));
        UiNode body = Ui.column(behind, Ui.spacer(), dropdown).style(s -> s.fill());
        try (UiRuntime runtime = new UiRuntime(scope -> body,
            () -> text -> new Size(text.length() * 5, 10), 30, 40, 140, 100)) {
            UiRect trigger = dropdown.button().bounds();
            click(runtime, trigger.left() + 1, trigger.top() + 1);
            assertTrue(dropdown.isOpen());
            assertEquals(List.of(true), clicks);
            click(runtime, trigger.left() + 1, trigger.top() - 3);
            assertEquals("Second", dropdown.selected());
            assertEquals(List.of("Second"), changes);

            click(runtime, trigger.left() + 1, trigger.top() + 1);
            assertTrue(dropdown.isOpen());
            UiRect previous = behind.bounds();
            click(runtime, previous.left() + 1, previous.top() + 1);
            assertFalse(dropdown.isOpen());
            assertEquals(List.of("Second"), changes);

            click(runtime, trigger.left() + 1, trigger.top() + 1);
            assertTrue(dropdown.isOpen());
            dropdown.disabled(true);
            assertFalse(dropdown.isOpen());
            assertFalse(runtime.focus(dropdown.button()));
        }
    }

    @Test
    void popupFollowsViewportChangesAndClosesWhenAnchorIsHidden() {
        Dropdown<String> dropdown = Ui.dropdown("First", "Second");
        UiNode body = Ui.column(Ui.spacer(), dropdown).style(s -> s.fill());
        try (UiRuntime runtime = new UiRuntime(scope -> body, () -> text -> new Size(text.length(), 10), 120, 80)) {
            assertTrue(runtime.focus(dropdown.button()));
            assertTrue(runtime.keyDown(UiKey.ENTER, 0));
            runtime.resize(100, 120);
            runtime.hitTest(1, 1);
            UiRect trigger = dropdown.button().bounds();
            assertTrue(dropdown.isOpen());
            click(runtime, trigger.left() + 1, trigger.top() - 2);
            assertEquals("Second", dropdown.selected());

            assertTrue(runtime.keyDown(UiKey.ENTER, 0));
            body.visible(false);
            runtime.hitTest(1, 1);
            assertFalse(dropdown.isOpen());
            assertNull(runtime.focused());
        }
    }

    private static void click(UiRuntime runtime, int x, int y) {
        assertTrue(runtime.mouseDown(x, y, 0));
        assertTrue(runtime.mouseUp(x, y, 0));
    }
}
